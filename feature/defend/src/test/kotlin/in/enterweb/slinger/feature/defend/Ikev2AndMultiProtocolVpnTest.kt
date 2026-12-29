package `in`.enterweb.slinger.feature.defend

import android.content.Context
import `in`.enterweb.slinger.core.data.local.VpnProfileDao
import `in`.enterweb.slinger.core.data.local.VpnProfileEntity
import `in`.enterweb.slinger.core.data.workspace.WorkspaceManager
import `in`.enterweb.slinger.core.security.CredentialType
import `in`.enterweb.slinger.core.security.CredentialVault
import `in`.enterweb.slinger.core.security.VaultCredential
import `in`.enterweb.slinger.feature.defend.engine.Ikev2ProtocolEngine
import `in`.enterweb.slinger.feature.defend.engine.OpenVpnProtocolParser
import `in`.enterweb.slinger.feature.defend.engine.VpnProfileManager
import `in`.enterweb.slinger.feature.defend.engine.VpnProtocolType
import `in`.enterweb.slinger.feature.defend.engine.VpnWorkbenchEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`

class Ikev2AndMultiProtocolVpnTest {

    private lateinit var mockContext: Context
    private lateinit var ikev2Engine: Ikev2ProtocolEngine
    private lateinit var mockDao: VpnProfileDao
    private lateinit var mockWsManager: WorkspaceManager
    private lateinit var fakeVault: FakeTestCredentialVault
    private lateinit var profileManager: VpnProfileManager

    class FakeTestCredentialVault : CredentialVault {
        val saved = mutableMapOf<String, Pair<VaultCredential, ByteArray>>()
        val deleted = mutableListOf<String>()

        override suspend fun encryptSecret(keyAlias: String, plaintext: ByteArray): ByteArray = plaintext
        override suspend fun decryptSecret(keyAlias: String, ciphertext: ByteArray): ByteArray = ciphertext
        override suspend fun storeSecret(alias: String, secret: String) {}
        override suspend fun getSecret(alias: String): String? = null
        override suspend fun deleteSecret(alias: String) { deleted.add(alias) }
        override suspend fun saveCredential(credential: VaultCredential, secretPayload: ByteArray) {
            saved[credential.id] = Pair(credential, secretPayload)
        }
        override suspend fun getCredentialPayload(id: String): ByteArray? = saved[id]?.second
        override suspend fun listCredentials(type: CredentialType?, workspaceId: String?): List<VaultCredential> = saved.values.map { it.first }
        override suspend fun deleteCredential(id: String) {
            deleted.add(id)
            saved.remove(id)
        }
        override fun isHardwareBacked(): Boolean = true
    }

    @Before
    fun setUp() {
        mockContext = mock(Context::class.java)
        ikev2Engine = Ikev2ProtocolEngine(mockContext)

        mockDao = mock(VpnProfileDao::class.java)
        mockWsManager = mock(WorkspaceManager::class.java)
        `when`(mockWsManager.activeWorkspaceId).thenReturn(MutableStateFlow("default_workspace"))

        fakeVault = FakeTestCredentialVault()

        profileManager = VpnProfileManager(
            vpnProfileDao = mockDao,
            workspaceManager = mockWsManager,
            credentialVault = fakeVault,
            openVpnParser = OpenVpnProtocolParser(),
            vpnWorkbenchEngine = VpnWorkbenchEngine()
        )
    }

    @Test
    fun testIkev2Validation_validConfigPasses() {
        val result = ikev2Engine.validateIkev2Config(
            serverAddress = "vpn.ikev2.enterweb.in",
            remoteIdentity = "vpn.ikev2.enterweb.in",
            mtu = 1400,
            authMethod = "PSK",
            passwordOrPsk = "SecretPsk123"
        )
        assertTrue(result.isValid)
    }

    @Test
    fun testIkev2Validation_mtuUnder1280Fails() {
        val result = ikev2Engine.validateIkev2Config(
            serverAddress = "vpn.ikev2.enterweb.in",
            remoteIdentity = "vpn.ikev2.enterweb.in",
            mtu = 1200, // Invalid: Android Ikev2VpnProfile enforces >= 1280
            authMethod = "PSK",
            passwordOrPsk = "SecretPsk123"
        )
        assertFalse(result.isValid)
        assertTrue(result.errorMessage!!.contains("1280"))
    }

    @Test
    fun testIkev2Validation_blankServerAddressFails() {
        val result = ikev2Engine.validateIkev2Config(
            serverAddress = "",
            remoteIdentity = "vpn.ikev2.enterweb.in",
            mtu = 1400,
            authMethod = "PSK",
            passwordOrPsk = "SecretPsk123"
        )
        assertFalse(result.isValid)
    }

    @Test
    fun testIkev2Validation_eapRequiresUsernameAndPassword() {
        val result = ikev2Engine.validateIkev2Config(
            serverAddress = "vpn.corp.com",
            remoteIdentity = "vpn.corp.com",
            mtu = 1400,
            authMethod = "EAP_MSCHAPV2",
            username = "",
            passwordOrPsk = "password"
        )
        assertFalse(result.isValid)
    }

    @Test
    fun testAnyConnectXmlProfileParsing() {
        val xmlProfile = """
            <?xml version="1.0" encoding="UTF-8"?>
            <AnyConnectProfile xmlns="http://schemas.xmlsoap.org/encoding/">
                <ServerList>
                    <HostEntry>
                        <HostName>Corporate AnyConnect Gateway</HostName>
                        <HostAddress>vpn.cisco.enterweb.in</HostAddress>
                        <UserGroup>Engineers</UserGroup>
                    </HostEntry>
                </ServerList>
            </AnyConnectProfile>
        """.trimIndent()

        val parsed = profileManager.parsePcfOrXmlText(xmlProfile)
        assertEquals(VpnProtocolType.SSL_VPN, parsed.protocol)
        assertEquals("vpn.cisco.enterweb.in", parsed.remoteHost)
        assertEquals(443, parsed.remotePort)
        assertEquals("Corporate AnyConnect Gateway", parsed.profileName)
    }

    @Test
    fun testCiscoPcfConfigParsing() {
        val pcfText = """
            [main]
            Description=Branch Office Gateway
            Host=pcf.vpn.enterweb.in
            GroupName=BranchUsers
            GroupPwd=
        """.trimIndent()

        val parsed = profileManager.parsePcfOrXmlText(pcfText)
        assertEquals(VpnProtocolType.SSL_VPN, parsed.protocol)
        assertEquals("pcf.vpn.enterweb.in", parsed.remoteHost)
        assertEquals("Branch Office Gateway", parsed.profileName)
    }

    @Test
    fun testAutoDetectAndParse_wireguard() {
        val wgConf = """
            [Interface]
            PrivateKey = aaaaa=
            Address = 10.0.0.2/32

            [Peer]
            PublicKey = bbbbb=
            Endpoint = wg.enterweb.in:51820
            AllowedIPs = 0.0.0.0/0
        """.trimIndent()

        val profile = profileManager.autoDetectAndParse(wgConf, "WG Test")
        assertEquals(VpnProtocolType.WIREGUARD, profile.protocol)
        assertEquals("wg.enterweb.in", profile.remoteHost)
        assertEquals(51820, profile.remotePort)
    }

    @Test
    fun testAutoDetectAndParse_openvpn() {
        val ovpn = """
            client
            dev tun
            proto udp
            remote ovpn.enterweb.in 1194
        """.trimIndent()

        val profile = profileManager.autoDetectAndParse(ovpn, "OVPN Test")
        assertEquals(VpnProtocolType.OPENVPN, profile.protocol)
        assertEquals("ovpn.enterweb.in", profile.remoteHost)
        assertEquals(1194, profile.remotePort)
    }

    @Test
    fun testVpnProfileDuplicationAndExport() = runBlocking {
        val entity = VpnProfileEntity(
            id = "vpn_orig_123",
            workspaceId = "default_workspace",
            profileName = "Production Tunnel",
            protocol = "WIREGUARD",
            remoteHost = "gw.enterweb.in",
            remotePort = 51820,
            configJson = "{\"peerPublicKey\":\"pubkey123==\",\"allowedIps\":\"0.0.0.0/0\"}",
            secretVaultAlias = "vpn_secret_vpn_orig_123",
            splitTunnelMode = "ALL_APPS",
            splitTunnelPackagesJson = "[]",
            customDns = "1.1.1.1",
            customMtu = 1420
        )

        `when`(mockDao.getProfileById("vpn_orig_123")).thenReturn(entity)
        fakeVault.saveCredential(
            VaultCredential(id = "vpn_secret_vpn_orig_123", type = CredentialType.PASSWORD, title = "test"),
            "myPrivKey==".toByteArray(Charsets.UTF_8)
        )

        val duplicatedId = profileManager.duplicateProfile("vpn_orig_123")
        assertNotNull(duplicatedId)

        val exported = profileManager.exportConfig(entity)
        assertTrue(exported.contains("[Interface]"))
        assertTrue(exported.contains("PrivateKey = myPrivKey=="))
        assertTrue(exported.contains("Endpoint = gw.enterweb.in:51820"))
    }

    @Test
    fun testProfileDelete_wipesVaultSecretAndDao() = runBlocking {
        val entity = VpnProfileEntity(
            id = "vpn_to_delete",
            workspaceId = "default_workspace",
            profileName = "Delete Me",
            protocol = "WIREGUARD",
            remoteHost = "gw.delete.com",
            remotePort = 51820,
            configJson = "{}",
            secretVaultAlias = "vpn_secret_vpn_to_delete"
        )
        `when`(mockDao.getProfileById("vpn_to_delete")).thenReturn(entity)
        fakeVault.saveCredential(
            VaultCredential(id = "vpn_secret_vpn_to_delete", type = CredentialType.PASSWORD, title = "test"),
            "secretBytes".toByteArray()
        )

        profileManager.deleteProfile("vpn_to_delete")

        assertTrue(fakeVault.deleted.contains("vpn_secret_vpn_to_delete"))
        verify(mockDao).deleteById("vpn_to_delete")
    }

    @Test
    fun testProfileSave_encryptsSecretInVault() = runBlocking {
        val profile = `in`.enterweb.slinger.feature.defend.engine.UnifiedVpnProfile(
            id = "vpn_save_test",
            profileName = "WireGuard Tunnel",
            protocol = VpnProtocolType.WIREGUARD,
            remoteHost = "wg.save.com",
            remotePort = 51820,
            secretPayload = "mySecretPrivateKey123"
        )

        val savedId = profileManager.saveProfile(profile)
        assertEquals("vpn_save_test", savedId)

        val savedSecretBytes = fakeVault.getCredentialPayload("vpn_secret_vpn_save_test")
        assertNotNull(savedSecretBytes)
        assertEquals("mySecretPrivateKey123", String(savedSecretBytes!!, Charsets.UTF_8))
    }

    @Test
    fun testSslVpnCertificatePinning() {
        val stateTracker = `in`.enterweb.slinger.core.network.vpn.VpnStateTracker()
        val sslEngine = `in`.enterweb.slinger.feature.defend.engine.SslVpnProtocolEngine(stateTracker)

        val host = "vpn.internal.enterweb.in"
        val fingerprint = "E3:B0:C4:42:98:FC:1C:14:9A:FB:F4:C8:99:6F:B9:24:27:AE:41:E4:64:9B:93:4C:A4:95:99:1B:78:52:B8:55"

        assertFalse(sslEngine.isCertificatePinned(host, fingerprint))

        sslEngine.pinCertificate(host, fingerprint)
        assertTrue(sslEngine.isCertificatePinned(host, fingerprint))
        assertFalse(sslEngine.isCertificatePinned(host, "DIFF_FINGERPRINT"))
    }
}
