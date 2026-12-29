package `in`.enterweb.slinger.feature.aiops.engine

import `in`.enterweb.slinger.core.security.WriteGateAction
import `in`.enterweb.slinger.core.security.WriteGateController
import `in`.enterweb.slinger.core.security.WriteGateResult
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

sealed interface WriteGateEvaluation {
    data object AllowedReadOnly : WriteGateEvaluation
    data class GateSuspended(val action: WriteGateAction, val result: WriteGateResult) : WriteGateEvaluation
    data class InterceptionRejected(val reason: String) : WriteGateEvaluation
}

@Singleton
class WriteGatePolicyInterceptor @Inject constructor(
    private val writeGateController: WriteGateController
) {

    private val writeKeywords = listOf(
        "reboot", "reload", "shutdown", "power off", "powercycle",
        "password", "reset password", "set-aduser", "dsmod",
        "access-list", "iptables", "nftables", "firewall-cmd", "set firewall",
        "delete interface", "disable interface", "shutdown interface",
        "radius coa", "disconnect-message", "radclient",
        "ansible-playbook", "commit", "wr mem", "copy run start"
    )

    fun isStateMutating(intentText: String): Boolean {
        val lower = intentText.lowercase()
        return writeKeywords.any { lower.contains(it) }
    }

    fun createAction(
        intentText: String,
        targetSystem: String,
        proposedDiff: String,
        rollbackProposal: String = "Automated rollback timer armed (reverts in 300s if unconfirmed)."
    ): WriteGateAction {
        val fullDiff = buildString {
            appendLine("--- TARGET: $targetSystem")
            appendLine("+++ PROPOSED STATE MUTATION:")
            appendLine(proposedDiff.trim())
            appendLine("=== ROLLBACK SAFETY NET:")
            appendLine(rollbackProposal.trim())
        }

        val actionId = "wg_${System.currentTimeMillis()}"
        return WriteGateAction(
            actionId = actionId,
            title = "Biometric Write-Gate: $intentText",
            targetDescription = targetSystem,
            proposedDiff = fullDiff,
            isHighRisk = true
        )
    }

    suspend fun evaluateAndEnforce(
        intentText: String,
        targetSystem: String,
        proposedDiff: String,
        rollbackProposal: String = "Automated rollback timer armed (reverts in 300s if unconfirmed)."
    ): WriteGateEvaluation {
        if (!isStateMutating(intentText) && !isStateMutating(proposedDiff)) {
            return WriteGateEvaluation.AllowedReadOnly
        }

        val action = createAction(intentText, targetSystem, proposedDiff, rollbackProposal)
        val result = writeGateController.requestConfirmation(action)
        return WriteGateEvaluation.GateSuspended(action, result)
    }

    fun computeDiffSha256(diff: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        return digest.digest(diff.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
