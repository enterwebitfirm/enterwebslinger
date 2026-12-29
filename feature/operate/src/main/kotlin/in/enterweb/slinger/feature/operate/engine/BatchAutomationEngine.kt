package `in`.enterweb.slinger.feature.operate.engine

import `in`.enterweb.slinger.core.security.WriteGateAction
import `in`.enterweb.slinger.core.security.WriteGateController
import `in`.enterweb.slinger.core.security.WriteGateResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

data class ConfigDiffLine(
    val type: DiffLineType,
    val text: String
)

enum class DiffLineType {
    ADDED,
    REMOVED,
    UNCHANGED
}

data class ConfigDiffResult(
    val hasChanges: Boolean,
    val addedCount: Int,
    val removedCount: Int,
    val lines: List<ConfigDiffLine>
)

data class BatchHostTarget(
    val host: String,
    val port: Int = 22,
    val username: String = "admin",
    val credentialId: String? = null,
    val hostVars: Map<String, String> = emptyMap()
)

data class BatchPushResult(
    val host: String,
    val isSuccess: Boolean,
    val diff: ConfigDiffResult,
    val output: String,
    val errorMessage: String? = null
)

@Singleton
class BatchAutomationEngine @Inject constructor(
    private val terminalEngine: TerminalEngine,
    private val writeGateController: WriteGateController,
    private val auditLogRepository: `in`.enterweb.slinger.core.data.repository.AuditLogRepository
) {

    /**
     * Renders a Jinja-style template with provided variable substitution and simple conditionals.
     */
    fun renderJinjaTemplate(template: String, variables: Map<String, String>): String {
        var rendered = template

        // Support simple if conditions: {% if var %}...{% endif %}
        val ifRegex = Regex("\\{%\\s*if\\s+([a-zA-Z0-9_]+)\\s*%\\}([\\s\\S]*?)\\{%\\s*endif\\s*%\\}")
        rendered = ifRegex.replace(rendered) { matchResult ->
            val varName = matchResult.groupValues[1]
            val content = matchResult.groupValues[2]
            val isTrue = variables[varName]?.let { it.isNotBlank() && it != "false" && it != "0" } ?: false
            if (isTrue) content else ""
        }

        // Variable interpolation: {{ var }} or {{var}} with default fallback: {{ var | default('val') }}
        val varRegex = Regex("\\{\\{\\s*([a-zA-Z0-9_]+)(\\s*\\|\\s*default\\(['\"](.*?)['\"]\\))?\\s*\\}\\}")
        rendered = varRegex.replace(rendered) { matchResult ->
            val key = matchResult.groupValues[1]
            val hasDefault = matchResult.groupValues[2].isNotEmpty()
            val defaultVal = matchResult.groupValues[3]
            variables[key] ?: (if (hasDefault) defaultVal else "")
        }

        return rendered
    }

    /**
     * Computes line-by-line Myers difference between original and new configuration text.
     */
    fun computeMyersDiff(originalText: String, newText: String): ConfigDiffResult {
        val origLines = originalText.lines()
        val newLines = newText.lines()

        val n = origLines.size
        val m = newLines.size
        val max = n + m

        // Fast path for identical texts
        if (originalText == newText) {
            return ConfigDiffResult(
                hasChanges = false,
                addedCount = 0,
                removedCount = 0,
                lines = origLines.map { ConfigDiffLine(DiffLineType.UNCHANGED, it) }
            )
        }

        val v = IntArray(2 * max + 1)
        val trace = mutableListOf<IntArray>()

        outer@ for (d in 0..max) {
            trace.add(v.clone())
            for (k in -d..d step 2) {
                var x = if (k == -d || (k != d && v[k - 1 + max] < v[k + 1 + max])) {
                    v[k + 1 + max]
                } else {
                    v[k - 1 + max] + 1
                }
                var y = x - k
                while (x < n && y < m && origLines[x] == newLines[y]) {
                    x++
                    y++
                }
                v[k + max] = x
                if (x >= n && y >= m) {
                    break@outer
                }
            }
        }

        // Backtrack to recover diff lines
        val diffLines = mutableListOf<ConfigDiffLine>()
        var currX = n
        var currY = m
        for (d in trace.size - 1 downTo 1) {
            val prevV = trace[d]
            val k = currX - currY
            val prevK = if (k == -d || (k != d && prevV[k - 1 + max] < prevV[k + 1 + max])) {
                k + 1
            } else {
                k - 1
            }
            val prevX = prevV[prevK + max]
            val prevY = prevX - prevK

            while (currX > prevX && currY > prevY) {
                diffLines.add(0, ConfigDiffLine(DiffLineType.UNCHANGED, origLines[currX - 1]))
                currX--
                currY--
            }
            if (currX > prevX) {
                diffLines.add(0, ConfigDiffLine(DiffLineType.REMOVED, origLines[currX - 1]))
                currX--
            } else if (currY > prevY) {
                diffLines.add(0, ConfigDiffLine(DiffLineType.ADDED, newLines[currY - 1]))
                currY--
            }
        }
        while (currX > 0 && currY > 0) {
            diffLines.add(0, ConfigDiffLine(DiffLineType.UNCHANGED, origLines[currX - 1]))
            currX--
            currY--
        }

        val added = diffLines.count { it.type == DiffLineType.ADDED }
        val removed = diffLines.count { it.type == DiffLineType.REMOVED }

        return ConfigDiffResult(
            hasChanges = added > 0 || removed > 0,
            addedCount = added,
            removedCount = removed,
            lines = diffLines
        )
    }

    /**
     * Executes concurrent SSH fan-out across host group with Jinja template rendering,
     * Myers diff computation, and mandatory Biometric Write-Gate confirmation.
     */
    suspend fun executeBatchPush(
        targets: List<BatchHostTarget>,
        commandTemplate: String,
        commonVars: Map<String, String> = emptyMap(),
        maxConcurrency: Int = 8,
        bypassWriteGateForDryRun: Boolean = false
    ): List<BatchPushResult> = withContext(Dispatchers.IO) {
        val semaphore = Semaphore(maxConcurrency)

        // Step 1: Pre-render and compute diffs for all hosts
        val preparedList = targets.map { target ->
            val hostVars = commonVars + target.hostVars + mapOf("host" to target.host)
            val renderedCommands = renderJinjaTemplate(commandTemplate, hostVars)
            val diff = computeMyersDiff(originalText = "", newText = renderedCommands)
            Triple(target, renderedCommands, diff)
        }

        // Step 2: Dry-run returns diffs immediately without executing SSH mutations!
        if (bypassWriteGateForDryRun) {
            return@withContext preparedList.map { (target, renderedCmd, diff) ->
                BatchPushResult(
                    host = target.host,
                    isSuccess = true,
                    diff = diff,
                    output = "[DRY-RUN] No commands executed on ${target.host}.\n$renderedCmd",
                    errorMessage = null
                )
            }
        }

        // Step 3: Enforce Biometric Write-Gate on state-mutating batch push
        run {
            val totalHosts = targets.size
            val summaryDiff = preparedList.joinToString("\n---\n") { (target, cmd, diff) ->
                "Host: ${target.host}\n+${diff.addedCount} lines:\n$cmd"
            }

            val gateResult = writeGateController.requestConfirmation(
                WriteGateAction(
                    actionId = "batch-push-${System.currentTimeMillis()}",
                    title = "Concurrent SSH Batch Push ($totalHosts hosts)",
                    targetDescription = targets.joinToString(", ") { it.host }.take(100),
                    proposedDiff = summaryDiff,
                    isHighRisk = true
                )
            )

            if (gateResult !is WriteGateResult.Approved) {
                return@withContext targets.map {
                    BatchPushResult(
                        host = it.host,
                        isSuccess = false,
                        diff = ConfigDiffResult(false, 0, 0, emptyList()),
                        output = "",
                        errorMessage = "Batch push cancelled or rejected by Biometric Write-Gate."
                    )
                }
            }
        }

        // Step 3: Concurrent fan-out push on Dispatchers.IO
        val results = coroutineScope {
            preparedList.map { (target, renderedCmd, diff) ->
                async {
                    semaphore.withPermit {
                        try {
                            val output = terminalEngine.executeSshCommand(
                                host = target.host,
                                port = target.port,
                                username = target.username,
                                command = renderedCmd
                            )
                            BatchPushResult(
                                host = target.host,
                                isSuccess = !output.startsWith("[!]"),
                                diff = diff,
                                output = output,
                                errorMessage = if (output.startsWith("[!]")) output else null
                            )
                        } catch (e: Exception) {
                            BatchPushResult(
                                host = target.host,
                                isSuccess = false,
                                diff = diff,
                                output = "",
                                errorMessage = e.message ?: "SSH execution failed"
                            )
                        }
                    }
                }
            }.awaitAll()
        }

        val successCount = results.count { it.isSuccess }
        auditLogRepository.recordEvent(
            workspaceId = "default",
            category = "SSH_BATCH_PUSH",
            target = "${targets.size} hosts (${targets.take(3).joinToString { it.host }}${if (targets.size > 3) "..." else ""})",
            actionSummary = "Batch push executed: $successCount/${targets.size} hosts successful",
            diffOrPayload = results.joinToString("\n---\n") { "${it.host}: ${if (it.isSuccess) "SUCCESS" else "FAILED"} - ${it.output.take(200)}" },
            outcome = if (successCount == targets.size) "SUCCESS" else if (successCount > 0) "PARTIAL" else "FAILED"
        )

        results
    }
}
