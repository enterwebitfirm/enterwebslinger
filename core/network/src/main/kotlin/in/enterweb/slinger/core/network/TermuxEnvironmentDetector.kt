package `in`.enterweb.slinger.core.network

data class TermuxEnvironmentStatus(
    val isInstalled: Boolean,
    val isRunCommandAvailable: Boolean,
    val isRunCommandPermissionGranted: Boolean,
    val isSshdReachable: Boolean,
    val packageVersionName: String? = null
)

interface TermuxEnvironmentDetector {
    suspend fun detectEnvironment(host: String = "127.0.0.1", port: Int = 8022): TermuxEnvironmentStatus
    fun isTermuxInstalled(): Boolean
    fun isRunCommandServiceAvailable(): Boolean
    fun isRunCommandPermissionGranted(): Boolean
    suspend fun checkSshdReachable(host: String = "127.0.0.1", port: Int = 8022, timeoutMs: Int = 800): Boolean
}
