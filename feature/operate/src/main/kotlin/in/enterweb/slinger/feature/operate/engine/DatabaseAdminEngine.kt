package `in`.enterweb.slinger.feature.operate.engine

import `in`.enterweb.slinger.core.data.repository.AuditLogRepository
import `in`.enterweb.slinger.core.network.database.MySqlWireClient
import `in`.enterweb.slinger.core.network.database.PostgreSqlWireClient
import `in`.enterweb.slinger.core.security.WriteGateAction
import `in`.enterweb.slinger.core.security.WriteGateController
import `in`.enterweb.slinger.core.security.WriteGateResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.SSLSocketFactory

data class DatabaseQueryResult(
    val isSuccess: Boolean,
    val databaseType: String, // PostgreSQL, MySQL, Redis, MSSQL
    val columns: List<String> = emptyList(),
    val rows: List<List<String>> = emptyList(),
    val affectedRows: Long = 0L,
    val executionTimeMs: Long = 0L,
    val isReadOnlyBlocked: Boolean = false,
    val rawOutput: String = "",
    val errorMessage: String? = null
)

@Singleton
class DatabaseAdminEngine @Inject constructor(
    private val postgreSqlWireClient: PostgreSqlWireClient,
    private val mySqlWireClient: MySqlWireClient,
    private val writeGateController: WriteGateController,
    private val auditLogRepository: AuditLogRepository
) {

    private val mutatingKeywords = listOf(
        "INSERT", "UPDATE", "DELETE", "DROP", "ALTER", "TRUNCATE",
        "FLUSHDB", "FLUSHALL", "RENAME", "DEL", "SET", "MSET"
    )

    fun isMutatingQuery(query: String): Boolean {
        val upper = query.trim().uppercase()
        return mutatingKeywords.any { kw ->
            upper.startsWith(kw) || upper.contains(" $kw ") || upper.contains("\n$kw ")
        }
    }

    // =========================================================================
    // PostgreSQL v3 Wire Protocol Admin
    // =========================================================================

    suspend fun executePostgreSqlQuery(
        host: String,
        port: Int = 5432,
        user: String = "postgres",
        password: String = "",
        database: String = "postgres",
        sql: String,
        readOnlyMode: Boolean = true,
        useSsl: Boolean = false
    ): DatabaseQueryResult = withContext(Dispatchers.IO) {
        val isMutating = isMutatingQuery(sql)
        if (readOnlyMode && isMutating) {
            return@withContext DatabaseQueryResult(
                isSuccess = false,
                databaseType = "PostgreSQL",
                isReadOnlyBlocked = true,
                errorMessage = "Query blocked: Read-Only Query Mode is ACTIVE. Toggle off Read-Only Mode to execute mutating SQL statements."
            )
        }

        if (isMutating) {
            val gateResult = writeGateController.requestConfirmation(
                WriteGateAction(
                    actionId = "pg-sql-${System.currentTimeMillis()}",
                    title = "PostgreSQL Mutating Query Execution",
                    targetDescription = "$host:$port/$database",
                    proposedDiff = "+ SQL: $sql",
                    isHighRisk = true
                )
            )
            if (gateResult !is WriteGateResult.Approved) {
                return@withContext DatabaseQueryResult(
                    isSuccess = false,
                    databaseType = "PostgreSQL",
                    errorMessage = "Execution aborted: Biometric Write-Gate confirmation rejected."
                )
            }
        }

        val result = postgreSqlWireClient.executeQuery(
            host = host,
            port = port,
            user = user,
            password = password,
            database = database,
            sql = sql,
            useSsl = useSsl
        )

        auditLogRepository.recordEvent(
            category = "DATABASE_POSTGRES",
            target = "$host:$port/$database",
            actionSummary = "PostgreSQL Query: ${sql.take(60)}",
            diffOrPayload = sql,
            outcome = if (result.isSuccess) "SUCCESS" else "FAILED"
        )

        DatabaseQueryResult(
            isSuccess = result.isSuccess,
            databaseType = "PostgreSQL",
            columns = result.columns,
            rows = result.rows,
            affectedRows = result.rowCount.toLong(),
            executionTimeMs = result.executionTimeMs,
            rawOutput = if (result.rows.isNotEmpty()) "${result.rowCount} rows returned" else result.commandTag,
            errorMessage = result.errorMessage
        )
    }

    suspend fun queryPostgreSqlCatalog(
        host: String,
        port: Int = 5432,
        user: String = "postgres",
        password: String = "",
        database: String = "postgres",
        useSsl: Boolean = false
    ): DatabaseQueryResult {
        val sql = """
            SELECT table_schema, table_name, table_type 
            FROM information_schema.tables 
            WHERE table_schema NOT IN ('pg_catalog', 'information_schema') 
            ORDER BY table_schema, table_name;
        """.trimIndent()
        return executePostgreSqlQuery(host, port, user, password, database, sql, readOnlyMode = false, useSsl = useSsl)
    }

    suspend fun queryPostgreSqlActiveLocks(
        host: String,
        port: Int = 5432,
        user: String = "postgres",
        password: String = "",
        database: String = "postgres",
        useSsl: Boolean = false
    ): DatabaseQueryResult {
        val sql = """
            SELECT pid, usename, client_addr::text as client, state, 
                   age(clock_timestamp(), query_start)::text as duration, 
                   substr(query, 1, 80) as query
            FROM pg_stat_activity 
            WHERE state != 'idle' 
            ORDER BY query_start ASC LIMIT 50;
        """.trimIndent()
        return executePostgreSqlQuery(host, port, user, password, database, sql, readOnlyMode = false, useSsl = useSsl)
    }

    // =========================================================================
    // MySQL / MariaDB Wire Protocol Admin
    // =========================================================================

    suspend fun executeMySqlQuery(
        host: String,
        port: Int = 3306,
        user: String = "root",
        password: String = "",
        database: String = "",
        sql: String,
        readOnlyMode: Boolean = true
    ): DatabaseQueryResult = withContext(Dispatchers.IO) {
        val isMutating = isMutatingQuery(sql)
        if (readOnlyMode && isMutating) {
            return@withContext DatabaseQueryResult(
                isSuccess = false,
                databaseType = "MySQL",
                isReadOnlyBlocked = true,
                errorMessage = "Query blocked: Read-Only Query Mode is ACTIVE. Toggle off Read-Only Mode to execute mutating SQL statements."
            )
        }

        if (isMutating) {
            val gateResult = writeGateController.requestConfirmation(
                WriteGateAction(
                    actionId = "mysql-sql-${System.currentTimeMillis()}",
                    title = "MySQL Mutating Query Execution",
                    targetDescription = "$host:$port/${database.ifEmpty { "default" }}",
                    proposedDiff = "+ SQL: $sql",
                    isHighRisk = true
                )
            )
            if (gateResult !is WriteGateResult.Approved) {
                return@withContext DatabaseQueryResult(
                    isSuccess = false,
                    databaseType = "MySQL",
                    errorMessage = "Execution aborted: Biometric Write-Gate confirmation rejected."
                )
            }
        }

        val result = mySqlWireClient.executeQuery(
            host = host,
            port = port,
            user = user,
            password = password,
            database = database,
            sql = sql
        )

        auditLogRepository.recordEvent(
            category = "DATABASE_MYSQL",
            target = "$host:$port/${database.ifEmpty { "default" }}",
            actionSummary = "MySQL Query: ${sql.take(60)}",
            diffOrPayload = sql,
            outcome = if (result.isSuccess) "SUCCESS" else "FAILED"
        )

        DatabaseQueryResult(
            isSuccess = result.isSuccess,
            databaseType = "MySQL",
            columns = result.columns,
            rows = result.rows,
            affectedRows = result.affectedRows,
            executionTimeMs = result.executionTimeMs,
            rawOutput = if (result.rows.isNotEmpty()) "${result.rows.size} rows returned" else "Affected rows: ${result.affectedRows}",
            errorMessage = result.errorMessage
        )
    }

    // =========================================================================
    // Redis RESP2 / RESP3 TCP/TLS Admin
    // =========================================================================

    suspend fun executeRedisCommand(
        host: String,
        port: Int = 6379,
        password: String? = null,
        command: String,
        vararg args: String,
        useTls: Boolean = false,
        readOnlyMode: Boolean = true
    ): DatabaseQueryResult = withContext(Dispatchers.IO) {
        val startTime = System.currentTimeMillis()
        val fullCmd = (listOf(command) + args.toList()).joinToString(" ")
        val isMutating = isMutatingQuery(command)

        if (readOnlyMode && isMutating) {
            return@withContext DatabaseQueryResult(
                isSuccess = false,
                databaseType = "Redis",
                isReadOnlyBlocked = true,
                errorMessage = "Command blocked: Read-Only Query Mode is ACTIVE. Toggle off Read-Only Mode to execute mutating Redis commands."
            )
        }

        if (isMutating) {
            val gateResult = writeGateController.requestConfirmation(
                WriteGateAction(
                    actionId = "redis-cmd-${System.currentTimeMillis()}",
                    title = "Redis Mutating Command Execution",
                    targetDescription = "$host:$port",
                    proposedDiff = "+ CMD: $fullCmd",
                    isHighRisk = true
                )
            )
            if (gateResult !is WriteGateResult.Approved) {
                return@withContext DatabaseQueryResult(
                    isSuccess = false,
                    databaseType = "Redis",
                    errorMessage = "Execution aborted: Biometric Write-Gate confirmation rejected."
                )
            }
        }

        var socket: Socket? = null
        try {
            val rawSocket = Socket()
            socket = rawSocket
            rawSocket.connect(InetSocketAddress(host, port), 3000)
            rawSocket.soTimeout = 3000

            socket = if (useTls) {
                (SSLSocketFactory.getDefault() as SSLSocketFactory).createSocket(rawSocket, host, port, true)
            } else {
                rawSocket
            }

            val out = socket.getOutputStream()
            val input = socket.getInputStream()

            if (!password.isNullOrEmpty()) {
                sendRespArray(out, listOf("AUTH", password))
                readRespResponse(input)
            }

            val parts = listOf(command) + args.toList()
            sendRespArray(out, parts)
            val response = readRespResponse(input)
            val elapsed = System.currentTimeMillis() - startTime

            auditLogRepository.recordEvent(
                category = "DATABASE_REDIS",
                target = "$host:$port",
                actionSummary = "Redis Command: $command",
                diffOrPayload = fullCmd,
                outcome = "SUCCESS"
            )

            DatabaseQueryResult(
                isSuccess = true,
                databaseType = "Redis",
                rawOutput = response,
                executionTimeMs = elapsed
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            DatabaseQueryResult(
                isSuccess = false,
                databaseType = "Redis",
                errorMessage = "Redis error: ${e.message}",
                executionTimeMs = System.currentTimeMillis() - startTime
            )
        } finally {
            try { socket?.close() } catch (_: Exception) {}
        }
    }

    private fun sendRespArray(out: OutputStream, items: List<String>) {
        val sb = StringBuilder()
        sb.append("*${items.size}\r\n")
        for (item in items) {
            val bytes = item.toByteArray(Charsets.UTF_8)
            sb.append("\$${bytes.size}\r\n")
            sb.append(item)
            sb.append("\r\n")
        }
        out.write(sb.toString().toByteArray(Charsets.UTF_8))
        out.flush()
    }

    private fun readRespResponse(input: InputStream): String {
        val first = input.read()
        if (first == -1) return "Empty response"
        val line = readLineFromStream(input)
        return when (first.toChar()) {
            '+' -> line
            '-' -> "Error: $line"
            ':' -> line
            '$' -> {
                val len = line.toIntOrNull() ?: -1
                if (len == -1) "null"
                else {
                    val bytes = ByteArray(len)
                    var read = 0
                    while (read < len) {
                        val count = input.read(bytes, read, len - read)
                        if (count == -1) break
                        read += count
                    }
                    input.read() // \r
                    input.read() // \n
                    String(bytes, Charsets.UTF_8)
                }
            }
            '*' -> {
                val count = line.toIntOrNull() ?: 0
                if (count <= 0) return "Array(0)"
                val items = mutableListOf<String>()
                for (i in 0 until minOf(count, 50)) {
                    items.add(readRespResponse(input))
                }
                items.joinToString("\n")
            }
            else -> "$first$line"
        }
    }

    private fun readLineFromStream(input: InputStream): String {
        val sb = StringBuilder()
        while (true) {
            val b = input.read()
            if (b == -1 || b == '\n'.code) break
            if (b != '\r'.code) sb.append(b.toChar())
        }
        return sb.toString()
    }

    // =========================================================================
    // Tabular Export Helpers (CSV & JSON)
    // =========================================================================

    fun exportToCsv(columns: List<String>, rows: List<List<String>>): String {
        val sb = StringBuilder()
        sb.append(columns.joinToString(",") { escapeCsv(it) })
        sb.append("\n")
        for (row in rows) {
            sb.append(row.joinToString(",") { escapeCsv(it) })
            sb.append("\n")
        }
        return sb.toString()
    }

    fun exportToJson(columns: List<String>, rows: List<List<String>>): String {
        val sb = StringBuilder("[\n")
        rows.forEachIndexed { rowIndex, row ->
            sb.append("  {\n")
            columns.forEachIndexed { colIndex, col ->
                val value = if (colIndex < row.size) row[colIndex] else ""
                val escapedValue = value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")
                sb.append("    \"$col\": \"$escapedValue\"")
                if (colIndex < columns.size - 1) sb.append(",")
                sb.append("\n")
            }
            sb.append("  }")
            if (rowIndex < rows.size - 1) sb.append(",")
            sb.append("\n")
        }
        sb.append("]")
        return sb.toString()
    }

    private fun escapeCsv(value: String): String {
        return if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            "\"" + value.replace("\"", "\"\"") + "\""
        } else {
            value
        }
    }
}
