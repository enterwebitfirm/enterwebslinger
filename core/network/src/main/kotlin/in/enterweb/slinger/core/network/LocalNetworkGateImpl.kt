package `in`.enterweb.slinger.core.network

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.system.ErrnoException
import android.system.OsConstants
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocalNetworkGateImpl @Inject constructor(
    @ApplicationContext private val context: Context
) : LocalNetworkGate {

    override fun getRequiredPermissions(): List<String> {
        val permissions = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.NEARBY_WIFI_DEVICES)
        }
        if (Build.VERSION.SDK_INT >= 37) {
            permissions.add("android.permission.ACCESS_LOCAL_NETWORK")
        }
        return permissions
    }

    override fun hasAllPermissions(): Boolean {
        return getRequiredPermissions().all { perm ->
            ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
        }
    }

    override fun checkPermissionStatus(): LocalNetworkPermissionStatus {
        val allGranted = hasAllPermissions()
        return if (allGranted) LocalNetworkPermissionStatus.GRANTED else LocalNetworkPermissionStatus.DENIED
    }

    override fun requiresPermission(context: Context): Boolean {
        return Build.VERSION.SDK_INT >= 37 && context.applicationInfo.targetSdkVersion >= 37
    }

    override fun isGranted(context: Context): Boolean {
        return getRequiredPermissions().all { perm ->
            ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
        }
    }

    override fun classifyLanError(throwable: Throwable): LanErrorKind {
        var cause: Throwable? = throwable
        while (cause != null) {
            if (cause is ErrnoException && cause.errno == OsConstants.EPERM) {
                return LanErrorKind.PERMISSION_DENIED_EPERM
            }
            if (cause is SecurityException && cause.message?.contains("ACCESS_LOCAL_NETWORK", ignoreCase = true) == true) {
                return LanErrorKind.PERMISSION_DENIED_EPERM
            }
            if (cause is SocketTimeoutException || cause is ConnectException) {
                return LanErrorKind.TCP_TIMEOUT
            }
            if (cause is UnknownHostException || cause is NoRouteToHostException) {
                return LanErrorKind.HOST_UNREACHABLE
            }
            cause = cause.cause
        }
        return LanErrorKind.UNKNOWN
    }
}
