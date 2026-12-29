package `in`.enterweb.slinger.feature.operate.engine

import `in`.enterweb.slinger.core.data.local.CommandSnippetDao
import `in`.enterweb.slinger.core.data.local.CommandSnippetEntity
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CommandSnippetEngine @Inject constructor(
    private val commandSnippetDao: CommandSnippetDao
) {

    private val defaultPresets = listOf(
        CommandSnippetEntity(
            id = "preset-cisco-route",
            workspaceId = "default_workspace",
            title = "Cisco Show IP Route Prefix",
            category = "Cisco",
            commandTemplate = "show ip route {{prefix}}",
            description = "Inspect route table entry for specific destination",
            variablesJson = "[\"prefix\"]",
            isPreset = true,
            createdAtEpochMs = 1700000000000L
        ),
        CommandSnippetEntity(
            id = "preset-cisco-intf-status",
            workspaceId = "default_workspace",
            title = "Cisco Show Interface Status",
            category = "Cisco",
            commandTemplate = "show interfaces {{interface}} status",
            description = "Check VLAN, duplex, speed, and transceiver status",
            variablesJson = "[\"interface\"]",
            isPreset = true,
            createdAtEpochMs = 1700000000000L
        ),
        CommandSnippetEntity(
            id = "preset-fortigate-route",
            workspaceId = "default_workspace",
            title = "FortiGate Routing Table",
            category = "FortiGate",
            commandTemplate = "get router info routing-table all",
            description = "Dump full FortiOS FIB routing table",
            variablesJson = "[]",
            isPreset = true,
            createdAtEpochMs = 1700000000000L
        ),
        CommandSnippetEntity(
            id = "preset-linux-journal",
            workspaceId = "default_workspace",
            title = "Linux Tail Systemd Service Logs",
            category = "Linux",
            commandTemplate = "journalctl -u {{service}} -n {{lines}} --no-pager",
            description = "Inspect latest log entries for systemd unit",
            variablesJson = "[\"service\",\"lines\"]",
            isPreset = true,
            createdAtEpochMs = 1700000000000L
        ),
        CommandSnippetEntity(
            id = "preset-linux-sockets",
            workspaceId = "default_workspace",
            title = "Linux Listening Ports",
            category = "Linux",
            commandTemplate = "ss -tulpn | grep {{port}}",
            description = "Find process listening on specific TCP/UDP port",
            variablesJson = "[\"port\"]",
            isPreset = true,
            createdAtEpochMs = 1700000000000L
        ),
        CommandSnippetEntity(
            id = "preset-win-service",
            workspaceId = "default_workspace",
            title = "Windows PowerShell Service Status",
            category = "Windows",
            commandTemplate = "Get-Service -Name {{service}} | Select-Object Status, Name, DisplayName",
            description = "Check Windows Service state",
            variablesJson = "[\"service\"]",
            isPreset = true,
            createdAtEpochMs = 1700000000000L
        ),
        CommandSnippetEntity(
            id = "preset-sql-activity",
            workspaceId = "default_workspace",
            title = "PostgreSQL Active Queries & Locks",
            category = "SQL",
            commandTemplate = "SELECT pid, usename, client_addr, state, query, age(clock_timestamp(), query_start) FROM pg_stat_activity WHERE state != 'idle';",
            description = "List currently executing PostgreSQL queries",
            variablesJson = "[]",
            isPreset = true,
            createdAtEpochMs = 1700000000000L
        ),
        CommandSnippetEntity(
            id = "preset-redis-info",
            workspaceId = "default_workspace",
            title = "Redis Memory & Client Stats",
            category = "Redis",
            commandTemplate = "INFO {{section}}",
            description = "Query Redis stats section (memory, server, clients, stats)",
            variablesJson = "[\"section\"]",
            isPreset = true,
            createdAtEpochMs = 1700000000000L
        )
    )

    suspend fun ensurePresetsLoaded() {
        commandSnippetDao.insertAll(defaultPresets)
    }

    fun getSnippets(workspaceId: String): Flow<List<CommandSnippetEntity>> =
        commandSnippetDao.getSnippetsByWorkspace(workspaceId)

    fun getSnippetsByCategory(workspaceId: String, category: String): Flow<List<CommandSnippetEntity>> =
        commandSnippetDao.getSnippetsByCategory(workspaceId, category)

    fun searchSnippets(workspaceId: String, query: String): Flow<List<CommandSnippetEntity>> =
        commandSnippetDao.searchSnippets(workspaceId, query)

    suspend fun saveSnippet(
        id: String? = null,
        workspaceId: String = "default_workspace",
        title: String,
        category: String,
        commandTemplate: String,
        description: String = ""
    ): CommandSnippetEntity {
        val extractedVars = extractVariables(commandTemplate)
        val varsJson = JSONArray(extractedVars).toString()

        val entity = CommandSnippetEntity(
            id = id ?: "snip-${UUID.randomUUID().toString().take(8)}",
            workspaceId = workspaceId,
            title = title,
            category = category,
            commandTemplate = commandTemplate,
            description = description,
            variablesJson = varsJson,
            isPreset = false,
            createdAtEpochMs = System.currentTimeMillis()
        )
        commandSnippetDao.insertOrUpdate(entity)
        return entity
    }

    suspend fun deleteSnippet(id: String) {
        commandSnippetDao.deleteById(id)
    }

    fun extractVariables(template: String): List<String> {
        val regex = Regex("""\{\{([a-zA-Z0-9_\-]+)\}\}""")
        return regex.findAll(template).map { it.groupValues[1] }.distinct().toList()
    }

    fun renderSnippet(template: String, values: Map<String, String>): String {
        var result = template
        for ((k, v) in values) {
            result = result.replace("{{$k}}", v)
        }
        return result
    }
}
