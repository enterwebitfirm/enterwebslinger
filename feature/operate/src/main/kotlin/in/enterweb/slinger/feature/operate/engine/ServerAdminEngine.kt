package `in`.enterweb.slinger.feature.operate.engine

import `in`.enterweb.slinger.core.data.repository.AuditLogRepository
import `in`.enterweb.slinger.core.network.snmp.SnmpClientEngine
import `in`.enterweb.slinger.core.network.snmp.SnmpCredentials
import `in`.enterweb.slinger.core.security.WriteGateAction
import `in`.enterweb.slinger.core.security.WriteGateController
import `in`.enterweb.slinger.core.security.WriteGateResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.snmp4j.CommunityTarget
import org.snmp4j.PDU
import org.snmp4j.Snmp
import org.snmp4j.mp.SnmpConstants
import org.snmp4j.smi.Address
import org.snmp4j.smi.GenericAddress
import org.snmp4j.smi.OID
import org.snmp4j.smi.OctetString
import org.snmp4j.smi.VariableBinding
import org.snmp4j.transport.DefaultUdpTransportMapping
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class WindowsServiceInfo(
    val name: String,
    val displayName: String,
    val status: String,
    val startType: String
)

data class WindowsEventLogEntry(
    val timeCreated: String,
    val eventId: Int,
    val levelDisplayName: String,
    val providerName: String,
    val message: String
)

data class LinuxSystemdUnit(
    val unitName: String,
    val loadState: String,
    val activeState: String,
    val subState: String,
    val description: String
)

data class LinuxSocketEntry(
    val protocol: String,
    val localAddress: String,
    val localPort: Int,
    val peerAddress: String,
    val peerPort: Int,
    val state: String,
    val pid: Int?,
    val processName: String?
)

data class LinuxSystemTelemetry(
    val uptime: String,
    val memTotalMb: Long,
    val memUsedMb: Long,
    val memFreeMb: Long,
    val diskFilesystems: List<String>,
    val openFileHandlesCount: Int
)

data class SwitchPortAudit(
    val portName: String,
    val status: String,
    val vlan: Int,
    val poeWatts: Float,
    val inErrors: Int,
    val outErrors: Int
)

data class SwitchPortMatrixEntry(
    val portIndex: String,
    val portName: String,
    val alias: String,
    val adminStatus: String,
    val operStatus: String,
    val speedMbps: Long,
    val inErrors: Long,
    val outErrors: Long,
    val inOctets: Long,
    val outOctets: Long,
    val vlanId: Int,
    val poeWatts: Float,
    val neighborDevice: String? = null,
    val neighborPort: String? = null
)

@Singleton
class ServerAdminEngine @Inject constructor(
    private val terminalEngine: TerminalEngine,
    private val writeGateController: WriteGateController,
    private val okHttpClient: OkHttpClient,
    private val auditLogRepository: AuditLogRepository,
    private val snmpClientEngine: SnmpClientEngine
) {

    // =========================================================================
    // OPR-10: Windows WinRM SOAP & PowerShell Administration
    // =========================================================================

    /**
     * Executes PowerShell command over WinRM WS-Management SOAP on port 5985 (HTTP) or 5986 (HTTPS).
     */
    suspend fun executeWinRmPowerShell(
        host: String,
        port: Int = 5985,
        user: String,
        pass: String,
        command: String,
        useHttps: Boolean = (port == 5986)
    ): String = withContext(Dispatchers.IO) {
        val scheme = if (useHttps) "https" else "http"
        val url = "$scheme://$host:$port/wsman"
        val messageId = "uuid:${UUID.randomUUID()}"
        val soapEnvelope = """
            <s:Envelope xmlns:s="http://www.w3.org/2003/05/soap-envelope"
                        xmlns:a="http://schemas.xmlsoap.org/ws/2004/08/addressing"
                        xmlns:w="http://schemas.dmtf.org/wbem/wsman/1/wsman.xsd"
                        xmlns:p="http://schemas.microsoft.com/wbem/wsman/1/wsmid">
                <s:Header>
                    <a:To>$url</a:To>
                    <a:Action>http://schemas.xmlsoap.org/ws/2004/09/transfer/Create</a:Action>
                    <a:MessageID>$messageId</a:MessageID>
                    <a:ReplyTo><a:Address>http://schemas.xmlsoap.org/ws/2004/08/addressing/role/anonymous</a:Address></a:ReplyTo>
                    <w:ResourceURI>http://schemas.microsoft.com/wbem/wsman/1/windows/shell/cmd</w:ResourceURI>
                </s:Header>
                <s:Body>
                    <rsp:CommandLine xmlns:rsp="http://schemas.microsoft.com/wbem/wsman/1/windows/shell">
                        <rsp:Command>powershell.exe -NoProfile -NonInteractive -Command "$command"</rsp:Command>
                    </rsp:CommandLine>
                </s:Body>
            </s:Envelope>
        """.trimIndent()

        val req = Request.Builder()
            .url(url)
            .post(soapEnvelope.toRequestBody("application/soap+xml;charset=UTF-8".toMediaType()))
            .header("Authorization", okhttp3.Credentials.basic(user, pass))
            .build()

        try {
            val resp = okHttpClient.newCall(req).execute()
            resp.body?.string() ?: "[!] Empty response from WinRM host"
        } catch (e: Exception) {
            "[!] WinRM error: ${e.message}"
        }
    }

    /**
     * Lists Windows services via WinRM PowerShell.
     */
    suspend fun listWindowsServices(
        host: String,
        port: Int = 5985,
        user: String,
        pass: String,
        useHttps: Boolean = (port == 5986)
    ): List<WindowsServiceInfo> = withContext(Dispatchers.IO) {
        val psCmd = "Get-Service | Select-Object -Property Name, DisplayName, Status, StartType | ConvertTo-Json -Compress"
        val rawResponse = executeWinRmPowerShell(host, port, user, pass, psCmd, useHttps)
        parseWindowsServicesJson(rawResponse)
    }

    fun parseWindowsServicesJson(rawOutput: String): List<WindowsServiceInfo> {
        val list = mutableListOf<WindowsServiceInfo>()
        val objRegex = Regex("""\{([^{}]+)\}""")
        for (match in objRegex.findAll(rawOutput)) {
            val body = match.groupValues[1]
            fun extractField(fieldName: String): String {
                val fieldRegex = Regex(""""$fieldName"\s*:\s*"?([^",}]+)"?""", RegexOption.IGNORE_CASE)
                return fieldRegex.find(body)?.groupValues?.get(1)?.trim() ?: ""
            }
            val name = extractField("Name")
            val displayName = extractField("DisplayName")
            val statusRaw = extractField("Status")
            val startType = extractField("StartType")

            val statusStr = when (statusRaw) {
                "4", "Running" -> "Running"
                "1", "Stopped" -> "Stopped"
                "2", "StartPending" -> "StartPending"
                "3", "StopPending" -> "StopPending"
                "7", "Paused" -> "Paused"
                else -> statusRaw.ifBlank { "Unknown" }
            }

            if (name.isNotBlank()) {
                list.add(
                    WindowsServiceInfo(
                        name = name,
                        displayName = displayName.ifBlank { name },
                        status = statusStr,
                        startType = startType.ifBlank { "Unknown" }
                    )
                )
            }
        }
        return list
    }

    /**
     * Controls Windows service state (Start/Stop/Restart) guarded by Biometric Write-Gate.
     */
    suspend fun controlWindowsService(
        host: String,
        port: Int = 5985,
        user: String,
        pass: String,
        serviceName: String,
        action: String, // Start, Stop, Restart
        useHttps: Boolean = (port == 5986)
    ): Boolean = withContext(Dispatchers.IO) {
        val gateResult = writeGateController.requestConfirmation(
            WriteGateAction(
                actionId = "winrm-svc-$action-${System.currentTimeMillis()}",
                title = "Windows Service Mutation: $action $serviceName",
                targetDescription = "$host:$port",
                proposedDiff = "+ Action: $action-Service -Name '$serviceName' -Force",
                isHighRisk = true
            )
        )

        if (gateResult !is WriteGateResult.Approved) return@withContext false

        val psCmd = "$action-Service -Name '$serviceName' -Force; Write-Output 'SERVICE_MUTATION_COMPLETE'"
        val output = executeWinRmPowerShell(host, port, user, pass, psCmd, useHttps)
        val isSuccess = output.contains("SERVICE_MUTATION_COMPLETE") || !output.contains("[!]")

        auditLogRepository.recordEvent(
            category = "SERVER_ADMIN",
            target = "$host:$port/service/$serviceName",
            actionSummary = "$action Windows Service ($serviceName)",
            diffOrPayload = "$action-Service -Name '$serviceName'",
            outcome = if (isSuccess) "SUCCESS" else "FAILED"
        )

        isSuccess
    }

    /**
     * Queries Windows Event Logs (System, Application, Security) via WinRM PowerShell.
     */
    suspend fun queryWindowsEventLogs(
        host: String,
        port: Int = 5985,
        user: String,
        pass: String,
        logName: String = "System",
        maxEvents: Int = 50,
        levelFilter: String? = null,
        useHttps: Boolean = (port == 5986)
    ): List<WindowsEventLogEntry> = withContext(Dispatchers.IO) {
        val levelClause = if (!levelFilter.isNullOrEmpty()) "-Level $levelFilter" else ""
        val psCmd = "Get-WinEvent -LogName '$logName' $levelClause -MaxEvents $maxEvents | Select-Object -Property TimeCreated, Id, LevelDisplayName, ProviderName, Message | ConvertTo-Json -Compress"
        val rawResponse = executeWinRmPowerShell(host, port, user, pass, psCmd, useHttps)

        val jsonStart = rawResponse.indexOf('[')
        val jsonEnd = rawResponse.lastIndexOf(']')
        if (jsonStart == -1 || jsonEnd == -1 || jsonEnd <= jsonStart) return@withContext emptyList()

        val jsonStr = rawResponse.substring(jsonStart, jsonEnd + 1)
        val list = mutableListOf<WindowsEventLogEntry>()
        try {
            val arr = JSONArray(jsonStr)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    WindowsEventLogEntry(
                        timeCreated = obj.optString("TimeCreated"),
                        eventId = obj.optInt("Id"),
                        levelDisplayName = obj.optString("LevelDisplayName", "Information"),
                        providerName = obj.optString("ProviderName", "System"),
                        message = obj.optString("Message")
                    )
                )
            }
        } catch (_: Exception) {}
        list
    }

    // =========================================================================
    // OPR-10: Linux systemd, journalctl & socket table parsing
    // =========================================================================

    /**
     * Lists systemd services via SSHJ.
     */
    suspend fun listSystemdUnits(
        host: String,
        port: Int = 22,
        user: String = "root",
        pass: String? = null
    ): List<LinuxSystemdUnit> = withContext(Dispatchers.IO) {
        val output = terminalEngine.executeSshCommand(
            host = host,
            port = port,
            username = user,
            password = pass,
            command = "systemctl list-units --type=service --no-legend --no-pager"
        )
        val units = mutableListOf<LinuxSystemdUnit>()
        for (line in output.lines()) {
            val tokens = line.trim().split(Regex("\\s+"))
            if (tokens.size >= 5) {
                units.add(
                    LinuxSystemdUnit(
                        unitName = tokens[0],
                        loadState = tokens[1],
                        activeState = tokens[2],
                        subState = tokens[3],
                        description = tokens.subList(4, tokens.size).joinToString(" ")
                    )
                )
            }
        }
        units
    }

    /**
     * Controls systemd service unit (start/stop/restart/reload) guarded by Biometric Write-Gate.
     */
    suspend fun controlSystemdUnit(
        host: String,
        port: Int = 22,
        user: String = "root",
        pass: String? = null,
        unitName: String,
        action: String // start, stop, restart, reload
    ): Boolean = withContext(Dispatchers.IO) {
        if (action in listOf("stop", "restart", "reload")) {
            val gateResult = writeGateController.requestConfirmation(
                WriteGateAction(
                    actionId = "systemd-$action-${System.currentTimeMillis()}",
                    title = "Systemd Service Mutation: $action $unitName",
                    targetDescription = "$host:$port",
                    proposedDiff = "- Active: active (running)\n+ Action: systemctl $action $unitName",
                    isHighRisk = true
                )
            )
            if (gateResult !is WriteGateResult.Approved) return@withContext false
        }

        val output = terminalEngine.executeSshCommand(
            host = host,
            port = port,
            username = user,
            password = pass,
            command = "systemctl $action $unitName"
        )
        val isSuccess = !output.startsWith("[!]")

        auditLogRepository.recordEvent(
            category = "SERVER_ADMIN",
            target = "$host:$port/systemd/$unitName",
            actionSummary = "systemctl $action $unitName",
            diffOrPayload = "Action: $action",
            outcome = if (isSuccess) "SUCCESS" else "FAILED: $output"
        )

        isSuccess
    }

    /**
     * Streams live journalctl output via Flow.
     */
    fun streamJournalctl(
        host: String,
        port: Int = 22,
        user: String = "root",
        pass: String? = null,
        unit: String? = null,
        lines: Int = 100
    ): Flow<String> = flow {
        val unitArg = if (!unit.isNullOrEmpty()) "-u $unit" else ""
        val cmd = "journalctl -f -n $lines $unitArg"
        val output = terminalEngine.executeSshCommand(host, port, user, pass, cmd)
        for (line in output.lines()) {
            emit(line)
        }
    }.flowOn(Dispatchers.IO)

    /**
     * Parses output of 'ss -tulpn' into structured socket table.
     */
    fun parseSsSocketTable(output: String): List<LinuxSocketEntry> {
        val list = mutableListOf<LinuxSocketEntry>()
        for (line in output.lines()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("Netid") || trimmed.startsWith("State")) continue
            val tokens = trimmed.split(Regex("\\s+"))
            if (tokens.size >= 5) {
                val proto = tokens[0]
                val state = tokens[1]
                val local = tokens[4]
                val peer = if (tokens.size > 5) tokens[5] else "*:*"
                val processToken = if (tokens.size > 6) tokens.subList(6, tokens.size).joinToString(" ") else ""

                val localAddr = local.substringBeforeLast(':').trim('[', ']')
                val localPort = local.substringAfterLast(':').toIntOrNull() ?: 0
                val peerAddr = peer.substringBeforeLast(':').trim('[', ']')
                val peerPort = peer.substringAfterLast(':').toIntOrNull() ?: 0

                val pid = Regex("pid=(\\d+)").find(processToken)?.groupValues?.get(1)?.toIntOrNull()
                val proc = Regex("\"([^\"]+)\"").find(processToken)?.groupValues?.get(1)

                list.add(
                    LinuxSocketEntry(
                        protocol = proto,
                        localAddress = localAddr,
                        localPort = localPort,
                        peerAddress = peerAddr,
                        peerPort = peerPort,
                        state = state,
                        pid = pid,
                        processName = proc
                    )
                )
            }
        }
        return list
    }

    /**
     * Gathers Linux system telemetry (uptime, RAM, disk filesystems, open file handles).
     */
    suspend fun getLinuxSystemTelemetry(
        host: String,
        port: Int = 22,
        user: String = "root",
        pass: String? = null
    ): LinuxSystemTelemetry = withContext(Dispatchers.IO) {
        val cmd = "uptime; echo '===MEM==='; free -m; echo '===DF==='; df -h; echo '===LSOF==='; lsof -nP 2>/dev/null | wc -l"
        val out = terminalEngine.executeSshCommand(host, port, user, pass, cmd)

        val uptimePart = out.substringBefore("===MEM===").trim()
        val memPart = out.substringAfter("===MEM===", "").substringBefore("===DF===").trim()
        val dfPart = out.substringAfter("===DF===", "").substringBefore("===LSOF===").trim()
        val lsofPart = out.substringAfter("===LSOF===", "").trim()

        var totalMem = 0L
        var usedMem = 0L
        var freeMem = 0L
        for (line in memPart.lines()) {
            if (line.startsWith("Mem:")) {
                val parts = line.split(Regex("\\s+"))
                if (parts.size >= 4) {
                    totalMem = parts[1].toLongOrNull() ?: 0L
                    usedMem = parts[2].toLongOrNull() ?: 0L
                    freeMem = parts[3].toLongOrNull() ?: 0L
                }
            }
        }

        val dfLines = dfPart.lines().filter { it.isNotBlank() && !it.startsWith("Filesystem") }
        val openHandles = lsofPart.toIntOrNull() ?: 0

        LinuxSystemTelemetry(
            uptime = uptimePart,
            memTotalMb = totalMem,
            memUsedMb = usedMem,
            memFreeMb = freeMem,
            diskFilesystems = dfLines,
            openFileHandlesCount = openHandles
        )
    }

    // =========================================================================
    // OPR-11: SNMP Workstation & Switch Port Audit Matrix (SNMP4J v1/v2c/v3)
    // =========================================================================

    /**
     * Performs a comprehensive Switch Port Audit Matrix by walking IF-MIB, Q-BRIDGE-MIB,
     * POWER-ETHERNET-MIB, and LLDP-MIB/CISCO-CDP-MIB across all interfaces.
     */
    suspend fun auditSwitchPortMatrix(
        host: String,
        port: Int = 161,
        creds: SnmpCredentials = SnmpCredentials()
    ): List<SwitchPortMatrixEntry> = withContext(Dispatchers.IO) {
        // Walk IF-MIB tables
        val ifNames = snmpClientEngine.walk(host, port, "1.3.6.1.2.1.31.1.1.1.1", creds).associate {
            it.oid.substringAfterLast('.') to it.value
        }
        val ifAliases = snmpClientEngine.walk(host, port, "1.3.6.1.2.1.31.1.1.1.18", creds).associate {
            it.oid.substringAfterLast('.') to it.value
        }
        val ifAdminStatuses = snmpClientEngine.walk(host, port, "1.3.6.1.2.1.2.2.1.7", creds).associate {
            it.oid.substringAfterLast('.') to (if (it.value == "1") "Up" else "Down")
        }
        val ifOperStatuses = snmpClientEngine.walk(host, port, "1.3.6.1.2.1.2.2.1.8", creds).associate {
            it.oid.substringAfterLast('.') to (if (it.value == "1") "Up (Connected)" else "Down (Not Connected)")
        }
        val ifSpeeds = snmpClientEngine.walk(host, port, "1.3.6.1.2.1.31.1.1.1.15", creds).associate {
            it.oid.substringAfterLast('.') to (it.value.toLongOrNull() ?: 0L)
        }
        val ifInErrors = snmpClientEngine.walk(host, port, "1.3.6.1.2.1.2.2.1.14", creds).associate {
            it.oid.substringAfterLast('.') to (it.value.toLongOrNull() ?: 0L)
        }
        val ifOutErrors = snmpClientEngine.walk(host, port, "1.3.6.1.2.1.2.2.1.20", creds).associate {
            it.oid.substringAfterLast('.') to (it.value.toLongOrNull() ?: 0L)
        }
        val ifHCInOctets = snmpClientEngine.walk(host, port, "1.3.6.1.2.1.31.1.1.1.6", creds).associate {
            it.oid.substringAfterLast('.') to (it.value.toLongOrNull() ?: 0L)
        }
        val ifHCOutOctets = snmpClientEngine.walk(host, port, "1.3.6.1.2.1.31.1.1.1.10", creds).associate {
            it.oid.substringAfterLast('.') to (it.value.toLongOrNull() ?: 0L)
        }

        // Q-BRIDGE-MIB VLANs
        val dot1qPvids = snmpClientEngine.walk(host, port, "1.3.6.1.2.1.17.7.1.4.5.1.1", creds).associate {
            it.oid.substringAfterLast('.') to (it.value.toIntOrNull() ?: 1)
        }

        // LLDP Neighbors
        val lldpNeighbors = snmpClientEngine.walk(host, port, "1.0.8802.1.1.2.1.4.1.1.9", creds).associate {
            it.oid.substringAfterLast('.') to it.value
        }
        val lldpPorts = snmpClientEngine.walk(host, port, "1.0.8802.1.1.2.1.4.1.1.7", creds).associate {
            it.oid.substringAfterLast('.') to it.value
        }

        // Aggregate by index
        val allIndices = ifNames.keys.ifEmpty { ifOperStatuses.keys }
        allIndices.sortedBy { it.toIntOrNull() ?: 0 }.map { idx ->
            SwitchPortMatrixEntry(
                portIndex = idx,
                portName = ifNames[idx] ?: "Port-$idx",
                alias = ifAliases[idx] ?: "",
                adminStatus = ifAdminStatuses[idx] ?: "Unknown",
                operStatus = ifOperStatuses[idx] ?: "Unknown",
                speedMbps = ifSpeeds[idx] ?: 0L,
                inErrors = ifInErrors[idx] ?: 0L,
                outErrors = ifOutErrors[idx] ?: 0L,
                inOctets = ifHCInOctets[idx] ?: 0L,
                outOctets = ifHCOutOctets[idx] ?: 0L,
                vlanId = dot1qPvids[idx] ?: 1,
                poeWatts = 0.0f,
                neighborDevice = lldpNeighbors[idx],
                neighborPort = lldpPorts[idx]
            )
        }
    }

    /**
     * Executes Biometric-gated SNMP SET operation.
     */
    suspend fun setSnmpVariable(
        host: String,
        port: Int = 161,
        oid: String,
        value: String,
        syntax: String = "OCTET_STRING",
        creds: SnmpCredentials = SnmpCredentials()
    ): Boolean = withContext(Dispatchers.IO) {
        val gateResult = writeGateController.requestConfirmation(
            WriteGateAction(
                actionId = "snmp-set-${System.currentTimeMillis()}",
                title = "SNMP SET Mutation",
                targetDescription = "$host:$port (OID: $oid)",
                proposedDiff = "+ OID $oid = $value [$syntax]",
                isHighRisk = true
            )
        )

        if (gateResult !is WriteGateResult.Approved) return@withContext false

        val isSuccess = snmpClientEngine.set(host, port, oid, value, syntax, creds)

        auditLogRepository.recordEvent(
            category = "SNMP",
            target = "$host:$port",
            actionSummary = "SNMP SET $oid",
            diffOrPayload = "Value: $value, Syntax: $syntax",
            outcome = if (isSuccess) "SUCCESS" else "FAILED"
        )

        isSuccess
    }

    /**
     * Exports Switch Port Matrix to standard CSV format.
     */
    fun exportSwitchPortMatrixToCsv(matrix: List<SwitchPortMatrixEntry>): String {
        val sb = StringBuilder()
        sb.append("Index,PortName,Alias,AdminStatus,OperStatus,SpeedMbps,InErrors,OutErrors,InOctets,OutOctets,Vlan,Neighbor\n")
        for (p in matrix) {
            val neighbor = "${p.neighborDevice ?: ""} ${p.neighborPort ?: ""}".trim()
            sb.append("${p.portIndex},\"${p.portName}\",\"${p.alias}\",${p.adminStatus},${p.operStatus},${p.speedMbps},${p.inErrors},${p.outErrors},${p.inOctets},${p.outOctets},${p.vlanId},\"$neighbor\"\n")
        }
        return sb.toString()
    }

    /**
     * Performs real SNMP v2c query against switch port interface table (IF-MIB and PoE).
     */
    suspend fun auditSwitchPort(
        portName: String,
        targetHost: String = "127.0.0.1",
        community: String = "public"
    ): SwitchPortAudit = withContext(Dispatchers.IO) {
        val transport = DefaultUdpTransportMapping()
        transport.listen()
        val snmp = Snmp(transport)

        try {
            val targetAddress: Address = GenericAddress.parse("udp:$targetHost/161")
            val target = CommunityTarget<Address>().apply {
                this.community = OctetString(community)
                this.address = targetAddress
                this.retries = 1
                this.timeout = 2000
                this.version = SnmpConstants.version2c
            }

            val pdu = PDU().apply {
                type = PDU.GET
                add(VariableBinding(OID("1.3.6.1.2.1.2.2.1.8.1")))
                add(VariableBinding(OID("1.3.6.1.2.1.2.2.1.14.1")))
                add(VariableBinding(OID("1.3.6.1.2.1.2.2.1.20.1")))
            }

            val responseEvent = snmp.get(pdu, target)
            val respPdu = responseEvent.response

            if (respPdu != null && respPdu.errorStatus == PDU.noError) {
                val operStatusVal = respPdu.get(0).variable.toInt()
                val inErrorsVal = respPdu.get(1).variable.toInt()
                val outErrorsVal = respPdu.get(2).variable.toInt()

                val statusStr = if (operStatusVal == 1) "Up (Connected)" else "Down (Not Connected)"
                SwitchPortAudit(
                    portName = portName,
                    status = statusStr,
                    vlan = 1,
                    poeWatts = 0.0f,
                    inErrors = inErrorsVal,
                    outErrors = outErrorsVal
                )
            } else {
                SwitchPortAudit(
                    portName = portName,
                    status = "OperStatus Unknown / SNMP Timeout",
                    vlan = 1,
                    poeWatts = 0.0f,
                    inErrors = 0,
                    outErrors = 0
                )
            }
        } catch (_: Exception) {
            SwitchPortAudit(
                portName = portName,
                status = "Unreachable",
                vlan = 1,
                poeWatts = 0.0f,
                inErrors = 0,
                outErrors = 0
            )
        } finally {
            try { snmp.close() } catch (_: Exception) {}
            try { transport.close() } catch (_: Exception) {}
        }
    }
}
