package `in`.enterweb.slinger.core.network

import android.app.PendingIntent
import android.content.Intent

data class TermuxCommandRequest(
    val executablePath: String,
    val arguments: Array<String> = emptyArray(),
    val workDir: String? = null,
    val inBackground: Boolean = false,
    val sessionAction: String = "0"
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as TermuxCommandRequest

        if (executablePath != other.executablePath) return false
        if (!arguments.contentEquals(other.arguments)) return false
        if (workDir != other.workDir) return false
        if (inBackground != other.inBackground) return false
        if (sessionAction != other.sessionAction) return false

        return true
    }

    override fun hashCode(): Int {
        var result = executablePath.hashCode()
        result = 31 * result + arguments.contentHashCode()
        result = 31 * result + (workDir?.hashCode() ?: 0)
        result = 31 * result + inBackground.hashCode()
        result = 31 * result + sessionAction.hashCode()
        return result
    }
}

data class TermuxCommandResult(
    val stdout: String = "",
    val stderr: String = "",
    val exitCode: Int = 0,
    val executionTimeMs: Long = 0L,
    val errorMessage: String? = null
)

interface TermuxRunCommandClient {
    fun buildRunCommandIntent(request: TermuxCommandRequest, resultPendingIntent: PendingIntent? = null): Intent
    suspend fun executeCommand(request: TermuxCommandRequest, timeoutMs: Long = 30000L): TermuxCommandResult
}
