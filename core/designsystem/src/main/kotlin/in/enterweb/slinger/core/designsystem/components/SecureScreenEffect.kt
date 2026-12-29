package `in`.enterweb.slinger.core.designsystem.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import java.util.WeakHashMap

/**
 * Reference-counted per-Activity FLAG_SECURE guard.
 * Prevents nested modals or transitions between two sensitive screens from
 * prematurely clearing FLAG_SECURE while a sensitive screen remains active.
 */
private object SecureWindowRegistry {
    private val lock = Any()
    private val refCounts = WeakHashMap<Activity, Int>()

    fun acquire(activity: Activity) {
        synchronized(lock) {
            val next = (refCounts[activity] ?: 0) + 1
            refCounts[activity] = next
            if (next == 1) {
                activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }

    fun release(activity: Activity) {
        synchronized(lock) {
            val current = refCounts[activity] ?: return
            if (current <= 1) {
                refCounts.remove(activity)
                activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            } else {
                refCounts[activity] = current - 1
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Scopes [WindowManager.LayoutParams.FLAG_SECURE] strictly to the lifetime of this
 * composable in the composition tree. Apply only on authentication, vault/backup
 * passphrase, AD LAPS/BitLocker, and PKI screens so non-sensitive diagnostic screens
 * remain capturable for field reporting and visual verification.
 */
@Composable
fun SecureScreenEffect() {
    val context = LocalContext.current
    DisposableEffect(context) {
        val activity = context.findActivity()
        if (activity != null) {
            SecureWindowRegistry.acquire(activity)
        }
        onDispose {
            if (activity != null) {
                SecureWindowRegistry.release(activity)
            }
        }
    }
}
