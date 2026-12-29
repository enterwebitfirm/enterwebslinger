package `in`.enterweb.slinger.feature.operate

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.enterweb.slinger.core.designsystem.components.GlassCard
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors

data class OperateToolCard(
    val title: String,
    val description: String,
    val icon: ImageVector,
    val toolId: String,
)

private data class OperateToolSection(
    val title: String,
    val icon: ImageVector,
    val tools: List<OperateToolCard>,
)

@Composable
fun OperateHubScreen(
    onToolSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalSlingerGlassColors.current
    val sections = listOf(
        OperateToolSection(
            title = "INVENTORY & CONSOLES",
            icon = Icons.Default.Terminal,
            tools = listOf(
                OperateToolCard("Host & Device Inventory", "Workspace host directory, protocol badges & 1-tap launchers", Icons.Default.Dns, "operate_inventory"),
                OperateToolCard("Deep Device Inspector", "Multi-protocol SNMP/CLI deep walk & firewall telemetry", Icons.Default.Search, "operate_deep_inspector"),
                OperateToolCard("SSHv2 & USB-OTG Serial Console", "VT100 terminal, extra keys, ROMMON break & Cisco show parser", Icons.Default.Terminal, "operate_terminal"),
                OperateToolCard("Termux Linux & Local Shell", "Localhost SSH :8022, RUN_COMMAND IPC & unrooted /system/bin/sh", Icons.Default.Terminal, "operate_termux"),
                OperateToolCard("MikroTik API & Remote Desktop", "RouterOS API, MNDP discovery & pure-Kotlin VNC / Guacamole", Icons.Default.Computer, "operate_vnc_mikrotik"),
            ),
        ),
        OperateToolSection(
            title = "FILES, BACKUPS & AUTOMATION",
            icon = Icons.Default.Code,
            tools = listOf(
                OperateToolCard("Unified File Manager & Staging", "SFTP/SMB/FTP/WebDAV & Pocket Staging Servers (TFTP/FTP/HTTP/DHCP)", Icons.Default.Folder, "operate_files_staging"),
                OperateToolCard("Config Backup & Golden Diff", "SSH running-config snapshots, Myers diff & golden version tagging", Icons.Default.History, "operate_config_backup"),
                OperateToolCard("Concurrent SSH Batch Automation", "Jinja templates, fan-out pushes, Myers diffs & write-gate", Icons.Default.Code, "operate_batch"),
            ),
        ),
        OperateToolSection(
            title = "SERVERS, IDENTITY & CLOUD",
            icon = Icons.Default.DeveloperBoard,
            tools = listOf(
                OperateToolCard("Active Directory (AD DS) Suite", "OU browser, unlocks, UTF-16LE password resets & LAPS/BitLocker", Icons.Default.AccountTree, "operate_ad"),
                OperateToolCard("WinRM & Linux Server Admin", "PowerShell/WinRM, systemd, journalctl tail & SNMP port audit", Icons.Default.DeveloperBoard, "operate_servers_snmp"),
                OperateToolCard("BMC, Hypervisors, DBs & Cloud", "Redfish/IPMI, Proxmox/ESXi, Docker/K8s & SQL/Redis Quick-Admin", Icons.Default.Router, "operate_bmc_cloud"),
                OperateToolCard("API, NetDevOps, NetBox & ITSM", "REST/gRPC/MQTT, NetBox IPAM, Git config vault & Jira/PagerDuty", Icons.Default.Build, "operate_netdevops_itsm"),
                OperateToolCard("Tier-4 Go Companion Agent Panel", "Hardened mTLS 1.3 Linux/Raspberry Pi root L2 controller", Icons.Default.Terminal, "aiops_companion"),
            ),
        ),
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = "HUB 3: OPERATE (MANAGE, TRANSFER & AUTOMATE)",
                    color = colors.accentCyan,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Zero-Laptop Systems Admin, Serial Console & Bench Staging Workstation",
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            NocStatusBadge(status = NocStatus.HEALTHY, label = "WRITE-GATE ACTIVE")
        }

        Spacer(modifier = Modifier.height(16.dp))

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            sections.forEachIndexed { index, section ->
                item(
                    key = "header_${section.title}",
                    span = { GridItemSpan(maxLineSpan) },
                ) {
                    Column(modifier = Modifier.padding(top = if (index == 0) 0.dp else 10.dp, bottom = 2.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = section.icon,
                                contentDescription = null,
                                tint = colors.accentCyan,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = section.title,
                                color = colors.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        HorizontalDivider(color = colors.borderHairline, thickness = 1.dp)
                    }
                }
                items(section.tools, key = { it.toolId }) { tool ->
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onToolSelected(tool.toolId) },
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Icon(
                                imageVector = tool.icon,
                                contentDescription = null,
                                tint = colors.accentCyan,
                                modifier = Modifier.padding(bottom = 6.dp),
                            )
                            Text(
                                text = tool.title,
                                color = colors.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = tool.description,
                                color = colors.textSecondary,
                                fontSize = 10.sp,
                                lineHeight = 13.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
