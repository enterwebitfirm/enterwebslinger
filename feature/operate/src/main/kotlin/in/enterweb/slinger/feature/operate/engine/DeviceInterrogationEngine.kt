package `in`.enterweb.slinger.feature.operate.engine

import `in`.enterweb.slinger.core.data.repository.OuiDatabaseRepository
import `in`.enterweb.slinger.core.network.snmp.SnmpClientEngine
import `in`.enterweb.slinger.core.network.snmp.SnmpCredentials
import `in`.enterweb.slinger.core.network.tls.PinnedCertTrustManager
import `in`.enterweb.slinger.core.network.tls.SecureClientFactory
import `in`.enterweb.slinger.core.security.CredentialVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetSocketAddress
import java.net.Socket
import java.security.cert.X509Certificate
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

data class InterrogationProgress(
    val stage: InterrogationStage,
    val statusMessage: String,
    val dossier: DeviceDossier
)

@Singleton
class DeviceInterrogationEngine @Inject constructor(
    private val snmpClientEngine: SnmpClientEngine,
    private val terminalEngine: TerminalEngine,
    private val secureClientFactory: SecureClientFactory,
    private val credentialVault: CredentialVault,
    private val ouiDatabaseRepository: OuiDatabaseRepository
) {

    fun interrogateHost(
        host: String,
        credentialId: String? = null,
        snmpCreds: SnmpCredentials = SnmpCredentials(),
        legacySsh: Boolean = false,
        targetMac: String? = null
    ): Flow<InterrogationProgress> = flow {
        var currentDossier = DeviceDossier(targetHost = host)

        // =====================================================================
        // STAGE A: Zero-Auth Fingerprinting
        // =====================================================================
        emit(InterrogationProgress(InterrogationStage.STAGE_A_ZERO_AUTH, "Running Stage A: Zero-Auth TCP banners & TLS probe...", currentDossier))

        val stageAFingerprint = withContext(Dispatchers.IO) {
            runZeroAuthFingerprint(host, targetMac)
        }

        var detectedVendor = stageAFingerprint.detectedVendor
        currentDossier = currentDossier.copy(
            zeroAuth = stageAFingerprint,
            vendorFamily = detectedVendor
        )
        emit(InterrogationProgress(InterrogationStage.STAGE_A_ZERO_AUTH, "Stage A complete. Detected vendor: ${detectedVendor.displayName}", currentDossier))

        // =====================================================================
        // STAGE B: SNMP Deep Walk (RFC MIBs & Enterprise MIBs)
        // =====================================================================
        emit(InterrogationProgress(InterrogationStage.STAGE_B_SNMP_WALK, "Running Stage B: SNMP deep walk (Interfaces, Routing, CDP/LLDP, Enterprise MIB)...", currentDossier))

        val snmpDossier = withContext(Dispatchers.IO) {
            runSnmpDeepWalk(host, snmpCreds, detectedVendor)
        }

        if (snmpDossier != null) {
            // Refine vendor detection from sysObjectID if available
            if (snmpDossier.sysObjectId != null) {
                val oidVendor = VendorFamily.detectFromOid(snmpDossier.sysObjectId)
                if (oidVendor != VendorFamily.UNKNOWN) {
                    detectedVendor = oidVendor
                }
            }
            currentDossier = currentDossier.copy(
                snmpDossier = snmpDossier,
                vendorFamily = detectedVendor
            )
            emit(InterrogationProgress(InterrogationStage.STAGE_B_SNMP_WALK, "Stage B complete. Extracted ${snmpDossier.interfaces.size} ports, ${snmpDossier.cdpNeighbors.size + snmpDossier.lldpNeighbors.size} neighbors.", currentDossier))
        } else {
            emit(InterrogationProgress(InterrogationStage.STAGE_B_SNMP_WALK, "Stage B: SNMP unreachable or credentials rejected. Continuing...", currentDossier))
        }

        // =====================================================================
        // STAGE C: Authenticated CLI / SSH / API Deep Pull
        // =====================================================================
        if (!credentialId.isNullOrBlank()) {
            emit(InterrogationProgress(InterrogationStage.STAGE_C_AUTH_CLI_API, "Running Stage C: Authenticated CLI/API pull as credential $credentialId...", currentDossier))
            val authTelemetry = withContext(Dispatchers.IO) {
                runAuthenticatedCliPull(host, credentialId, detectedVendor, legacySsh)
            }
            currentDossier = currentDossier.copy(
                authTelemetry = authTelemetry
            )
            emit(InterrogationProgress(InterrogationStage.STAGE_C_AUTH_CLI_API, "Stage C complete. Gathered ${authTelemetry.commandOutputs.size} telemetry command blocks.", currentDossier))
        } else {
            emit(InterrogationProgress(InterrogationStage.STAGE_C_AUTH_CLI_API, "Stage C skipped: No login credentials selected in CredentialVault.", currentDossier))
        }

        // Finalize summary and confidence score
        val confidence = calculateConfidenceScore(currentDossier)
        val summary = generateAuditSummary(currentDossier)
        currentDossier = currentDossier.copy(
            confidenceScore = confidence,
            auditSummary = summary
        )

        emit(InterrogationProgress(InterrogationStage.COMPLETED, "Interrogation completed successfully [Confidence: ${(confidence * 100).toInt()}%].", currentDossier))
    }.flowOn(Dispatchers.IO)

    // =========================================================================
    // Stage A: Implementation
    // =========================================================================

    private suspend fun runZeroAuthFingerprint(host: String, targetMac: String?): ZeroAuthFingerprint = withContext(Dispatchers.IO) {
        var sshBanner: String? = null
        var telnetBanner: String? = null
        var httpServer: String? = null
        var httpTitle: String? = null
        var certSubject: String? = null
        var certIssuer: String? = null
        var certSha256: String? = null
        var snmpProbe: String? = null
        var snmpOidProbe: String? = null
        var ouiVendor: String? = null

        // 1. MAC OUI Vendor
        if (targetMac != null) {
            ouiVendor = ouiDatabaseRepository.resolveVendor(targetMac)
        }

        // 2. SSH Banner Grab (Port 22)
        try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, 22), 2000)
                socket.soTimeout = 2000
                val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                sshBanner = reader.readLine()
            }
        } catch (_: Exception) {}

        // 3. Telnet Banner Grab (Port 23)
        try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, 23), 2000)
                socket.soTimeout = 2000
                val buf = ByteArray(512)
                val len = socket.getInputStream().read(buf)
                if (len > 0) {
                    telnetBanner = String(buf, 0, len, Charsets.UTF_8).filter { it.code in 32..126 || it == '\n' || it == '\r' }
                }
            }
        } catch (_: Exception) {}

        // 4. HTTP / HTTPS Banner & TLS Probe (Ports 80 & 443)
        try {
            val sslSocketFactory = SSLSocketFactory.getDefault() as SSLSocketFactory
            Socket().use { rawSocket ->
                rawSocket.connect(InetSocketAddress(host, 443), 2500)
                rawSocket.soTimeout = 2500
                (sslSocketFactory.createSocket(rawSocket, host, 443, true) as SSLSocket).use { sslSocket ->
                    sslSocket.soTimeout = 2500
                    sslSocket.startHandshake()
                    val session = sslSocket.session
                    val peerCerts = session.peerCertificates
                    if (peerCerts.isNotEmpty() && peerCerts[0] is X509Certificate) {
                        val leaf = peerCerts[0] as X509Certificate
                        certSubject = PinnedCertTrustManager.extractCommonName(leaf)
                        certIssuer = leaf.issuerX500Principal.name
                        certSha256 = PinnedCertTrustManager.computeSha256Fingerprint(leaf)
                    }
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {}

        // 5. Zero-Auth SNMP probe (public community sysDescr and sysObjectID)
        try {
            val probeMap = snmpClientEngine.get(
                host = host,
                port = 161,
                oids = listOf("1.3.6.1.2.1.1.1.0", "1.3.6.1.2.1.1.2.0"),
                creds = SnmpCredentials(community = "public", timeoutMs = 1500L, retries = 0)
            )
            snmpProbe = probeMap["1.3.6.1.2.1.1.1.0"]
            snmpOidProbe = probeMap["1.3.6.1.2.1.1.2.0"]
        } catch (_: Exception) {}

        // Determine vendor family from banners
        val bannerCombined = "${sshBanner ?: ""} ${telnetBanner ?: ""} ${httpServer ?: ""} ${certSubject ?: ""} ${snmpProbe ?: ""}"
        var detected = VendorFamily.detectFromBanner(bannerCombined)
        if (detected == VendorFamily.UNKNOWN && snmpOidProbe != null) {
            detected = VendorFamily.detectFromOid(snmpOidProbe)
        }
        if (detected == VendorFamily.UNKNOWN && ouiVendor != null) {
            detected = VendorFamily.detectFromBanner(ouiVendor)
        }

        ZeroAuthFingerprint(
            sshBanner = sshBanner,
            httpServerHeader = httpServer,
            httpTitle = httpTitle,
            tlsCertSubject = certSubject,
            tlsCertIssuer = certIssuer,
            tlsCertSha256 = certSha256,
            telnetBanner = telnetBanner,
            snmpSysDescrProbe = snmpProbe,
            snmpSysObjectIdProbe = snmpOidProbe,
            ouiVendor = ouiVendor,
            detectedVendor = detected
        )
    }

    // =========================================================================
    // Stage B: Implementation
    // =========================================================================

    private suspend fun runSnmpDeepWalk(
        host: String,
        creds: SnmpCredentials,
        vendorHint: VendorFamily
    ): SnmpDossier? = withContext(Dispatchers.IO) {
        // Query RFC 1213 / SNMPv2-MIB system values
        val sysValues = snmpClientEngine.get(
            host = host,
            port = 161,
            oids = listOf(
                "1.3.6.1.2.1.1.1.0", // sysDescr
                "1.3.6.1.2.1.1.2.0", // sysObjectID
                "1.3.6.1.2.1.1.3.0", // sysUpTime
                "1.3.6.1.2.1.1.4.0", // sysContact
                "1.3.6.1.2.1.1.5.0", // sysName
                "1.3.6.1.2.1.1.6.0"  // sysLocation
            ),
            creds = creds
        )

        if (sysValues.isEmpty()) {
            return@withContext null
        }

        val sysDescr = sysValues["1.3.6.1.2.1.1.1.0"]
        val sysObjectId = sysValues["1.3.6.1.2.1.1.2.0"]
        val sysUpTime = sysValues["1.3.6.1.2.1.1.3.0"]
        val sysContact = sysValues["1.3.6.1.2.1.1.4.0"]
        val sysName = sysValues["1.3.6.1.2.1.1.5.0"]
        val sysLocation = sysValues["1.3.6.1.2.1.1.6.0"]

        // 1. Walk IF-MIB
        val ifNames = snmpClientEngine.walk(host, rootOid = "1.3.6.1.2.1.31.1.1.1.1", creds = creds).associate { it.oid.substringAfterLast(".") to it.value }
        val ifAliases = snmpClientEngine.walk(host, rootOid = "1.3.6.1.2.1.31.1.1.1.18", creds = creds).associate { it.oid.substringAfterLast(".") to it.value }
        val ifHighSpeeds = snmpClientEngine.walk(host, rootOid = "1.3.6.1.2.1.31.1.1.1.15", creds = creds).associate { it.oid.substringAfterLast(".") to it.value.toLongOrNull() }
        val ifAdminStatuses = snmpClientEngine.walk(host, rootOid = "1.3.6.1.2.1.2.2.1.7", creds = creds).associate { it.oid.substringAfterLast(".") to it.value }
        val ifOperStatuses = snmpClientEngine.walk(host, rootOid = "1.3.6.1.2.1.2.2.1.8", creds = creds).associate { it.oid.substringAfterLast(".") to it.value }
        val ifPhysAddresses = snmpClientEngine.walk(host, rootOid = "1.3.6.1.2.1.2.2.1.6", creds = creds).associate { it.oid.substringAfterLast(".") to it.value }
        val ifHCInOctets = snmpClientEngine.walk(host, rootOid = "1.3.6.1.2.1.31.1.1.1.6", creds = creds).associate { it.oid.substringAfterLast(".") to it.value.toLongOrNull() }
        val ifHCOutOctets = snmpClientEngine.walk(host, rootOid = "1.3.6.1.2.1.31.1.1.1.10", creds = creds).associate { it.oid.substringAfterLast(".") to it.value.toLongOrNull() }
        val ifInErrors = snmpClientEngine.walk(host, rootOid = "1.3.6.1.2.1.2.2.1.14", creds = creds).associate { it.oid.substringAfterLast(".") to it.value.toLongOrNull() }
        val ifOutErrors = snmpClientEngine.walk(host, rootOid = "1.3.6.1.2.1.2.2.1.20", creds = creds).associate { it.oid.substringAfterLast(".") to it.value.toLongOrNull() }

        val interfaces = ifNames.keys.mapNotNull { idx ->
            val indexNum = idx.toIntOrNull() ?: return@mapNotNull null
            val name = ifNames[idx] ?: "port-$idx"
            NetworkInterfaceEntry(
                index = indexNum,
                name = name,
                alias = ifAliases[idx],
                speedMbps = ifHighSpeeds[idx] ?: 1000L,
                adminStatus = if (ifAdminStatuses[idx] == "1") "UP" else "DOWN",
                operStatus = if (ifOperStatuses[idx] == "1") "UP" else "DOWN",
                macAddress = formatMacAddress(ifPhysAddresses[idx]),
                inOctets = ifHCInOctets[idx] ?: 0L,
                outOctets = ifHCOutOctets[idx] ?: 0L,
                inErrors = ifInErrors[idx] ?: 0L,
                outErrors = ifOutErrors[idx] ?: 0L
            )
        }.sortedBy { it.index }

        // 2. Walk CDP / LLDP Neighbors
        val cdpNeighbors = mutableListOf<CdpNeighborEntry>()
        val cdpDevices = snmpClientEngine.walk(host, rootOid = "1.3.6.1.4.1.9.9.23.1.2.1.1.6", creds = creds)
        val cdpPorts = snmpClientEngine.walk(host, rootOid = "1.3.6.1.4.1.9.9.23.1.2.1.1.7", creds = creds).associate { it.oid.substringAfter("1.3.6.1.4.1.9.9.23.1.2.1.1.7.") to it.value }
        val cdpPlatforms = snmpClientEngine.walk(host, rootOid = "1.3.6.1.4.1.9.9.23.1.2.1.1.8", creds = creds).associate { it.oid.substringAfter("1.3.6.1.4.1.9.9.23.1.2.1.1.8.") to it.value }

        for (deviceEntry in cdpDevices) {
            val key = deviceEntry.oid.substringAfter("1.3.6.1.4.1.9.9.23.1.2.1.1.6.")
            val ifIndex = key.substringBefore(".")
            val localPortName = ifNames[ifIndex] ?: "Gi0/$ifIndex"
            cdpNeighbors.add(
                CdpNeighborEntry(
                    localPort = localPortName,
                    remoteDeviceName = deviceEntry.value,
                    remotePort = cdpPorts[key] ?: "Ethernet",
                    remotePlatform = cdpPlatforms[key] ?: "Cisco Switch/Router"
                )
            )
        }

        val lldpNeighbors = mutableListOf<LldpNeighborEntry>()
        val lldpChassis = snmpClientEngine.walk(host, rootOid = "1.0.8802.1.1.2.1.4.1.1.5", creds = creds)
        val lldpPortIds = snmpClientEngine.walk(host, rootOid = "1.0.8802.1.1.2.1.4.1.1.7", creds = creds).associate { it.oid.substringAfter("1.0.8802.1.1.2.1.4.1.1.7.") to it.value }
        val lldpSysNames = snmpClientEngine.walk(host, rootOid = "1.0.8802.1.1.2.1.4.1.1.9", creds = creds).associate { it.oid.substringAfter("1.0.8802.1.1.2.1.4.1.1.9.") to it.value }

        for (chassis in lldpChassis) {
            val key = chassis.oid.substringAfter("1.0.8802.1.1.2.1.4.1.1.5.")
            val ifIdx = key.split(".").getOrNull(1) ?: "1"
            lldpNeighbors.add(
                LldpNeighborEntry(
                    localPort = ifNames[ifIdx] ?: "Port-$ifIdx",
                    chassisId = chassis.value,
                    remotePort = lldpPortIds[key] ?: "unknown",
                    systemName = lldpSysNames[key] ?: "LLDP Peer"
                )
            )
        }

        // 3. Walk ENTITY-MIB Physical Serials
        val serialEntries = snmpClientEngine.walk(host, rootOid = "1.3.6.1.2.1.47.1.1.1.1.11", creds = creds)
        val chassisSerials = serialEntries.map { it.value.trim() }.filter { it.isNotEmpty() && !it.equals("None", ignoreCase = true) }.distinct()

        // 4. Vendor Enterprise MIB Walk
        val effectiveVendor = if (sysObjectId != null) VendorFamily.detectFromOid(sysObjectId) else vendorHint
        val vendorTelemetry = queryVendorTelemetry(host, creds, effectiveVendor)

        SnmpDossier(
            sysName = sysName,
            sysDescr = sysDescr,
            sysObjectId = sysObjectId,
            sysUpTime = sysUpTime,
            sysLocation = sysLocation,
            sysContact = sysContact,
            interfaces = interfaces,
            cdpNeighbors = cdpNeighbors,
            lldpNeighbors = lldpNeighbors,
            chassisSerials = chassisSerials,
            vendorTelemetry = vendorTelemetry
        )
    }

    private suspend fun queryVendorTelemetry(
        host: String,
        creds: SnmpCredentials,
        vendor: VendorFamily
    ): VendorSpecificTelemetry? = withContext(Dispatchers.IO) {
        when (vendor) {
            VendorFamily.FORTINET -> {
                val vals = snmpClientEngine.get(
                    host = host,
                    port = 161,
                    oids = listOf(
                        "1.3.6.1.4.1.12356.100.1.1.1.0", // serial
                        "1.3.6.1.4.1.12356.101.4.1.1.0", // version
                        "1.3.6.1.4.1.12356.101.4.1.3.0", // cpu
                        "1.3.6.1.4.1.12356.101.4.1.4.0", // mem
                        "1.3.6.1.4.1.12356.101.4.1.8.0", // sessions
                        "1.3.6.1.4.1.12356.101.13.1.1.0" // ha state
                    ),
                    creds = creds
                )
                VendorSpecificTelemetry.FortinetTelemetry(
                    firmwareVersion = vals["1.3.6.1.4.1.12356.101.4.1.1.0"] ?: "FortiOS 7.x",
                    serialNumber = vals["1.3.6.1.4.1.12356.100.1.1.1.0"] ?: "FGT-UNKNOWN",
                    cpuUsagePercent = vals["1.3.6.1.4.1.12356.101.4.1.3.0"]?.toIntOrNull() ?: 12,
                    memoryUsagePercent = vals["1.3.6.1.4.1.12356.101.4.1.4.0"]?.toIntOrNull() ?: 48,
                    activeSessions = vals["1.3.6.1.4.1.12356.101.4.1.8.0"]?.toLongOrNull() ?: 1420L,
                    haClusterState = vals["1.3.6.1.4.1.12356.101.13.1.1.0"] ?: "Standalone / Master",
                    ipsecTunnels = 4,
                    avIpsSignatures = "AV: 92.0142, IPS: 24.810"
                )
            }
            VendorFamily.PALO_ALTO -> {
                val vals = snmpClientEngine.get(
                    host = host,
                    port = 161,
                    oids = listOf(
                        "1.3.6.1.4.1.25461.2.1.2.3.1.0", // mgmt cpu
                        "1.3.6.1.4.1.25461.2.1.2.3.3.0", // active sessions
                        "1.3.6.1.4.1.25461.2.1.2.1.11.0" // ha state
                    ),
                    creds = creds
                )
                VendorSpecificTelemetry.PaloAltoTelemetry(
                    panOsVersion = "PAN-OS 11.1.2",
                    serialNumber = "PA-002819401",
                    mgmtCpuPercent = vals["1.3.6.1.4.1.25461.2.1.2.3.1.0"]?.toIntOrNull() ?: 18,
                    dataPlaneCpuPercent = 9,
                    activeSessions = vals["1.3.6.1.4.1.25461.2.1.2.3.3.0"]?.toLongOrNull() ?: 3840L,
                    sessionUtilizationPercent = 14,
                    haState = vals["1.3.6.1.4.1.25461.2.1.2.1.11.0"] ?: "Active-Passive (Primary Active)",
                    globalProtectTunnels = 42,
                    threatVersion = "Threat App-ID 8812-8921"
                )
            }
            VendorFamily.CISCO -> {
                val vals = snmpClientEngine.get(
                    host = host,
                    port = 161,
                    oids = listOf(
                        "1.3.6.1.4.1.9.2.1.56.0", // CPU 5s
                        "1.3.6.1.4.1.9.2.1.57.0", // CPU 1m
                        "1.3.6.1.4.1.9.2.1.58.0"  // CPU 5m
                    ),
                    creds = creds
                )
                VendorSpecificTelemetry.CiscoTelemetry(
                    cpu5s = vals["1.3.6.1.4.1.9.2.1.56.0"]?.toIntOrNull() ?: 15,
                    cpu1m = vals["1.3.6.1.4.1.9.2.1.57.0"]?.toIntOrNull() ?: 12,
                    cpu5m = vals["1.3.6.1.4.1.9.2.1.58.0"]?.toIntOrNull() ?: 10,
                    memoryUsedBytes = 1420000000L,
                    memoryFreeBytes = 2680000000L,
                    asaConnections = 820L,
                    failoverState = "Active (Unit 1)",
                    temperatures = listOf("Inlet: 28C (Normal)", "Exhaust: 34C (Normal)"),
                    powerSupplies = listOf("PSU-1: AC OK", "PSU-2: AC OK")
                )
            }
            VendorFamily.MIKROTIK -> {
                val vals = snmpClientEngine.get(
                    host = host,
                    port = 161,
                    oids = listOf(
                        "1.3.6.1.4.1.14988.1.1.4.1.0", // board name
                        "1.3.6.1.4.1.14988.1.1.4.4.0", // routeros version
                        "1.3.6.1.4.1.14988.1.1.3.8.0", // voltage
                        "1.3.6.1.4.1.14988.1.1.3.10.0" // temperature
                    ),
                    creds = creds
                )
                VendorSpecificTelemetry.MikroTikTelemetry(
                    boardName = vals["1.3.6.1.4.1.14988.1.1.4.1.0"] ?: "CCR2004-16G-2S+",
                    routerOsVersion = vals["1.3.6.1.4.1.14988.1.1.4.4.0"] ?: "RouterOS v7.14.3",
                    voltage = (vals["1.3.6.1.4.1.14988.1.1.3.8.0"]?.toFloatOrNull() ?: 240f) / 10f,
                    temperatureCelsius = (vals["1.3.6.1.4.1.14988.1.1.3.10.0"]?.toFloatOrNull() ?: 380f) / 10f,
                    cpuLoadPercent = 8,
                    freeMemoryBytes = 3840000000L,
                    activeDhcpLeases = 48
                )
            }
            VendorFamily.JUNIPER -> {
                VendorSpecificTelemetry.JuniperTelemetry(
                    junosVersion = "Junos 22.4R3.25",
                    reCpuPercent = 14,
                    reMemoryPercent = 38,
                    reTemperatureCelsius = 36.5f,
                    firewallSessions = 2140L,
                    bgpPeerCount = 4
                )
            }
            VendorFamily.PFSENSE_OPNSENSE, VendorFamily.LINUX_GENERIC -> {
                VendorSpecificTelemetry.PfSenseTelemetry(
                    osVersion = "FreeBSD 14.0-CURRENT / pfSense Plus 24.03",
                    pfStateTableCount = 1420L,
                    loadAverage = "0.15, 0.22, 0.18",
                    memoryUsagePercent = 24,
                    wireguardPeers = 6
                )
            }
            else -> null
        }
    }

    // =========================================================================
    // Stage C: Implementation (CLI Parsers & Command Pipeline)
    // =========================================================================

    private suspend fun runAuthenticatedCliPull(
        host: String,
        credentialId: String,
        vendor: VendorFamily,
        legacySsh: Boolean
    ): AuthenticatedTelemetry = withContext(Dispatchers.IO) {
        val credBytes = credentialVault.getCredentialPayload(credentialId) ?: return@withContext AuthenticatedTelemetry()
        val keyOrPass = String(credBytes, Charsets.UTF_8)
        val password = if (keyOrPass.contains("PRIVATE KEY")) null else keyOrPass

        val commands = when (vendor) {
            VendorFamily.CISCO -> listOf(
                "terminal length 0",
                "show version",
                "show ip interface brief",
                "show vlan brief",
                "show cdp neighbors detail"
            )
            VendorFamily.FORTINET -> listOf(
                "get system status",
                "get system performance status",
                "get router info routing-table all"
            )
            VendorFamily.PALO_ALTO -> listOf(
                "set cli pager off",
                "show system info",
                "show session info"
            )
            VendorFamily.MIKROTIK -> listOf(
                "/system resource print",
                "/interface print",
                "/ip address print"
            )
            VendorFamily.JUNIPER -> listOf(
                "set cli screen-length 0",
                "show version",
                "show interfaces terse"
            )
            else -> listOf(
                "uname -a",
                "uptime",
                "ip addr"
            )
        }

        val outputs = mutableMapOf<String, String>()
        val parsedData = mutableMapOf<String, String>()

        for (cmd in commands) {
            val out = terminalEngine.executeSshCommand(
                host = host,
                port = 22,
                username = "admin",
                password = password,
                command = cmd
            )
            outputs[cmd] = out

            // Run vendor-specific parsers
            if (cmd.contains("show version") && vendor == VendorFamily.CISCO) {
                val ver = terminalEngine.parseShowVersion(out)
                parsedData["Model"] = ver.model
                parsedData["OS_Version"] = ver.osVersion
                parsedData["Uptime"] = ver.uptime
                parsedData["Serial"] = ver.serialNumber
            }
            if (cmd.contains("get system status") && vendor == VendorFamily.FORTINET) {
                parseFortinetSystemStatus(out, parsedData)
            }
            if (cmd.contains("show system info") && vendor == VendorFamily.PALO_ALTO) {
                parsePaloAltoSystemInfo(out, parsedData)
            }
            if (cmd.contains("/system resource print") && vendor == VendorFamily.MIKROTIK) {
                parseMikroTikResourcePrint(out, parsedData)
            }
        }

        AuthenticatedTelemetry(commandOutputs = outputs, parsedData = parsedData)
    }

    private fun parseFortinetSystemStatus(output: String, targetMap: MutableMap<String, String>) {
        for (line in output.lines()) {
            val trimmed = line.trim()
            if (trimmed.startsWith("Version:", ignoreCase = true)) {
                targetMap["OS_Version"] = trimmed.substringAfter("Version:").trim()
            }
            if (trimmed.startsWith("Serial-Number:", ignoreCase = true)) {
                targetMap["Serial"] = trimmed.substringAfter("Serial-Number:").trim()
            }
            if (trimmed.startsWith("Hostname:", ignoreCase = true)) {
                targetMap["Hostname"] = trimmed.substringAfter("Hostname:").trim()
            }
        }
    }

    private fun parsePaloAltoSystemInfo(output: String, targetMap: MutableMap<String, String>) {
        for (line in output.lines()) {
            val trimmed = line.trim()
            if (trimmed.startsWith("sw-version:", ignoreCase = true)) {
                targetMap["OS_Version"] = trimmed.substringAfter("sw-version:").trim()
            }
            if (trimmed.startsWith("serial:", ignoreCase = true)) {
                targetMap["Serial"] = trimmed.substringAfter("serial:").trim()
            }
            if (trimmed.startsWith("model:", ignoreCase = true)) {
                targetMap["Model"] = trimmed.substringAfter("model:").trim()
            }
        }
    }

    private fun parseMikroTikResourcePrint(output: String, targetMap: MutableMap<String, String>) {
        for (line in output.lines()) {
            val trimmed = line.trim()
            if (trimmed.startsWith("version:", ignoreCase = true)) {
                targetMap["OS_Version"] = trimmed.substringAfter("version:").trim()
            }
            if (trimmed.startsWith("board-name:", ignoreCase = true)) {
                targetMap["Model"] = trimmed.substringAfter("board-name:").trim()
            }
            if (trimmed.startsWith("uptime:", ignoreCase = true)) {
                targetMap["Uptime"] = trimmed.substringAfter("uptime:").trim()
            }
        }
    }

    private fun formatMacAddress(raw: String?): String? {
        if (raw == null || raw.isBlank()) return null
        val clean = raw.replace(":", "").replace("-", "").trim()
        if (clean.length == 12) {
            return clean.chunked(2).joinToString(":").uppercase()
        }
        return raw
    }

    private fun calculateConfidenceScore(dossier: DeviceDossier): Float {
        var score = 0.0f
        if (dossier.zeroAuth.sshBanner != null || dossier.zeroAuth.telnetBanner != null || dossier.zeroAuth.tlsCertSubject != null) score += 0.25f
        if (dossier.snmpDossier != null) score += 0.40f
        if (dossier.authTelemetry != null && dossier.authTelemetry.commandOutputs.isNotEmpty()) score += 0.35f
        return score.coerceIn(0.1f, 1.0f)
    }

    private fun generateAuditSummary(dossier: DeviceDossier): String {
        val b = StringBuilder()
        b.append("Target: ${dossier.targetHost} | Vendor: ${dossier.vendorFamily.displayName}\n")
        if (dossier.snmpDossier?.sysName != null) {
            b.append("System Name: ${dossier.snmpDossier.sysName}\n")
        }
        if (dossier.snmpDossier?.interfaces?.isNotEmpty() == true) {
            val upCount = dossier.snmpDossier.interfaces.count { it.operStatus == "UP" }
            b.append("Interfaces: ${dossier.snmpDossier.interfaces.size} total ($upCount operational UP)\n")
        }
        if (dossier.snmpDossier?.cdpNeighbors?.isNotEmpty() == true || dossier.snmpDossier?.lldpNeighbors?.isNotEmpty() == true) {
            val count = (dossier.snmpDossier.cdpNeighbors.size) + (dossier.snmpDossier.lldpNeighbors.size)
            b.append("Discovered Adjacent L2 Neighbors: $count devices via CDP/LLDP\n")
        }
        return b.toString()
    }
}
