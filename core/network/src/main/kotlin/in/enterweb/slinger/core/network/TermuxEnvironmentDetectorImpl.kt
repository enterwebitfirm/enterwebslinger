package `in`.enterweb.slinger.core.network

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TermuxEnvironmentDetectorImpl @Inject constructor(
    @param:ApplicationContext private val context: Context
) : TermuxEnvironmentDetector {

    companion object {
        const val TERMUX_PACKAGE_NAME = "com.termux"
        const val TERMUX_RUN_COMMAND_SERVICE = "com.termux.app.RunCommandService"
        const val PERMISSION_RUN_COMMAND = "com.termux.permission.RUN_COMMAND"
    }

    override suspend fun detectEnvironment(host: String, port: Int): TermuxEnvironmentStatus {
        val installed = isTermuxInstalled()
        val runCmdAvailable = isRunCommandServiceAvailable()
        val runCmdGranted = isRunCommandPermissionGranted()
        val sshdUp = checkSshdReachable(host, port)
        val versionName = getTermuxVersionName()

        return TermuxEnvironmentStatus(
            isInstalled = installed,
            isRunCommandAvailable = runCmdAvailable,
            isRunCommandPermissionGranted = runCmdGranted,
            isSshdReachable = sshdUp,
            packageVersionName = versionName
        )
    }

    override fun isTermuxInstalled(): Boolean {
        return try {
            context.packageManager.getPackageInfo(
                TERMUX_PACKAGE_NAME,
                PackageManager.PackageInfoFlags.of(0)
            )
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    private fun getTermuxVersionName(): String? {
        return try {
            val info = context.packageManager.getPackageInfo(
                TERMUX_PACKAGE_NAME,
                PackageManager.PackageInfoFlags.of(0)
            )
            info.versionName
        } catch (_: Exception) {
            null
        }
    }

    override fun isRunCommandServiceAvailable(): Boolean {
        return try {
            val intent = Intent("com.termux.RUN_COMMAND").apply {
                component = ComponentName(TERMUX_PACKAGE_NAME, TERMUX_RUN_COMMAND_SERVICE)
            }
            val services = context.packageManager.queryIntentServices(
                intent,
                PackageManager.ResolveInfoFlags.of(0)
            )
            services.isNotEmpty()
        } catch (_: Exception) {
            false
        }
    }

    override fun isRunCommandPermissionGranted(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            PERMISSION_RUN_COMMAND
        ) == PackageManager.PERMISSION_GRANTED
    }

    override suspend fun checkSshdReachable(host: String, port: Int, timeoutMs: Int): Boolean =
        withContext(Dispatchers.IO) {
            try {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(host, port), timeoutMs)
                    true
                }
            } catch (_: Exception) {
                false
            }
        }
}
