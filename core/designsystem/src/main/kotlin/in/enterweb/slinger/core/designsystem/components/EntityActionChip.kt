package `in`.enterweb.slinger.core.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.core.sessions.model.NetworkEntity
import `in`.enterweb.slinger.core.sessions.model.ToolTarget

@Composable
fun EntityActionChip(
    entity: NetworkEntity,
    onChain: (NetworkEntity, ToolTarget) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalSlingerGlassColors.current
    val clipboardManager = LocalClipboardManager.current
    var showMenu by remember { mutableStateOf(false) }

    val icon = when (entity) {
        is NetworkEntity.Ipv4, is NetworkEntity.Ipv6, is NetworkEntity.Cidr -> Icons.Default.Router
        is NetworkEntity.MacAddress -> Icons.Default.Lan
        is NetworkEntity.Domain, is NetworkEntity.Asn -> Icons.Default.Link
        else -> Icons.Default.QrCode
    }

    Box(modifier = modifier) {
        Surface(
            modifier = Modifier.clickable { showMenu = true },
            shape = RoundedCornerShape(6.dp),
            color = colors.surfaceGlassElevated,
            border = BorderStroke(1.dp, colors.borderHairline),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.accentCyan,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = entity.rawValue,
                    color = colors.accentCyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace,
                )
            }
        }

        DropdownMenu(
            expanded = showMenu,
            onDismissRequest = { showMenu = false },
            modifier = Modifier.padding(4.dp)
        ) {
            DropdownMenuItem(
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Speed, contentDescription = null, tint = colors.accentCyan, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Ping", fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                    }
                },
                onClick = {
                    showMenu = false
                    onChain(entity, ToolTarget.PING)
                }
            )

            DropdownMenuItem(
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Radar, contentDescription = null, tint = colors.accentCyan, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("WinMTR Path Trace", fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                    }
                },
                onClick = {
                    showMenu = false
                    onChain(entity, ToolTarget.WIN_MTR)
                }
            )

            DropdownMenuItem(
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Search, contentDescription = null, tint = colors.accentCyan, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Port Scan & Recon", fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                    }
                },
                onClick = {
                    showMenu = false
                    onChain(entity, ToolTarget.PORT_SCAN)
                }
            )

            DropdownMenuItem(
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Dns, contentDescription = null, tint = colors.accentCyan, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("DNS / WHOIS Lookup", fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                    }
                },
                onClick = {
                    showMenu = false
                    onChain(entity, ToolTarget.DNS_WHOIS)
                }
            )

            if (entity is NetworkEntity.MacAddress) {
                DropdownMenuItem(
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Lan, contentDescription = null, tint = colors.accentCyan, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("MAC Vendor Lookup", fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                        }
                    },
                    onClick = {
                        showMenu = false
                        onChain(entity, ToolTarget.MAC_LOOKUP)
                    }
                )
            }

            DropdownMenuItem(
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Terminal, contentDescription = null, tint = colors.accentCyan, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("SSH / Telnet Terminal", fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                    }
                },
                onClick = {
                    showMenu = false
                    onChain(entity, ToolTarget.SSH)
                }
            )

            DropdownMenuItem(
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.OpenInBrowser, contentDescription = null, tint = colors.accentCyan, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Open Web UI (HTTP/S)", fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                    }
                },
                onClick = {
                    showMenu = false
                    onChain(entity, ToolTarget.OPEN_WEB_UI)
                }
            )

            DropdownMenuItem(
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, tint = colors.accentCyan, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Copy Address", fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                    }
                },
                onClick = {
                    showMenu = false
                    clipboardManager.setText(AnnotatedString(entity.rawValue))
                    onChain(entity, ToolTarget.COPY)
                }
            )
        }
    }
}
