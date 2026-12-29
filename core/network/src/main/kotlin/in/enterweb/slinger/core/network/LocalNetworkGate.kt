package `in`.enterweb.slinger.core.network

enum class LocalNetworkPermissionStatus {
    GRANTED,
    DENIED,
    NOT_REQUIRED
}

enum class LanErrorKind {
    PERMISSION_DENIED_EPERM,
    TCP_TIMEOUT,
    HOST_UNREACHABLE,
    UNKNOWN
}

interface LocalNetworkGate {
    fun checkPermissionStatus(): LocalNetworkPermissionStatus
    fun getRequiredPermissions(): List<String>
    fun hasAllPermissions(): Boolean
    fun requiresPermission(context: android.content.Context): Boolean
    fun isGranted(context: android.content.Context): Boolean
    fun classifyLanError(throwable: Throwable): LanErrorKind
}

typealias LocalNetworkPermissionGate = LocalNetworkGate
