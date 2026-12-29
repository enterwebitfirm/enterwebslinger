package `in`.enterweb.slinger.core.designsystem.components

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.core.network.LanErrorKind
import `in`.enterweb.slinger.core.network.LocalNetworkPermissionStatus

@Composable
fun LocalNetworkPermissionBanner(
    status: LocalNetworkPermissionStatus,
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier,
    errorKind: LanErrorKind? = null,
    onOpenAppSettings: (() -> Unit)? = null,
    onCheckPermissionOnResume: (() -> Unit)? = null,
    showSettingsFallback: Boolean = true
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onCheckPermissionOnResume?.invoke()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    if (errorKind == null && (status == LocalNetworkPermissionStatus.GRANTED || status == LocalNetworkPermissionStatus.NOT_REQUIRED)) return

    val colors = LocalSlingerGlassColors.current
    val context = LocalContext.current
    val openSettingsAction = onOpenAppSettings ?: {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    val borderColor = if (errorKind == LanErrorKind.PERMISSION_DENIED_EPERM) colors.accentRed else colors.accentAmber
    val iconTint = if (errorKind == LanErrorKind.PERMISSION_DENIED_EPERM) colors.accentRed else colors.accentAmber

    val titleText = when (errorKind) {
        LanErrorKind.PERMISSION_DENIED_EPERM -> "Local Network Permission Denied (EPERM)"
        LanErrorKind.TCP_TIMEOUT -> "LAN TCP Socket Timeout (Restricted Network)"
        LanErrorKind.HOST_UNREACHABLE -> "Local Subnet Host Unreachable"
        else -> "Permissions Required for LAN Access"
    }

    val isApi37OrAbove = android.os.Build.VERSION.SDK_INT >= 37
    val descriptionText = when (errorKind) {
        LanErrorKind.PERMISSION_DENIED_EPERM ->
            "ACCESS_LOCAL_NETWORK was blocked by the OS kernel (EPERM) on Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT}). Grant permission or open App Settings to allow LAN probes."
        LanErrorKind.TCP_TIMEOUT ->
            if (isApi37OrAbove) {
                "Local sockets timed out. Verify that ACCESS_LOCAL_NETWORK is granted in Settings."
            } else {
                "Local sockets timed out. Verify LAN connectivity, AP client isolation, or firewall rules."
            }
        else ->
            if (isApi37OrAbove) {
                "ACCESS_LOCAL_NETWORK, ACCESS_FINE_LOCATION, and NEARBY_WIFI_DEVICES are required for subnet scans, socket probes, and Wi-Fi telemetry."
            } else {
                "ACCESS_FINE_LOCATION and NEARBY_WIFI_DEVICES are required for subnet scans, socket probes, and Wi-Fi telemetry."
            }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surfaceGlass, RoundedCornerShape(8.dp))
            .border(1.dp, borderColor, RoundedCornerShape(8.dp))
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.padding(end = 8.dp)
            )
            Text(
                text = titleText,
                color = colors.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = descriptionText,
            color = colors.textSecondary,
            fontSize = 10.sp,
            lineHeight = 14.sp
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = onRequestPermission,
                colors = ButtonDefaults.buttonColors(
                    containerColor = iconTint,
                    contentColor = if (errorKind == LanErrorKind.PERMISSION_DENIED_EPERM) colors.onCritical else colors.onAccent
                )
            ) {
                Text(text = "GRANT LOCAL NETWORK ACCESS", fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
            if (showSettingsFallback) {
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(onClick = openSettingsAction) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.padding(end = 4.dp)
                    )
                    Text(text = "SETTINGS", color = iconTint, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
