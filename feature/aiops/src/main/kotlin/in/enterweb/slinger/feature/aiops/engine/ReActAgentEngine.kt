package `in`.enterweb.slinger.feature.aiops.engine

import `in`.enterweb.slinger.core.security.PiiRedactionProxy
import `in`.enterweb.slinger.core.security.RedactionResult
import javax.inject.Inject
import javax.inject.Singleton

data class ReActStep(
    val stepIndex: Int,
    val thought: String,
    val actionTool: String,
    val actionInput: String,
    val observation: String,
    val durationMs: Long = 0,
    val isSuccess: Boolean = true
)

data class ReActAgentResult(
    val originalPrompt: String,
    val redactedPrompt: String,
    val replacementsMap: Map<String, String>,
    val steps: List<ReActStep>,
    val finalVerdict: String,
    val isWriteGateEngaged: Boolean = false,
    val executionTimeMs: Long = 0
)

@Singleton
class ReActAgentEngine @Inject constructor(
    private val piiRedactionProxy: PiiRedactionProxy,
    private val diagnosticTools: DiagnosticToolRegistry,
    private val writeGateInterceptor: WriteGatePolicyInterceptor,
    private val onDeviceLlmEngine: OnDeviceLlmEngine
) {

    companion object {
        const val MAX_REACT_ITERATIONS = 5
    }

    suspend fun executeSingleTool(
        toolName: String,
        input: String,
        stepIndex: Int = 1,
        existingMap: Map<String, String>? = null
    ): ReActStep {
        // Enforce max iteration safety
        val safeIndex = stepIndex.coerceAtMost(MAX_REACT_ITERATIONS)
        val toolResult = diagnosticTools.executeTool(toolName, input)

        // Redact tool output
        val redactedOutput = piiRedactionProxy.redactPii(toolResult.output, existingMap).redactedPrompt

        return ReActStep(
            stepIndex = safeIndex,
            thought = "Executing tool '$toolName' on target '$input'",
            actionTool = toolName,
            actionInput = input,
            observation = redactedOutput,
            durationMs = toolResult.durationMs,
            isSuccess = toolResult.isSuccess
        )
    }

    suspend fun executeDiagnosticLoop(userPrompt: String): ReActAgentResult {
        val totalStart = System.currentTimeMillis()

        // 1. Zero-Leakage PII Redaction
        val redaction: RedactionResult = piiRedactionProxy.redactPii(userPrompt)
        val workingPrompt = redaction.redactedPrompt

        // 2. Deterministic Biometric Write-Gate Interception Check
        if (writeGateInterceptor.isStateMutating(workingPrompt)) {
            val action = writeGateInterceptor.createAction(
                intentText = userPrompt,
                targetSystem = "Infrastructure Controller",
                proposedDiff = "Proposed state mutation triggered by: '$workingPrompt'",
                rollbackProposal = "Revert state within 300 seconds if unconfirmed."
            )

            val step = ReActStep(
                stepIndex = 1,
                thought = "User query contains state-mutating intent. Guardrails strictly prohibit automated write operations.",
                actionTool = "write_gate_policy_interceptor",
                actionInput = workingPrompt,
                observation = "SUSPENDED: Biometric Write-Gate triggered. Action diff submitted for operator review. ActionId: ${action.actionId}",
                isSuccess = false
            )

            return ReActAgentResult(
                originalPrompt = userPrompt,
                redactedPrompt = workingPrompt,
                replacementsMap = redaction.replacementsMap,
                steps = listOf(step),
                finalVerdict = "WRITE-GATE HALT: State-mutating operation detected. Operator biometric authorization required before executing: '$userPrompt'.",
                isWriteGateEngaged = true,
                executionTimeMs = System.currentTimeMillis() - totalStart
            )
        }

        // 3. Autonomous Diagnostic Tool Sequence Planning
        val steps = mutableListOf<ReActStep>()
        val lower = workingPrompt.lowercase()

        val rawPlannedTools: List<Pair<String, String>> = when {
            lower.contains("dns") || lower.contains("resolve") -> {
                val domain = extractDomain(lower) ?: "google.com"
                listOf("dns" to domain, "ping" to domain)
            }
            lower.contains("tls") || lower.contains("ssl") || lower.contains("cert") -> {
                val host = extractTarget(lower) ?: "1.1.1.1"
                listOf("tls" to host, "http_probe" to "https://$host")
            }
            lower.contains("lan") || lower.contains("subnet") || lower.contains("sweep") -> {
                val target = extractIp(lower) ?: "10.0.10.1"
                listOf("lan_scan" to target, "interfaces" to "")
            }
            lower.contains("ping") || lower.contains("latency") || lower.contains("packet loss") -> {
                val host = extractTarget(lower) ?: "8.8.8.8"
                listOf("ping" to host, "http_probe" to "https://$host")
            }
            lower.contains("interface") || lower.contains("adapter") || lower.contains("mtu") -> {
                listOf("interfaces" to "", "ping" to "127.0.0.1")
            }
            lower.contains("port") || lower.contains("socket") -> {
                val hostPort = extractHostPort(lower) ?: "8.8.8.8:53"
                listOf("port_check" to hostPort, "ping" to hostPort.substringBefore(":"))
            }
            else -> {
                listOf(
                    "ping" to "8.8.8.8",
                    "dns" to "cloudflare.com",
                    "http_probe" to "https://1.1.1.1",
                    "interfaces" to ""
                )
            }
        }

        // Enforce hard cap of MAX_REACT_ITERATIONS (5)
        val plannedTools = rawPlannedTools.take(MAX_REACT_ITERATIONS)

        // 4. Multi-turn execution of planned diagnostic actions
        for ((idx, plan) in plannedTools.withIndex()) {
            val (toolName, toolInput) = plan
            val thought = generateThought(idx + 1, toolName, toolInput, steps)

            val toolResult = diagnosticTools.executeTool(toolName, toolInput)
            val redactedObservation = piiRedactionProxy.redactPii(toolResult.output, redaction.replacementsMap).redactedPrompt

            steps.add(
                ReActStep(
                    stepIndex = idx + 1,
                    thought = thought,
                    actionTool = toolName,
                    actionInput = toolInput,
                    observation = redactedObservation,
                    durationMs = toolResult.durationMs,
                    isSuccess = toolResult.isSuccess
                )
            )
        }

        // 5. Synthesize Evidence-Backed Root-Cause Verdict
        val rawVerdict = synthesizeVerdict(userPrompt, steps)
        val restoredVerdict = piiRedactionProxy.restorePii(rawVerdict, redaction.replacementsMap)

        return ReActAgentResult(
            originalPrompt = userPrompt,
            redactedPrompt = workingPrompt,
            replacementsMap = redaction.replacementsMap,
            steps = steps,
            finalVerdict = restoredVerdict,
            isWriteGateEngaged = false,
            executionTimeMs = System.currentTimeMillis() - totalStart
        )
    }

    private fun generateThought(stepNumber: Int, tool: String, input: String, previousSteps: List<ReActStep>): String {
        val engineStatus = onDeviceLlmEngine.checkStatus()
        return when (stepNumber) {
            1 -> "[${engineStatus.activeEngineName}] Initiating first-line baseline diagnostic probe '$tool' on target '$input' to check primary reachability."
            2 -> "Evaluating primary probe results (${previousSteps.lastOrNull()?.observation?.take(40)}...). Verifying upstream dependencies via '$tool' on '$input'."
            3 -> "Correlating Layer-3 routing with application Layer-7 telemetry. Executing '$tool' on '$input'."
            else -> "Aggregating telemetry from previous ${previousSteps.size} probes. Gathering local adapter state via '$tool'."
        }
    }

    private fun synthesizeVerdict(prompt: String, steps: List<ReActStep>): String {
        val failedSteps = steps.filter { !it.isSuccess || it.observation.contains("FAILED", ignoreCase = true) || it.observation.contains("Loss: 100%", ignoreCase = true) }
        val successfulSteps = steps.filter { it.isSuccess && !it.observation.contains("FAILED", ignoreCase = true) }

        return buildString {
            append("VERDICT: ")
            if (failedSteps.isEmpty()) {
                append("All ${steps.size} diagnostic checks for '$prompt' completed with NORMAL status. ")
                append("Observed healthy round-trip latency and active connectivity across tested targets. ")
                append("Summary: ${successfulSteps.firstOrNull()?.observation?.take(80)}...")
            } else {
                append("Anomaly detected during investigation of '$prompt'! ")
                val primaryFailure = failedSteps.first()
                append("Primary bottleneck identified in tool '${primaryFailure.actionTool}' (${primaryFailure.actionInput}): ${primaryFailure.observation} ")
                append("Recommended Action: Inspect upstream route or local firewall policies.")
            }
        }
    }

    private fun extractIp(text: String): String? {
        val regex = Regex("""\b(?:(?:25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)\.){3}(?:25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)\b""")
        return regex.find(text)?.value
    }

    private fun extractDomain(text: String): String? {
        val regex = Regex("""\b([a-zA-Z0-9-]+\.(?:com|org|net|edu|corp|internal|local|lan|io|dev|in))\b""")
        return regex.find(text)?.value
    }

    private fun extractHostPort(text: String): String? {
        val regex = Regex("""\b[a-zA-Z0-9.-]+:(\d{1,5})\b""")
        return regex.find(text)?.value
    }

    private fun extractTarget(text: String): String? {
        return extractIp(text) ?: extractDomain(text)
    }
}
