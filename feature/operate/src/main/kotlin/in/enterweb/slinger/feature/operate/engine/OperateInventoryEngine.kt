package `in`.enterweb.slinger.feature.operate.engine

import `in`.enterweb.slinger.core.data.local.OperateDeviceDao
import `in`.enterweb.slinger.core.data.local.OperateDeviceEntity
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OperateInventoryEngine @Inject constructor(
    private val operateDeviceDao: OperateDeviceDao
) {

    fun getDevices(workspaceId: String): Flow<List<OperateDeviceEntity>> =
        operateDeviceDao.getDevicesByWorkspace(workspaceId)

    suspend fun getDevice(id: String): OperateDeviceEntity? =
        operateDeviceDao.getDeviceById(id)

    fun searchDevices(workspaceId: String, query: String): Flow<List<OperateDeviceEntity>> =
        operateDeviceDao.searchDevicesByWorkspace(workspaceId, query)

    suspend fun saveDevice(
        id: String? = null,
        workspaceId: String = "default_workspace",
        name: String,
        hostOrIp: String,
        vendor: String = "Generic",
        osType: String = "Linux",
        deviceType: String = "SERVER",
        credentialId: String? = null,
        enabledProtocols: List<String> = listOf("SSH"),
        portOverrides: Map<String, Int> = emptyMap(),
        tags: List<String> = emptyList(),
        notes: String = ""
    ): OperateDeviceEntity {
        val protocolsJson = JSONArray(enabledProtocols).toString()
        val tagsJson = JSONArray(tags).toString()
        val portsJson = JSONObject(portOverrides as Map<*, *>).toString()

        val entity = OperateDeviceEntity(
            id = id ?: "dev-${UUID.randomUUID().toString().take(8)}",
            workspaceId = workspaceId,
            name = name,
            hostOrIp = hostOrIp,
            vendor = vendor,
            osType = osType,
            deviceType = deviceType,
            credentialId = credentialId,
            enabledProtocolsJson = protocolsJson,
            portOverridesJson = portsJson,
            tagsJson = tagsJson,
            notes = notes,
            lastSeenEpochMs = System.currentTimeMillis()
        )
        operateDeviceDao.insertOrUpdate(entity)
        return entity
    }

    suspend fun deleteDevice(id: String) {
        operateDeviceDao.deleteById(id)
    }

    fun parseProtocols(entity: OperateDeviceEntity): List<String> {
        return try {
            val arr = JSONArray(entity.enabledProtocolsJson)
            (0 until arr.length()).map { arr.getString(it) }
        } catch (_: Exception) {
            listOf("SSH")
        }
    }

    fun parsePortOverrides(entity: OperateDeviceEntity): Map<String, Int> {
        return try {
            val obj = JSONObject(entity.portOverridesJson)
            val map = mutableMapOf<String, Int>()
            for (key in obj.keys()) {
                map[key] = obj.optInt(key)
            }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }
}
