package `in`.enterweb.slinger.core.security

data class WriteGateAction(
    val actionId: String,
    val title: String,
    val targetDescription: String,
    val proposedDiff: String,
    val isHighRisk: Boolean = true
)

sealed interface WriteGateResult {
    data object Approved : WriteGateResult
    data class Rejected(val reason: String) : WriteGateResult
    data object Cancelled : WriteGateResult
}

interface WriteGateController {
    suspend fun requestConfirmation(action: WriteGateAction): WriteGateResult
}
