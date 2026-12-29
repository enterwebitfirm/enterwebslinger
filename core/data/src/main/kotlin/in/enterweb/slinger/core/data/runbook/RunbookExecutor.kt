package `in`.enterweb.slinger.core.data.runbook

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import javax.inject.Inject
import javax.inject.Singleton

data class RunbookStepResult(
    val stepIndex: Int,
    val toolName: String,
    val status: String,
    val outputSummary: String,
    val latencyMs: Long? = null
)

data class RunbookReport(
    val runbookTitle: String,
    val durationMs: Long,
    val stepResults: List<RunbookStepResult>,
    val overallStatus: String
)

@Singleton
class RunbookExecutor @Inject constructor() {

    suspend fun executeRunbook(
        title: String,
        steps: List<Pair<String, String>>,
        targetHost: String = "",
        onStepUpdate: ((stepIndex: Int, isRunning: Boolean, result: RunbookStepResult?) -> Unit)? = null
    ): RunbookReport = withContext(Dispatchers.IO) {
        val startTime = System.currentTimeMillis()
        val results = mutableListOf<RunbookStepResult>()

        steps.forEachIndexed { index, (toolName, description) ->
            onStepUpdate?.invoke(index, true, null)
            val stepStart = System.currentTimeMillis()
            var stepStatus = "UNSUPPORTED"
            var output: String
            var latency: Long? = null

            try {
                when {
                    toolName.contains("LAN", ignoreCase = true) || description.contains("subnet", ignoreCase = true) -> {
                        if (targetHost.isBlank()) {
                            stepStatus = "FAILED"
                            output = "No target host configured for reachability check."
                        } else {
                            val reachable = try {
                                InetAddress.getByName(targetHost).isReachable(1200)
                            } catch (_: Exception) {
                                false
                            }
                            latency = System.currentTimeMillis() - stepStart
                            if (reachable) {
                                stepStatus = "SUCCESS"
                                output = "Target $targetHost responded to reachability probe (${latency}ms)."
                            } else {
                                stepStatus = "FAILED"
                                output = "Target $targetHost did not respond within 1200ms."
                            }
                        }
                    }
                    toolName.contains("Gateway", ignoreCase = true) || description.contains("gateway", ignoreCase = true) -> {
                        if (targetHost.isBlank()) {
                            stepStatus = "FAILED"
                            output = "No gateway host configured."
                        } else {
                            var matchedPort: Int? = null
                            for (port in listOf(443, 80, 53)) {
                                val open = try {
                                    Socket().use { s ->
                                        s.connect(InetSocketAddress(targetHost, port), 800)
                                        true
                                    }
                                } catch (_: Exception) {
                                    false
                                }
                                if (open) {
                                    matchedPort = port
                                    break
                                }
                            }
                            latency = System.currentTimeMillis() - stepStart
                            if (matchedPort != null) {
                                stepStatus = "SUCCESS"
                                output = "Gateway $targetHost accepted TCP connection on port $matchedPort (${latency}ms)."
                            } else {
                                stepStatus = "FAILED"
                                output = "Gateway $targetHost did not accept TCP on ports 443/80/53."
                            }
                        }
                    }
                    toolName.contains("MTR", ignoreCase = true) || toolName.contains("Ping", ignoreCase = true) -> {
                        val host = targetHost.ifBlank { "1.1.1.1" }
                        val tcpOk = try {
                            Socket().use { s ->
                                s.connect(InetSocketAddress(host, 443), 1200)
                                true
                            }
                        } catch (_: Exception) {
                            false
                        }
                        latency = System.currentTimeMillis() - stepStart
                        if (tcpOk) {
                            stepStatus = "SUCCESS"
                            output = "TCP/443 reachability check to $host succeeded (${latency}ms). Run Multi-Protocol Ping/MTR for hop loss metrics."
                        } else {
                            stepStatus = "FAILED"
                            output = "TCP/443 reachability check to $host failed within 1200ms."
                        }
                    }
                    else -> {
                        latency = System.currentTimeMillis() - stepStart
                        stepStatus = "UNSUPPORTED"
                        output = "Automated runner not yet wired for '$toolName'. Launch the tool directly for live output."
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                stepStatus = "FAILED"
                output = "Error during $toolName: ${e.message ?: e.javaClass.simpleName}"
            }

            val stepResult = RunbookStepResult(
                stepIndex = index + 1,
                toolName = toolName,
                status = stepStatus,
                outputSummary = output,
                latencyMs = latency
            )
            results.add(stepResult)
            onStepUpdate?.invoke(index, false, stepResult)
        }

        val overall = when {
            results.any { it.status == "FAILED" } -> "FAILED"
            results.any { it.status == "UNSUPPORTED" } -> "PARTIAL"
            else -> "HEALTHY"
        }
        RunbookReport(
            runbookTitle = title,
            durationMs = System.currentTimeMillis() - startTime,
            stepResults = results,
            overallStatus = overall
        )
    }
}
