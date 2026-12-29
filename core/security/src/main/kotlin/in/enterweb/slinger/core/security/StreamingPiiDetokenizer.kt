package `in`.enterweb.slinger.core.security

/**
 * Handles streaming token restoration (detokenization) across SSE chunks.
 * Buffers partial bracketed tokens (e.g. `[LAN_` in chunk 1, `IP_1]` in chunk 2)
 * so that tokens never break or appear raw in the streaming UI.
 */
class StreamingPiiDetokenizer(
    private val replacementsMap: Map<String, String>
) {
    private val buffer = StringBuilder()
    private val maxTokenLen = 64

    /**
     * Ingests a raw text chunk from the streaming LLM and returns the detokenized text,
     * holding back any trailing incomplete token bracket in an internal buffer.
     */
    @Synchronized
    fun detokenizeChunk(chunk: String): String {
        buffer.append(chunk)
        val text = buffer.toString()
        buffer.setLength(0)

        val out = StringBuilder()
        var i = 0
        while (i < text.length) {
            val openBracket = text.indexOf('[', i)
            if (openBracket == -1) {
                out.append(text.substring(i))
                break
            }

            // Append text up to the open bracket
            out.append(text.substring(i, openBracket))

            val closeBracket = text.indexOf(']', openBracket)
            if (closeBracket != -1 && (closeBracket - openBracket) <= maxTokenLen) {
                val candidateToken = text.substring(openBracket, closeBracket + 1)
                val originalValue = replacementsMap[candidateToken]
                if (originalValue != null) {
                    out.append(originalValue)
                } else {
                    out.append(candidateToken)
                }
                i = closeBracket + 1
            } else {
                // No close bracket found or bracket distance exceeds max token length
                val remainingLen = text.length - openBracket
                if (remainingLen <= maxTokenLen && !text.substring(openBracket).contains('\n')) {
                    // Possible token split across chunk boundaries - retain in buffer
                    buffer.append(text.substring(openBracket))
                    break
                } else {
                    // Not a valid token bracket, output opening bracket and proceed
                    out.append('[')
                    i = openBracket + 1
                }
            }
        }

        return out.toString()
    }

    /**
     * Flushes any remaining bytes in the buffer when the stream completes.
     */
    @Synchronized
    fun flush(): String {
        if (buffer.isEmpty()) return ""
        val remaining = buffer.toString()
        buffer.setLength(0)

        var result = remaining
        for ((token, original) in replacementsMap) {
            result = result.replace(token, original)
        }
        return result
    }
}
