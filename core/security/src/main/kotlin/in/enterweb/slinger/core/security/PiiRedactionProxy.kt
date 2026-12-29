package `in`.enterweb.slinger.core.security

data class RedactionResult(
    val redactedPrompt: String,
    val replacementsMap: Map<String, String>
)

data class OutboundRedactedPayload(
    val redactedPrompt: String,
    val redactedRagContext: String?,
    val combinedReplacementsMap: Map<String, String>
)

interface PiiRedactionProxy {
    fun redactPii(rawPrompt: String, existingMap: Map<String, String>? = null): RedactionResult
    fun redactOutbound(prompt: String, ragContext: String?, existingMap: Map<String, String>? = null): OutboundRedactedPayload
    fun restorePii(redactedText: String, replacementsMap: Map<String, String>): String
    fun createStreamingDetokenizer(replacementsMap: Map<String, String>): StreamingPiiDetokenizer
}
