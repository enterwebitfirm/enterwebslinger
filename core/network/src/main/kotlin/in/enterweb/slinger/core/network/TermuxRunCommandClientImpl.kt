package `in`.enterweb.slinger.core.network

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TermuxRunCommandClientImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val environmentDetector: TermuxEnvironmentDetector
) : TermuxRunCommandClient {

    companion object {
        const val TERMUX_PACKAGE_NAME = "com.termux"
        const val TERMUX_SERVICE_NAME = "com.termux.app.RunCommandService"
        const val ACTION_RUN_COMMAND = "com.termux.RUN_COMMAND"

        const val EXTRA_RUN_COMMAND_PATH = "com.termux.RUN_COMMAND_PATH"
        const val EXTRA_RUN_COMMAND_ARGUMENTS = "com.termux.RUN_COMMAND_ARGUMENTS"
        const val EXTRA_RUN_COMMAND_WORKDIR = "com.termux.RUN_COMMAND_WORKDIR"
        const val EXTRA_RUN_COMMAND_BACKGROUND = "com.termux.RUN_COMMAND_BACKGROUND"
        const val EXTRA_RUN_COMMAND_SESSION_ACTION = "com.termux.RUN_COMMAND_SESSION_ACTION"
        const val EXTRA_RUN_COMMAND_PENDING_INTENT = "com.termux.RUN_COMMAND_PENDING_INTENT"

        // Result keys returned by Termux
        const val EXTRA_RESULT_BUNDLE = "result"
        const val EXTRA_STDOUT = "stdout"
        const val EXTRA_STDERR = "stderr"
        const val EXTRA_EXIT_CODE = "exitCode"
        const val EXTRA_ERR_CODE = "errCode"
        const val EXTRA_ERR_MSG = "errmsg"

        private val requestCodeGen = AtomicInteger(1000)
    }

    override fun buildRunCommandIntent(
        request: TermuxCommandRequest,
        resultPendingIntent: PendingIntent?
    ): Intent {
        return Intent(ACTION_RUN_COMMAND).apply {
            component = ComponentName(TERMUX_PACKAGE_NAME, TERMUX_SERVICE_NAME)
            putExtra(EXTRA_RUN_COMMAND_PATH, request.executablePath)
            if (request.arguments.isNotEmpty()) {
                putExtra(EXTRA_RUN_COMMAND_ARGUMENTS, request.arguments)
            }
            request.workDir?.let {
                putExtra(EXTRA_RUN_COMMAND_WORKDIR, it)
            }
            putExtra(EXTRA_RUN_COMMAND_BACKGROUND, request.inBackground)
            putExtra(EXTRA_RUN_COMMAND_SESSION_ACTION, request.sessionAction)
            resultPendingIntent?.let {
                putExtra(EXTRA_RUN_COMMAND_PENDING_INTENT, it)
            }
        }
    }

    override suspend fun executeCommand(
        request: TermuxCommandRequest,
        timeoutMs: Long
    ): TermuxCommandResult = withContext(Dispatchers.IO) {
        if (!environmentDetector.isTermuxInstalled()) {
            return@withContext TermuxCommandResult(
                errorMessage = "Termux application is not installed on this device."
            )
        }

        if (!environmentDetector.isRunCommandPermissionGranted()) {
            return@withContext TermuxCommandResult(
                errorMessage = "com.termux.permission.RUN_COMMAND permission is not granted to Enterweb Slinger."
            )
        }

        val actionId = "in.enterweb.slinger.TERMUX_RESULT_${UUID.randomUUID()}"
        val deferred = CompletableDeferred<TermuxCommandResult>()
        val startTime = System.currentTimeMillis()

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                val elapsed = System.currentTimeMillis() - startTime
                if (intent == null) {
                    deferred.complete(
                        TermuxCommandResult(
                            executionTimeMs = elapsed,
                            errorMessage = "Null result intent received from Termux."
                        )
                    )
                    return
                }

                val bundle: Bundle? = intent.getBundleExtra(EXTRA_RESULT_BUNDLE) ?: intent.extras
                val stdout = bundle?.getString(EXTRA_STDOUT)
                    ?: intent.getStringExtra(EXTRA_STDOUT)
                    ?: ""
                val stderr = bundle?.getString(EXTRA_STDERR)
                    ?: intent.getStringExtra(EXTRA_STDERR)
                    ?: ""
                val exitCode = bundle?.getInt(EXTRA_EXIT_CODE, 0)
                    ?: intent.getIntExtra(EXTRA_EXIT_CODE, 0)
                val errCode = bundle?.getInt(EXTRA_ERR_CODE, 0)
                    ?: intent.getIntExtra(EXTRA_ERR_CODE, 0)
                val errmsg = bundle?.getString(EXTRA_ERR_MSG)
                    ?: intent.getStringExtra(EXTRA_ERR_MSG)

                val error = if (errCode != 0 || !errmsg.isNullOrBlank()) {
                    "Termux error $errCode: $errmsg"
                } else null

                deferred.complete(
                    TermuxCommandResult(
                        stdout = stdout,
                        stderr = stderr,
                        exitCode = exitCode,
                        executionTimeMs = elapsed,
                        errorMessage = error
                    )
                )
            }
        }

        val requestCode = requestCodeGen.incrementAndGet()
        val filter = IntentFilter(actionId)

        // API 34+ requires RECEIVER_EXPORTED when intent is sent across apps
        ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED
        )

        try {
            val resultIntent = Intent(actionId).setPackage(context.packageName)
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                requestCode,
                resultIntent,
                PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_MUTABLE
            )

            val serviceIntent = buildRunCommandIntent(request, pendingIntent)
            context.startService(serviceIntent)

            val result = withTimeoutOrNull(timeoutMs) {
                deferred.await()
            }

            result ?: TermuxCommandResult(
                executionTimeMs = timeoutMs,
                errorMessage = "Execution timed out after ${timeoutMs}ms waiting for Termux response."
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            val mapped = `in`.enterweb.slinger.core.security.errors.SlingerErrorMapper.fromThrowable(e, protocol = "TERMUX", operation = "RUN_COMMAND")
            `in`.enterweb.slinger.core.security.logging.SlingerLogger.recordError("OPERATE", "TermuxClient", mapped, System.currentTimeMillis() - startTime)
            TermuxCommandResult(
                executionTimeMs = System.currentTimeMillis() - startTime,
                errorMessage = "${mapped.userMessage} [${mapped.code}]"
            )
        } finally {
            try {
                context.unregisterReceiver(receiver)
            } catch (e: Exception) {
                `in`.enterweb.slinger.core.security.logging.SlingerLogger.d(
                    "OPERATE", "TermuxClient", "Receiver already unregistered: ${e.message}", "TERMUX"
                )
            }
        }
    }
}
