package `in`.enterweb.slinger.feature.aiops.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.enterweb.slinger.core.designsystem.components.GlassCard
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors

data class CliCommandReference(
    val vendor: String, // Cisco, Junos, FortiOS, PAN-OS, RouterOS, Linux, PowerShell
    val category: String, // Interfaces, Routing, VLAN, VPN, Firewall, Diagnostics, System
    val description: String,
    val commandTemplate: String
)

@Composable
fun VendorCliCheatSheetsScreen(
    onSendToSshSession: ((command: String) -> Unit)? = null,
    onExplainInChat: ((command: String, vendor: String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = LocalSlingerGlassColors.current
    val clipboardManager = LocalClipboardManager.current

    var searchQuery by remember { mutableStateOf("") }
    var selectedVendor by remember { mutableStateOf("ALL") }
    var selectedCategory by remember { mutableStateOf("ALL") }

    val vendors = listOf("ALL", "Cisco", "Junos", "FortiOS", "PAN-OS", "RouterOS", "Linux", "PowerShell")
    val categories = listOf("ALL", "Interfaces", "Routing", "VLAN", "VPN", "Firewall", "Diagnostics", "System")

    val commands = remember {
        listOf(
            // Cisco
            CliCommandReference("Cisco", "Interfaces", "Display interface status & IP brief", "show ip interface brief"),
            CliCommandReference("Cisco", "Routing", "Show IPv4 routing table", "show ip route"),
            CliCommandReference("Cisco", "Routing", "Show BGP summary & peer states", "show ip bgp summary"),
            CliCommandReference("Cisco", "VLAN", "List active VLANs and assigned ports", "show vlan brief"),
            CliCommandReference("Cisco", "Diagnostics", "Capture traffic on interface", "monitor capture <capName> interface <int> both match any"),
            CliCommandReference("Cisco", "System", "Show model, OS version and serial number", "show version"),

            // Junos
            CliCommandReference("Junos", "Interfaces", "Display interface status summary", "show interfaces terse"),
            CliCommandReference("Junos", "Routing", "Display routing table entries", "show route"),
            CliCommandReference("Junos", "Routing", "Check BGP peer state and prefixes", "show bgp summary"),
            CliCommandReference("Junos", "Firewall", "View active firewall counter matches", "show firewall log"),
            CliCommandReference("Junos", "Diagnostics", "Trace route to host", "traceroute <targetIp>"),

            // FortiOS
            CliCommandReference("FortiOS", "Interfaces", "Show network interface configuration", "get system interface physical"),
            CliCommandReference("FortiOS", "Firewall", "Show active session table entries", "diagnose sys session filter dst <ip>\ndiagnose sys session list"),
            CliCommandReference("FortiOS", "VPN", "Show IPsec tunnel SA status", "diagnose vpn ike gateway list"),
            CliCommandReference("FortiOS", "Diagnostics", "Packet sniffer on interface", "diagnose sniffer packet <interface> '<filter>' 4 0 l"),

            // PAN-OS
            CliCommandReference("PAN-OS", "Interfaces", "Show interface hardware status", "show interface <interface>"),
            CliCommandReference("PAN-OS", "Firewall", "Show active security sessions", "show session all filter destination <ip>"),
            CliCommandReference("PAN-OS", "VPN", "Show IKE/IPsec SA status", "show vpn ike-sa"),

            // RouterOS
            CliCommandReference("RouterOS", "Interfaces", "Print all interface configurations", "/interface print detail"),
            CliCommandReference("RouterOS", "Routing", "Print active IP routes", "/ip route print detail"),
            CliCommandReference("RouterOS", "Firewall", "Print firewall filter rules & counters", "/ip firewall filter print stats"),
            CliCommandReference("RouterOS", "Diagnostics", "Torch real-time interface monitor", "/tool torch interface=<interface>"),

            // Linux
            CliCommandReference("Linux", "Interfaces", "Display interface addresses & status", "ip -c a"),
            CliCommandReference("Linux", "Routing", "Show kernel routing table", "ip route show"),
            CliCommandReference("Linux", "Diagnostics", "Display listening TCP/UDP sockets", "ss -tulpn"),
            CliCommandReference("Linux", "Diagnostics", "Live packet capture on interface", "tcpdump -i <interface> -nn -s0 -c 100 'port 80 or port 443'"),
            CliCommandReference("Linux", "VPN", "Show WireGuard tunnel status", "wg show"),

            // PowerShell
            CliCommandReference("PowerShell", "Diagnostics", "Test TCP port connectivity", "Test-NetConnection -ComputerName <host> -Port <port>"),
            CliCommandReference("PowerShell", "Interfaces", "Get network adapter IP details", "Get-NetIPConfiguration -All"),
            CliCommandReference("PowerShell", "Diagnostics", "Resolve DNS query with type", "Resolve-DnsName -Name <domain> -Type A"),
            CliCommandReference("PowerShell", "Firewall", "Get active Windows Firewall rules", "Get-NetFirewallRule -Enabled True | Select-Object Name, DisplayName, Action")
        )
    }

    val filteredCommands = remember(searchQuery, selectedVendor, selectedCategory) {
        commands.filter { cmd ->
            (selectedVendor == "ALL" || cmd.vendor.equals(selectedVendor, ignoreCase = true)) &&
            (selectedCategory == "ALL" || cmd.category.equals(selectedCategory, ignoreCase = true)) &&
            (searchQuery.isBlank() || cmd.description.contains(searchQuery, ignoreCase = true) || cmd.commandTemplate.contains(searchQuery, ignoreCase = true))
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceGlass.copy(alpha = 0.3f))
            .padding(16.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = "OFFLINE VENDOR CLI CHEAT SHEETS",
                    color = colors.accentCyan,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "7 Platforms: Cisco, Junos, FortiOS, PAN-OS, RouterOS, Linux & PowerShell",
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Search Bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search CLI commands, syntax, keywords...", fontSize = 11.sp) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = colors.accentCyan) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = colors.textPrimary,
                unfocusedTextColor = colors.textPrimary,
                focusedBorderColor = colors.accentCyan,
                unfocusedBorderColor = colors.borderHairline
            )
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Vendor Selector Row
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(vendors) { vendor ->
                OutlinedButton(
                    onClick = { selectedVendor = vendor },
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (selectedVendor == vendor) colors.surfaceGlassElevated else colors.surfaceGlass,
                        contentColor = if (selectedVendor == vendor) colors.accentCyan else colors.textSecondary
                    )
                ) {
                    Text(vendor, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Category Selector Row
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(categories) { cat ->
                OutlinedButton(
                    onClick = { selectedCategory = cat },
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (selectedCategory == cat) colors.surfaceGlassElevated else colors.surfaceGlass,
                        contentColor = if (selectedCategory == cat) colors.accentCyan else colors.textSecondary
                    )
                ) {
                    Text(cat, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Commands List
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(colors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
                .padding(12.dp)
        ) {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filteredCommands) { cmd ->
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "[${cmd.vendor}] ${cmd.description}",
                                    color = colors.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = cmd.category,
                                    color = colors.accentCyan,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(colors.surfaceGlass, RoundedCornerShape(4.dp))
                                    .padding(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = cmd.commandTemplate,
                                        color = colors.accentCyan,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Row {
                                        if (onExplainInChat != null) {
                                            IconButton(onClick = {
                                                onExplainInChat(cmd.commandTemplate, cmd.vendor)
                                            }) {
                                                Icon(Icons.Default.AutoAwesome, contentDescription = "Explain in Chat", tint = colors.accentCyan)
                                            }
                                        }
                                        IconButton(onClick = {
                                            clipboardManager.setText(AnnotatedString(cmd.commandTemplate))
                                        }) {
                                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy", tint = colors.accentCyan)
                                        }
                                        if (onSendToSshSession != null) {
                                            IconButton(onClick = {
                                                onSendToSshSession(cmd.commandTemplate)
                                            }) {
                                                Icon(Icons.Default.Send, contentDescription = "Send", tint = colors.accentCyan)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
