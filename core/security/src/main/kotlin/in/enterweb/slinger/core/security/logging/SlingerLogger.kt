package `in`.enterweb.slinger.core.security.logging

import `in`.enterweb.slinger.core.security.PiiRedactor
import `in`.enterweb.slinger.core.security.errors.SlingerError
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

enum class LogSeverity(val level: Int, val tag: String) {
    DEBUG(1, "DEBUG"),
    INFO(2, "INFO"),
    WARN(3, "WARN"),
    ERROR(4, "ERROR")
}

enum class SlingerHubTag(val label: String) {
    PULSE("PULSE"),
    PROBE("PROBE"),
    OPERATE("OPERATE"),
    DEFEND("DEFEND"),
    AIOPS("AIOPS"),
    SYSTEM("SYSTEM")
}

data class SlingerLogEntry(
    val timestampEpochMs: Long,
    val timestampIso: String,
    val severity: LogSeverity,
    val hub: String,
    val module: String,
    val protocol: String? = null,
    val latencyMs: Long? = null,
    val errorCode: String? = null,
    val message: String
) {
    fun formatLine(): String = buildString {
        append(timestampIso)
        append(" [").append(severity.tag).append("]")
        append(" [").append(hub).append("/").append(module).append("]")
        if (!protocol.isNullOrBlank()) append(" proto=").append(protocol)
        if (latencyMs != null) append(" latency=").append(latencyMs).append("ms")
        if (!errorCode.isNullOrBlank()) append(" code=").append(errorCode)
        append(" | ").append(message)
    }
}

/**
 * Lightweight, zero-dependency local ring-buffer logger with automatic [PiiRedactor] sanitization
 * and rotating disk persistence (capped at 5 MB total: 2.5 MB active + 2.5 MB rotated archive).
 */
object SlingerLogger {

    const val MAX_RING_ENTRIES = 2_000
    const val MAX_SINGLE_FILE_BYTES = 2_500_000L // 2.5 MB active + 2.5 MB .1 = 5.0 MB cap
    private const val ACTIVE_LOG_FILENAME = "slinger_diag.log"
    private const val ROTATED_LOG_FILENAME = "slinger_diag.log.1"

    private val lock = Any()
    private val ringBuffer = ArrayDeque<SlingerLogEntry>(MAX_RING_ENTRIES)
    private val pendingDiskLines = ArrayDeque<String>(256)
    private val flushScheduled = AtomicBoolean(false)

    private val _entriesFlow = MutableStateFlow<List<SlingerLogEntry>>(emptyList())
    val entriesFlow: StateFlow<List<SlingerLogEntry>> = _entriesFlow.asStateFlow()

    @Volatile
    private var logDir: File? = null

    private val diskExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "slinger-diag-logger").apply { isDaemon = true }
    }

    private val isoFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat {
            return SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
        }
    }

    /**
     * Configures persistent rotating log storage. Safe to call multiple times or skip in JVM unit tests.
     */
    fun init(directory: File) {
        try {
            if (!directory.exists()) {
                directory.mkdirs()
            }
            logDir = directory
            diskExecutor.execute {
                loadTailFromDisk(directory)
            }
        } catch (_: Throwable) {
            // Keep operating purely in-memory if filesystem storage is unavailable
        }
    }

    fun d(
        hub: String,
        module: String,
        message: String,
        protocol: String? = null,
        latencyMs: Long? = null,
        errorCode: String? = null
    ) = log(LogSeverity.DEBUG, hub, module, message, protocol, latencyMs, errorCode)

    fun i(
        hub: String,
        module: String,
        message: String,
        protocol: String? = null,
        latencyMs: Long? = null,
        errorCode: String? = null
    ) = log(LogSeverity.INFO, hub, module, message, protocol, latencyMs, errorCode)

    fun w(
        hub: String,
        module: String,
        message: String,
        protocol: String? = null,
        latencyMs: Long? = null,
        errorCode: String? = null
    ) = log(LogSeverity.WARN, hub, module, message, protocol, latencyMs, errorCode)

    fun e(
        hub: String,
        module: String,
        message: String,
        protocol: String? = null,
        latencyMs: Long? = null,
        errorCode: String? = null
    ) = log(LogSeverity.ERROR, hub, module, message, protocol, latencyMs, errorCode)

    fun recordError(
        hub: String,
        module: String,
        error: SlingerError,
        latencyMs: Long? = null
    ) {
        val severity = when (error) {
            is SlingerError.NetworkTimeout -> LogSeverity.WARN
            is SlingerError.PermissionDenied -> LogSeverity.WARN
            else -> LogSeverity.ERROR
        }
        log(
            severity = severity,
            hub = hub,
            module = module,
            message = "${error.userMessage} | cause=${error.technicalCause}",
            protocol = error.protocol,
            latencyMs = latencyMs,
            errorCode = error.code
        )
    }

    fun log(
        severity: LogSeverity,
        hub: String,
        module: String,
        message: String,
        protocol: String? = null,
        latencyMs: Long? = null,
        errorCode: String? = null
    ) {
        val now = System.currentTimeMillis()
        val iso = isoFormat.get()?.format(Date(now)) ?: now.toString()
        val redactedMsg = PiiRedactor.redact(message).take(1_500)
        val redactedProtocol = protocol?.let { PiiRedactor.redact(it).take(48) }
        val safeHub = hub.uppercase(Locale.US).take(16)
        val safeModule = module.take(40)

        val entry = SlingerLogEntry(
            timestampEpochMs = now,
            timestampIso = iso,
            severity = severity,
            hub = safeHub,
            module = safeModule,
            protocol = redactedProtocol,
            latencyMs = latencyMs,
            errorCode = errorCode?.take(40),
            message = redactedMsg
        )

        val snapshot: List<SlingerLogEntry>
        synchronized(lock) {
            if (ringBuffer.size >= MAX_RING_ENTRIES) {
                ringBuffer.removeFirst()
            }
            ringBuffer.addLast(entry)
            if (logDir != null) {
                if (pendingDiskLines.size >= MAX_RING_ENTRIES) {
                    pendingDiskLines.removeFirst()
                }
                pendingDiskLines.addLast(entry.formatLine())
            }
            snapshot = ringBuffer.toList()
        }

        _entriesFlow.value = snapshot
        scheduleDiskFlush()
    }

    fun getEntries(
        hubFilter: String? = null,
        minSeverity: LogSeverity = LogSeverity.DEBUG,
        query: String? = null,
        limit: Int = MAX_RING_ENTRIES
    ): List<SlingerLogEntry> {
        val safeHub = hubFilter?.takeIf { it.isNotBlank() && !it.equals("ALL", ignoreCase = true) }
        val q = query?.trim()?.lowercase(Locale.US).orEmpty()
        val filtered = synchronized(lock) {
            ringBuffer.asSequence()
                .filter { it.severity.level >= minSeverity.level }
                .filter { safeHub == null || it.hub.equals(safeHub, ignoreCase = true) }
                .filter {
                    q.isEmpty() ||
                        it.message.lowercase(Locale.US).contains(q) ||
                        it.module.lowercase(Locale.US).contains(q) ||
                        (it.protocol?.lowercase(Locale.US)?.contains(q) == true) ||
                        (it.errorCode?.lowercase(Locale.US)?.contains(q) == true)
                }
                .toList()
        }
        return if (filtered.size > limit) filtered.takeLast(limit) else filtered
    }

    fun exportFormattedText(
        hubFilter: String? = null,
        minSeverity: LogSeverity = LogSeverity.DEBUG,
        query: String? = null,
        limit: Int = MAX_RING_ENTRIES
    ): String {
        val lines = getEntries(hubFilter, minSeverity, query, limit)
        if (lines.isEmpty()) return "No diagnostic log entries recorded."
        return buildString {
            appendLine("=== ENTERWEB SLINGER DIAGNOSTIC LOG EXPORT ===")
            appendLine("Entries: ${lines.size} | Filter Hub: ${hubFilter ?: "ALL"} | Min Severity: ${minSeverity.tag}")
            appendLine()
            lines.forEach { appendLine(PiiRedactor.redact(it.formatLine())) }
        }
    }

    /**
     * Produces a compact, already-redacted snapshot of the most recent diagnostic events
     * suitable for injection into AIOps troubleshooting RAG context.
     */
    fun getRecentForAiOps(
        limit: Int = 40,
        hubFilter: String? = null,
        minSeverity: LogSeverity = LogSeverity.INFO
    ): String {
        val entries = getEntries(hubFilter = hubFilter, minSeverity = minSeverity, limit = limit)
        if (entries.isEmpty()) {
            // Fall back to including DEBUG lines if only DEBUG entries exist
            val debugEntries = getEntries(hubFilter = hubFilter, minSeverity = LogSeverity.DEBUG, limit = limit)
            if (debugEntries.isEmpty()) return ""
            return debugEntries.joinToString("\n") { PiiRedactor.redact(it.formatLine()) }
        }
        return entries.joinToString("\n") { PiiRedactor.redact(it.formatLine()) }
    }

    fun getDiskUsageBytes(): Long {
        val dir = logDir ?: return 0L
        var total = 0L
        val active = File(dir, ACTIVE_LOG_FILENAME)
        val rotated = File(dir, ROTATED_LOG_FILENAME)
        if (active.exists()) total += active.length()
        if (rotated.exists()) total += rotated.length()
        return total
    }

    fun clear() {
        synchronized(lock) {
            ringBuffer.clear()
            pendingDiskLines.clear()
        }
        _entriesFlow.value = emptyList()
        val dir = logDir ?: return
        diskExecutor.execute {
            runCatching {
                File(dir, ACTIVE_LOG_FILENAME).delete()
                File(dir, ROTATED_LOG_FILENAME).delete()
            }
        }
    }

    /**
     * Flushes all queued diagnostic lines synchronously. Used by the global crash handler
     * right before process termination so the latest telemetry is preserved on disk.
     */
    fun flushSync() {
        val dir = logDir ?: return
        val batch = drainPendingLines()
        if (batch.isEmpty()) return
        writeLinesToDisk(dir, batch)
    }

    internal fun resetForTesting(newLogDir: File? = null) {
        synchronized(lock) {
            ringBuffer.clear()
            pendingDiskLines.clear()
            flushScheduled.set(false)
        }
        logDir = newLogDir
        _entriesFlow.value = emptyList()
    }

    private fun scheduleDiskFlush() {
        if (logDir == null) return
        if (flushScheduled.compareAndSet(false, true)) {
            diskExecutor.execute {
                try {
                    val dir = logDir ?: return@execute
                    while (true) {
                        val batch = drainPendingLines()
                        if (batch.isEmpty()) break
                        writeLinesToDisk(dir, batch)
                    }
                } finally {
                    flushScheduled.set(false)
                    // Re-check in case new entries arrived just before clearing the flag
                    val hasMore = synchronized(lock) { pendingDiskLines.isNotEmpty() }
                    if (hasMore && logDir != null) {
                        scheduleDiskFlush()
                    }
                }
            }
        }
    }

    private fun drainPendingLines(): List<String> {
        synchronized(lock) {
            if (pendingDiskLines.isEmpty()) return emptyList()
            val out = ArrayList<String>(pendingDiskLines.size)
            while (pendingDiskLines.isNotEmpty()) {
                out.add(pendingDiskLines.removeFirst())
            }
            return out
        }
    }

    private fun writeLinesToDisk(dir: File, lines: List<String>) {
        try {
            if (!dir.exists()) dir.mkdirs()
            val activeFile = File(dir, ACTIVE_LOG_FILENAME)
            val rotatedFile = File(dir, ROTATED_LOG_FILENAME)

            val payload = lines.joinToString("\n", postfix = "\n").toByteArray(Charsets.UTF_8)
            if (activeFile.exists() && activeFile.length() + payload.size > MAX_SINGLE_FILE_BYTES) {
                if (rotatedFile.exists()) {
                    rotatedFile.delete()
                }
                activeFile.renameTo(rotatedFile)
            }

            FileOutputStream(activeFile, true).use { fos ->
                fos.write(payload)
                fos.flush()
            }
        } catch (_: Throwable) {
            // Avoid infinite recursion if disk write fails
        }
    }

    private fun loadTailFromDisk(dir: File) {
        try {
            val activeFile = File(dir, ACTIVE_LOG_FILENAME)
            if (!activeFile.exists()) return
            val lines = activeFile.useLines(Charsets.UTF_8) { seq ->
                seq.toList().takeLast(200)
            }
            val parsed = lines.mapNotNull { parseLine(it) }
            if (parsed.isEmpty()) return
            val snapshot: List<SlingerLogEntry>
            synchronized(lock) {
                val existing = ringBuffer.toList()
                ringBuffer.clear()
                (parsed + existing).takeLast(MAX_RING_ENTRIES).forEach { ringBuffer.addLast(it) }
                snapshot = ringBuffer.toList()
            }
            _entriesFlow.value = snapshot
        } catch (_: Throwable) {
            // Ignore corrupt persisted lines gracefully
        }
    }

    private fun parseLine(line: String): SlingerLogEntry? {
        if (!line.contains(" | ")) return null
        return try {
            val header = line.substringBefore(" | ")
            val message = line.substringAfter(" | ")
            val parts = header.split(" ")
            val iso = parts.getOrNull(0) ?: return null
            val sevToken = parts.getOrNull(1)?.removePrefix("[")?.removeSuffix("]") ?: "INFO"
            val sev = LogSeverity.entries.firstOrNull { it.tag == sevToken } ?: LogSeverity.INFO
            val hubMod = parts.getOrNull(2)?.removePrefix("[")?.removeSuffix("]") ?: "SYSTEM/Log"
            val hub = hubMod.substringBefore("/")
            val module = hubMod.substringAfter("/", "Log")
            val proto = parts.firstOrNull { it.startsWith("proto=") }?.removePrefix("proto=")
            val latency = parts.firstOrNull { it.startsWith("latency=") }?.removePrefix("latency=")?.removeSuffix("ms")?.toLongOrNull()
            val errCode = parts.firstOrNull { it.startsWith("code=") }?.removePrefix("code=")
            SlingerLogEntry(
                timestampEpochMs = System.currentTimeMillis(),
                timestampIso = iso,
                severity = sev,
                hub = hub,
                module = module,
                protocol = proto,
                latencyMs = latency,
                errorCode = errCode,
                message = PiiRedactor.redact(message)
            )
        } catch (_: Exception) {
            null
        }
    }
}
