package `in`.enterweb.slinger.core.security

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CredentialVaultTest {

    private lateinit var mockVault: CredentialVault
    private val memoryStore = mutableMapOf<String, ByteArray>()
    private val credentialList = mutableListOf<VaultCredential>()

    @Before
    fun setUp() {
        mockVault = object : CredentialVault {
            override suspend fun encryptSecret(keyAlias: String, plaintext: ByteArray): ByteArray {
                val copy = plaintext.clone()
                for (i in copy.indices) copy[i] = (copy[i].toInt() xor 0x5A).toByte()
                return copy
            }

            override suspend fun decryptSecret(keyAlias: String, ciphertext: ByteArray): ByteArray {
                val copy = ciphertext.clone()
                for (i in copy.indices) copy[i] = (copy[i].toInt() xor 0x5A).toByte()
                return copy
            }

            override suspend fun storeSecret(alias: String, secret: String) {
                memoryStore[alias] = secret.toByteArray(Charsets.UTF_8)
            }

            override suspend fun getSecret(alias: String): String? {
                return memoryStore[alias]?.let { String(it, Charsets.UTF_8) }
            }

            override suspend fun deleteSecret(alias: String) {
                memoryStore.remove(alias)
            }

            override suspend fun saveCredential(credential: VaultCredential, secretPayload: ByteArray) {
                credentialList.removeAll { it.id == credential.id }
                credentialList.add(credential)
                val encrypted = encryptSecret(credential.id, secretPayload)
                memoryStore["cred_${credential.id}"] = encrypted
            }

            override suspend fun getCredentialPayload(id: String): ByteArray? {
                val encrypted = memoryStore["cred_$id"] ?: return null
                return decryptSecret(id, encrypted)
            }

            override suspend fun listCredentials(type: CredentialType?, workspaceId: String?): List<VaultCredential> {
                return if (type == null) credentialList else credentialList.filter { it.type == type }
            }

            override suspend fun deleteCredential(id: String) {
                credentialList.removeAll { it.id == id }
                memoryStore.remove("cred_$id")
            }

            override fun isHardwareBacked(): Boolean = true
        }
    }

    @Test
    fun testSshKeyCredentialCrud() = runTest {
        val sshKeyCred = VaultCredential(
            id = "ssh_prod_core_01",
            type = CredentialType.SSH_KEY,
            title = "Prod Core Router Ed25519",
            username = "admin",
            targetHost = "10.0.10.1"
        )
        val privateKeyBytes = "-----BEGIN OPENSSH PRIVATE KEY-----test-----END OPENSSH PRIVATE KEY-----".toByteArray()

        mockVault.saveCredential(sshKeyCred, privateKeyBytes)

        val retrieved = mockVault.getCredentialPayload("ssh_prod_core_01")
        assertNotNull(retrieved)
        assertEquals(String(privateKeyBytes), String(retrieved!!))

        val list = mockVault.listCredentials(CredentialType.SSH_KEY)
        assertEquals(1, list.size)
        assertEquals("Prod Core Router Ed25519", list[0].title)

        mockVault.deleteCredential("ssh_prod_core_01")
        val afterDelete = mockVault.getCredentialPayload("ssh_prod_core_01")
        assertTrue(afterDelete == null)
    }

    @Test
    fun testAllCredentialTypesFilter() = runTest {
        mockVault.saveCredential(
            VaultCredential("c1", CredentialType.PASSWORD, "Web Admin", "admin", "192.168.1.1"),
            "secret123".toByteArray()
        )
        mockVault.saveCredential(
            VaultCredential("c2", CredentialType.PKCS12_CERT, "Radius Client Cert", null, "radius.local"),
            "cert_bytes".toByteArray()
        )
        mockVault.saveCredential(
            VaultCredential("c3", CredentialType.AD_CREDENTIAL, "Domain Admin", "netadmin@corp.local", "dc01.corp.local"),
            "corp_pass".toByteArray()
        )
        mockVault.saveCredential(
            VaultCredential("c4", CredentialType.API_TOKEN, "NetBox REST Token", null, "netbox.internal"),
            "token_xyz".toByteArray()
        )

        assertEquals(4, mockVault.listCredentials().size)
        assertEquals(1, mockVault.listCredentials(CredentialType.PASSWORD).size)
        assertEquals(1, mockVault.listCredentials(CredentialType.PKCS12_CERT).size)
        assertEquals(1, mockVault.listCredentials(CredentialType.AD_CREDENTIAL).size)
        assertEquals(1, mockVault.listCredentials(CredentialType.API_TOKEN).size)
    }
}
