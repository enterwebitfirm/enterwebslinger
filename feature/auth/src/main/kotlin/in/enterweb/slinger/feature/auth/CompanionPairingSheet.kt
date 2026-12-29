package `in`.enterweb.slinger.feature.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompanionPairingSheet(
    isConnected: Boolean = true,
    agentHost: String = "companion.lab.enterweb.in:8443",
    onPairNewAgent: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalSlingerGlassColors.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceGlassElevated,
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Terminal,
                    contentDescription = null,
                    tint = colors.accentCyan,
                    modifier = Modifier.padding(end = 8.dp),
                )
                Text(
                    text = "TIER-4 mTLS 1.3 GO COMPANION AGENT",
                    color = colors.accentCyan,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = "STATUS: ", color = colors.textSecondary, fontSize = 12.sp)
                NocStatusBadge(
                    status = if (isConnected) NocStatus.HEALTHY else NocStatus.CRITICAL,
                    label = if (isConnected) "CONNECTED (mTLS 1.3 PINNED)" else "DISCONNECTED",
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surfaceGlass, RoundedCornerShape(8.dp))
                    .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
                    .padding(12.dp),
            ) {
                Column {
                    Text(text = "TARGET JUMP HOST:", color = colors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    Text(text = agentHost, color = colors.textPrimary, fontSize = 13.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(text = "SHA-256 FINGERPRINT: 7f8a...9c2d", color = colors.accentEmerald, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = {
                    onPairNewAgent()
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(imageVector = Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                Text(text = "SCAN PAIRING QR / PAIR NEW AGENT", fontWeight = FontWeight.Bold)
            }
        }
    }
}
