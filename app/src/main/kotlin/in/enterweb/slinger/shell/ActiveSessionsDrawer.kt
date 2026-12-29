package `in`.enterweb.slinger.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.ListAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.core.sessions.registry.ActiveSession
import `in`.enterweb.slinger.core.sessions.registry.SessionType
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActiveSessionsDrawer(
    sessions: List<ActiveSession>,
    onSelectSession: (String) -> Unit,
    onCloseSession: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalSlingerGlassColors.current

    // Live tick for updating elapsed durations
    var currentTimeMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            currentTimeMs = System.currentTimeMillis()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceGlassElevated,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.ListAlt,
                        contentDescription = null,
                        tint = colors.accentCyan,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "ACTIVE SESSIONS REGISTRY",
                        color = colors.accentCyan,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                    )
                }

                NocStatusBadge(
                    status = if (sessions.isNotEmpty()) NocStatus.ACTIVE else NocStatus.HEALTHY,
                    label = "${sessions.size} RUNNING"
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (sessions.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.HourglassEmpty,
                        contentDescription = null,
                        tint = colors.textSecondary.copy(alpha = 0.5f),
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "No active background sessions",
                        color = colors.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Background tools such as SSH terminals, continuous WinMTR, iPerf3 runs, PCAP capture, VPN tunnels, pocket servers, and telemetry receivers will be tracked here.",
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(sessions, key = { it.sessionId }) { session ->
                        val elapsedSec = ((currentTimeMs - session.startedAtEpochMs) / 1000).coerceAtLeast(0)
                        val durationFormatted = formatDuration(elapsedSec)

                        val (typeTitle, targetDesc) = formatSessionInfo(session.sessionType)

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.surfaceGlass, RoundedCornerShape(10.dp))
                                .border(1.dp, colors.borderHairline, RoundedCornerShape(10.dp))
                                .padding(14.dp),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                // Header row: Live dot + Session ID + Duration + Badge
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .background(colors.accentEmerald, CircleShape)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = typeTitle,
                                            color = colors.textPrimary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace,
                                        )
                                    }

                                    Text(
                                        text = durationFormatted,
                                        color = colors.accentCyan,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                // Target summary
                                Text(
                                    text = targetDesc,
                                    color = colors.textSecondary,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )

                                // Action Buttons Row: Open / Switch + Kill / Stop
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(
                                        onClick = { onCloseSession(session.sessionId) },
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentRed),
                                        modifier = Modifier.height(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = "Kill",
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("KILL / STOP", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    }

                                    Spacer(modifier = Modifier.width(8.dp))

                                    Button(
                                        onClick = {
                                            onSelectSession(session.sessionId)
                                            onDismiss()
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = colors.accentCyan,
                                            contentColor = colors.onAccent
                                        ),
                                        modifier = Modifier.height(32.dp)
                                    ) {
                                        Text(
                                            "OPEN / SWITCH",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Icon(
                                            Icons.Default.ArrowForward,
                                            contentDescription = "Switch",
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

private fun formatDuration(seconds: Long): String {
    val hrs = seconds / 3600
    val mins = (seconds % 3600) / 60
    val secs = seconds % 60
    return if (hrs > 0) {
        String.format(java.util.Locale.US, "%02d:%02d:%02d", hrs, mins, secs)
    } else {
        String.format(java.util.Locale.US, "%02d:%02d", mins, secs)
    }
}

private fun formatSessionInfo(type: SessionType): Pair<String, String> {
    return when (type) {
        is SessionType.SshTerminal -> "SSH TERMINAL" to "Target: ${type.host}:${type.port}"
        is SessionType.Telnet -> "TELNET TERMINAL" to "Target: ${type.host}:${type.port}"
        is SessionType.RemoteDesktop -> "${type.protocol} DESKTOP" to "Target: ${type.host}:${type.port}"
        is SessionType.SshPortForwarding -> "SSH PORT FORWARD" to "${type.tunnelType} :${type.bindPort} -> ${type.destHost}:${type.destPort}"
        is SessionType.UsbSerial -> "USB-OTG SERIAL" to "Device: ${type.deviceName} (${type.baudRate} baud)"
        is SessionType.LocalShell -> "LOCAL PTY SHELL" to "Shell: ${type.shellPath}"
        is SessionType.TermuxSsh -> "TERMUX BRIDGE SSH" to "Endpoint: ${type.host}:${type.port}"
        is SessionType.ContinuousMtr -> "CONTINUOUS WinMTR" to "Tracing: ${type.target}"
        is SessionType.IPerf3Run -> "iPerf3 ACTIVE TEST" to "Server: ${type.server} [${type.mode}]"
        is SessionType.PcapCapture -> "LIVE PCAP CAPTURE" to "Interface: ${type.interfaceName}"
        is SessionType.VpnTunnel -> "VPN TUNNEL (ACTIVE)" to "Profile: ${type.configName}"
        is SessionType.StagingServer -> "POCKET STAGING SERVER" to "Service: ${type.serverType} on port ${type.port}"
        is SessionType.TelemetryListener -> "TELEMETRY LISTENER" to "Daemon: ${type.listenerType} on port ${type.port}"
    }
}
