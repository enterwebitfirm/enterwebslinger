package `in`.enterweb.slinger.core.security

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

@Singleton
class WriteGateControllerImpl @Inject constructor() : WriteGateController {

    private val requestMutex = Mutex()
    private val stateLock = Any()

    private val _pendingAction = MutableStateFlow<WriteGateAction?>(null)
    val pendingAction: StateFlow<WriteGateAction?> = _pendingAction.asStateFlow()

    private var actionContinuation: kotlinx.coroutines.CancellableContinuation<WriteGateResult>? = null

    override suspend fun requestConfirmation(action: WriteGateAction): WriteGateResult =
        requestMutex.withLock {
            suspendCancellableCoroutine { cont ->
                synchronized(stateLock) {
                    actionContinuation = cont
                    _pendingAction.value = action
                }
                cont.invokeOnCancellation {
                    synchronized(stateLock) {
                        if (actionContinuation === cont) {
                            actionContinuation = null
                            _pendingAction.value = null
                        }
                    }
                }
            }
        }

    // Called after BiometricPrompt succeeds with the SHA-256 hex digest of action.proposedDiff
    fun approveCurrentAction(actionHash: String) {
        val (action, cont) = synchronized(stateLock) {
            val currentAction = _pendingAction.value ?: return
            val currentCont = actionContinuation
            _pendingAction.value = null
            actionContinuation = null
            currentAction to currentCont
        }

        val computedHashBytes = computeDiffHashBytes(action.proposedDiff)
        val providedHashBytes = hexToBytesOrNull(actionHash)

        val result = if (providedHashBytes != null && MessageDigest.isEqual(computedHashBytes, providedHashBytes)) {
            WriteGateResult.Approved
        } else {
            WriteGateResult.Rejected("Diff Hash Mismatch (Tampering Detected)")
        }

        if (cont != null && cont.isActive) {
            cont.resume(result)
        }
    }

    fun rejectCurrentAction(reason: String) {
        val cont = synchronized(stateLock) {
            _pendingAction.value = null
            actionContinuation.also { actionContinuation = null }
        }
        if (cont != null && cont.isActive) {
            cont.resume(WriteGateResult.Rejected(reason))
        }
    }

    fun cancelCurrentAction() {
        val cont = synchronized(stateLock) {
            _pendingAction.value = null
            actionContinuation.also { actionContinuation = null }
        }
        if (cont != null && cont.isActive) {
            cont.resume(WriteGateResult.Cancelled)
        }
    }

    companion object {
        fun computeDiffHash(proposedDiff: String): String =
            computeDiffHashBytes(proposedDiff).joinToString("") { "%02x".format(it) }

        private fun computeDiffHashBytes(proposedDiff: String): ByteArray =
            MessageDigest.getInstance("SHA-256").digest(proposedDiff.toByteArray(Charsets.UTF_8))

        private fun hexToBytesOrNull(hex: String): ByteArray? {
            val clean = hex.trim()
            if (clean.length != 64) return null
            return try {
                ByteArray(clean.length / 2) { i ->
                    clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
                }
            } catch (_: NumberFormatException) {
                null
            }
        }
    }
}
