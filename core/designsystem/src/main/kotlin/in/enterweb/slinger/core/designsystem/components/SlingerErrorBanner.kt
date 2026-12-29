package `in`.enterweb.slinger.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.core.security.errors.RecoveryAction
import `in`.enterweb.slinger.core.security.errors.SlingerError

/**
 * Unified NOC-styled error banner displaying a non-technical user message,
 * tabular monospace error code, and a one-tap recovery action.
 */
@Composable
fun SlingerErrorBanner(
    error: SlingerError,
    modifier: Modifier = Modifier,
    onRecoveryAction: ((RecoveryAction) -> Unit)? = null,
    onDismiss: (() -> Unit)? = null
) {
    val colors = LocalSlingerGlassColors.current
    val accent = when (error) {
        is SlingerError.NetworkTimeout, is SlingerError.PermissionDenied -> colors.accentAmber
        else -> colors.accentRed
    }
    val icon = when (error) {
        is SlingerError.AuthFailure -> Icons.Default.Key
        is SlingerError.PermissionDenied -> Icons.Default.Lock
        is SlingerError.KeystoreFailure -> Icons.Default.Security
        is SlingerError.NetworkTimeout -> Icons.Default.Refresh
        else -> Icons.Default.ErrorOutline
    }
    val onAccentFg = when (error) {
        is SlingerError.NetworkTimeout, is SlingerError.PermissionDenied -> colors.onAccent
        else -> colors.onCritical
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(accent.copy(alpha = 0.10f), RoundedCornerShape(10.dp))
            .border(1.dp, accent.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = error.code + (error.protocol?.let { " | $it" } ?: ""),
                    color = accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
            if (onDismiss != null) {
                TextButton(onClick = onDismiss) {
                    Text("Dismiss", color = colors.textSecondary, fontSize = 11.sp)
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = error.userMessage,
            color = colors.textPrimary,
            fontSize = 12.sp
        )

        if (onRecoveryAction != null && error.recoveryAction != RecoveryAction.NONE) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { onRecoveryAction(error.recoveryAction) },
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = onAccentFg),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(
                        imageVector = when (error.recoveryAction) {
                            RecoveryAction.RETRY -> Icons.Default.Refresh
                            RecoveryAction.VIEW_LOGS -> Icons.Default.BugReport
                            RecoveryAction.CHECK_CREDENTIALS -> Icons.Default.Key
                            RecoveryAction.GRANT_PERMISSION -> Icons.Default.Lock
                            RecoveryAction.VERIFY_CERTIFICATE -> Icons.Default.Security
                            RecoveryAction.NONE -> Icons.Default.ErrorOutline
                        },
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(error.recoveryAction.label, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
