package `in`.enterweb.slinger.core.data.workspace

import `in`.enterweb.slinger.core.data.local.HostProfileEntity
import `in`.enterweb.slinger.core.data.local.VaultCredentialEntity
import `in`.enterweb.slinger.core.data.local.WorkspaceEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkspaceScopingTest {

    @Test
    fun testDefaultWorkspaceCreationProperties() {
        val defaultWs = WorkspaceEntity.createDefault()
        assertEquals(WorkspaceEntity.DEFAULT_WORKSPACE_ID, defaultWs.id)
        assertTrue(defaultWs.isDefault)
        assertEquals("DEFAULT", defaultWs.clientCode)
    }

    @Test
    fun testHostProfileWorkspaceScoping() {
        val clientAHost = HostProfileEntity(
            ipAddress = "10.0.1.1",
            macAddress = "00:11:22:33:44:55",
            nickname = "Client A Firewall",
            vendor = "Fortinet",
            lastSeenEpochMs = 1000L,
            workspaceId = "ws_client_a"
        )

        val clientBHost = HostProfileEntity(
            ipAddress = "10.0.1.1", // Same IP in different workspace
            macAddress = "AA:BB:CC:DD:EE:FF",
            nickname = "Client B Router",
            vendor = "MikroTik",
            lastSeenEpochMs = 2000L,
            workspaceId = "ws_client_b"
        )

        val allHosts = listOf(clientAHost, clientBHost)

        val scopedToA = allHosts.filter { it.workspaceId == "ws_client_a" }
        assertEquals(1, scopedToA.size)
        assertEquals("Client A Firewall", scopedToA.first().nickname)

        val scopedToB = allHosts.filter { it.workspaceId == "ws_client_b" }
        assertEquals(1, scopedToB.size)
        assertEquals("Client B Router", scopedToB.first().nickname)
    }

    @Test
    fun testVaultCredentialWorkspaceScopingWithGlobalKeys() {
        val clientACred = VaultCredentialEntity(
            id = "cred_a",
            type = "SSH_KEY",
            title = "Client A Switch SSH",
            username = "admin",
            targetHost = "10.10.1.1",
            encryptedBlob = byteArrayOf(1, 2, 3),
            createdAtEpochMs = 1000L,
            lastUsedEpochMs = null,
            workspaceId = "ws_client_a",
            isGlobal = false
        )

        val clientBCred = VaultCredentialEntity(
            id = "cred_b",
            type = "PASSWORD",
            title = "Client B Domain Admin",
            username = "administrator",
            targetHost = "dc01.clientb.corp",
            encryptedBlob = byteArrayOf(4, 5, 6),
            createdAtEpochMs = 2000L,
            lastUsedEpochMs = null,
            workspaceId = "ws_client_b",
            isGlobal = false
        )

        val sharedApiKey = VaultCredentialEntity(
            id = "cred_global_gemini",
            type = "API_TOKEN",
            title = "Global Gemini Cloud Key",
            username = null,
            targetHost = "api.generativeai.google",
            encryptedBlob = byteArrayOf(7, 8, 9),
            createdAtEpochMs = 3000L,
            lastUsedEpochMs = null,
            workspaceId = "default_workspace",
            isGlobal = true
        )

        val allCredentials = listOf(clientACred, clientBCred, sharedApiKey)

        // While in Client A workspace, only Client A creds + Global keys should be visible
        val visibleInA = allCredentials.filter { it.workspaceId == "ws_client_a" || it.isGlobal }
        assertEquals(2, visibleInA.size)
        assertTrue(visibleInA.any { it.id == "cred_a" })
        assertTrue(visibleInA.any { it.id == "cred_global_gemini" })
        assertFalse(visibleInA.any { it.id == "cred_b" })

        // While in Client B workspace, only Client B creds + Global keys should be visible
        val visibleInB = allCredentials.filter { it.workspaceId == "ws_client_b" || it.isGlobal }
        assertEquals(2, visibleInB.size)
        assertTrue(visibleInB.any { it.id == "cred_b" })
        assertTrue(visibleInB.any { it.id == "cred_global_gemini" })
        assertFalse(visibleInB.any { it.id == "cred_a" })
    }
}
