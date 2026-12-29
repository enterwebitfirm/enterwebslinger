package `in`.enterweb.slinger

import android.app.Application
import android.os.Build
import androidx.hilt.work.HiltWorkerFactory
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import `in`.enterweb.slinger.core.security.LifecycleAutoLocker
import `in`.enterweb.slinger.core.security.PiiRedactionProxy
import `in`.enterweb.slinger.core.security.PiiRedactor
import `in`.enterweb.slinger.core.security.logging.LogSeverity
import `in`.enterweb.slinger.core.security.logging.SlingerLogger
import org.bouncycastle.jce.provider.BouncyCastleProvider
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.security.Security
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

@HiltAndroidApp
class SlingerApp : Application(), Configuration.Provider {

    @Inject
    lateinit var lifecycleAutoLocker: LifecycleAutoLocker

    @Inject
    lateinit var piiRedactionProxy: PiiRedactionProxy

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    companion object {
        private val bcInitialized = AtomicBoolean(false)

        fun initBouncyCastle() {
            if (bcInitialized.compareAndSet(false, true)) {
                try {
                    // Append BouncyCastle instead of replacing Conscrypt at priority slot 1
                    val existing = Security.getProvider(BouncyCastleProvider.PROVIDER_NAME)
                    if (existing !is BouncyCastleProvider) {
                        Security.removeProvider(BouncyCastleProvider.PROVIDER_NAME)
                        Security.addProvider(BouncyCastleProvider())
                    }
                } catch (e: Exception) {
                    SlingerLogger.w(
                        hub = "SYSTEM",
                        module = "BouncyCastleInit",
                        message = "Failed to register BouncyCastle provider: ${e.javaClass.simpleName} - ${e.message}",
                        protocol = "CRYPTO",
                        errorCode = "ERR_BC_INIT"
                    )
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        SlingerLogger.init(File(filesDir, "logs"))
        SlingerLogger.i(
            hub = "SYSTEM",
            module = "SlingerApp",
            message = "Enterweb Slinger initialized (API ${Build.VERSION.SDK_INT}, device=${Build.MANUFACTURER} ${Build.MODEL})"
        )
        initBouncyCastle()
        setupUncaughtExceptionHandler()
        ProcessLifecycleOwner.get().lifecycle.addObserver(lifecycleAutoLocker)
    }

    private fun setupUncaughtExceptionHandler() {
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val rawMessage = throwable.message ?: "No message"
                val safeMessage = try {
                    val logRedacted = PiiRedactor.redact(rawMessage)
                    if (::piiRedactionProxy.isInitialized) {
                        piiRedactionProxy.redactPii(logRedacted).redactedPrompt
                    } else {
                        logRedacted
                    }
                } catch (_: Throwable) {
                    "Message redacted"
                }

                // Flush latest redacted diagnostic ring buffer synchronously before termination
                SlingerLogger.e(
                    hub = "SYSTEM",
                    module = "UncaughtException",
                    message = "FATAL on thread '${thread.name}': ${throwable.javaClass.name}: $safeMessage",
                    errorCode = "ERR_FATAL_CRASH"
                )
                SlingerLogger.flushSync()

                val recentLogs = try {
                    SlingerLogger.getRecentForAiOps(limit = 80, minSeverity = LogSeverity.DEBUG)
                } catch (_: Throwable) {
                    "(unavailable)"
                }

                val crashFile = File(filesDir, "last_crash.log")
                val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())

                val buildInfo = StringBuilder().apply {
                    append("=== ENTERWEB SLINGER CRASH LOG ===\n")
                    append("Timestamp: ").append(timestamp).append("\n")
                    append("Device: ").append(Build.MANUFACTURER).append(" ").append(Build.MODEL).append("\n")
                    append("Android OS: ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n")
                    val threadIdValue = if (Build.VERSION.SDK_INT >= 36) thread.threadId() else @Suppress("DEPRECATION") thread.id
                    append("Thread: ").append(thread.name).append(" [ID ").append(threadIdValue).append("]\n")
                    append("Exception: ").append(throwable.javaClass.name).append(": ").append(safeMessage).append("\n\n")
                    append("--- STACK TRACE ---\n")
                }.toString()

                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                val traceText = try {
                    val logRedactedTrace = PiiRedactor.redact(sw.toString())
                    if (::piiRedactionProxy.isInitialized) {
                        piiRedactionProxy.redactPii(logRedactedTrace).redactedPrompt
                    } else {
                        logRedactedTrace
                    }
                } catch (_: Throwable) {
                    sw.toString().lineSequence().take(40).joinToString("\n")
                }

                val fullCrashReport = buildString {
                    append(buildInfo)
                    append(traceText)
                    if (recentLogs.isNotBlank()) {
                        append("\n\n--- RECENT DIAGNOSTIC LOGS (REDACTED) ---\n")
                        append(recentLogs)
                    }
                }
                crashFile.writeText(fullCrashReport.take(65_536))
            } catch (_: Throwable) {
                // Ignore secondary errors during crash recording to avoid recursive handler loops
            }
            defaultHandler?.uncaughtException(thread, throwable)
        }
    }
}
