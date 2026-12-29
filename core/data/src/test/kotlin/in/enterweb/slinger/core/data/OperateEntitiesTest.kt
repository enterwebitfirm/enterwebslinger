package `in`.enterweb.slinger.core.data

import `in`.enterweb.slinger.core.data.local.CommandSnippetEntity
import `in`.enterweb.slinger.core.data.local.DeviceConfigBackupEntity
import `in`.enterweb.slinger.core.data.local.OperateDeviceEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OperateEntitiesTest {

    @Test
    fun testOperateDeviceEntityDefaults() {
        val dev = OperateDeviceEntity(
            id = "dev-101",
            workspaceId = "ws-prod",
            name = "sw-core-01",
            hostOrIp = "10.0.0.1",
            vendor = "Cisco",
            osType = "IOS-XE",
            deviceType = "SWITCH"
        )

        assertEquals("dev-101", dev.id)
        assertEquals("ws-prod", dev.workspaceId)
        assertEquals("sw-core-01", dev.name)
        assertEquals("10.0.0.1", dev.hostOrIp)
        assertEquals("Cisco", dev.vendor)
        assertEquals("SWITCH", dev.deviceType)
        assertEquals("[\"SSH\"]", dev.enabledProtocolsJson)
        assertEquals("{}", dev.portOverridesJson)
    }

    @Test
    fun testCommandSnippetEntityDefaults() {
        val snippet = CommandSnippetEntity(
            id = "snip-cisco-1",
            workspaceId = "default_workspace",
            title = "Show IP Route Prefix",
            category = "Cisco",
            commandTemplate = "show ip route {{prefix}}",
            description = "Inspect route table entry for specific destination",
            variablesJson = "[\"prefix\"]",
            isPreset = true
        )

        assertEquals("snip-cisco-1", snippet.id)
        assertTrue(snippet.isPreset)
        assertEquals("Cisco", snippet.category)
        assertTrue(snippet.commandTemplate.contains("{{prefix}}"))
    }

    @Test
    fun testDeviceConfigBackupEntity() {
        val backup = DeviceConfigBackupEntity(
            id = "bak-1",
            workspaceId = "ws-1",
            deviceId = "dev-1",
            deviceName = "rtr-edge-01",
            vendor = "MikroTik",
            configContent = "/export verbose",
            checksumSha256 = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            isGolden = true,
            capturedAtEpochMs = 1700000000000L
        )

        assertEquals("bak-1", backup.id)
        assertTrue(backup.isGolden)
        assertEquals("MikroTik", backup.vendor)
    }
}
