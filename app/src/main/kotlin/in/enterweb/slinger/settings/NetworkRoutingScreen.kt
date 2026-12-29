package `in`.enterweb.slinger.settings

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.enterweb.slinger.core.designsystem.components.GlassButton
import `in`.enterweb.slinger.core.designsystem.components.GlassCard
import `in`.enterweb.slinger.core.designsystem.components.GlassTopAppBar
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.core.network.routing.EgressTestResult
import `in`.enterweb.slinger.core.network.routing.InterfaceBindingMode
import `in`.enterweb.slinger.core.network.routing.NetworkBindingProvider
import `in`.enterweb.slinger.core.network.routing.ProxyMode
import kotlinx.coroutines.launch

@Composable
fun NetworkRoutingScreen(
    routingProvider: NetworkBindingProvider,
    onNavigateBack: () -> Unit
) {
    val colors = LocalSlingerGlassColors.current
    val scope = rememberCoroutineScope()

    val currentConfig by routingProvider.config.collectAsState()
    val interfaces by routingProvider.interfaces.collectAsState()

    var bindingMode by remember(currentConfig) { mutableStateOf(currentConfig.interfaceBindingMode) }
    var proxyMode by remember(currentConfig) { mutableStateOf(currentConfig.proxyMode) }
    var proxyHost by remember(currentConfig) { mutableStateOf(currentConfig.proxyHost) }
    var proxyPort by remember(currentConfig) { mutableStateOf(currentConfig.proxyPort.toString()) }
    var bypassListStr by remember(currentConfig) { mutableStateOf(currentConfig.bypassList.joinToString(", ")) }

    var isTesting by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<EgressTestResult?>(null) }

    LaunchedEffect(Unit) {
        routingProvider.refreshInterfaces()
    }

    Scaffold(
        topBar = {
            GlassTopAppBar(
                title = "INTERFACE BINDING & PROXY",
                subtitle = "Hardware interface pinning & bastion egress SOCKS5",
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = colors.accentCyan
                        )
                    }
                }
            )
        },
        containerColor = Color.Transparent
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(colors.backgroundStart, colors.backgroundEnd)
                    )
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Live Interfaces Card
            item {
                Text(
                    text = "ACTIVE DETECTED INTERFACES",
                    color = colors.accentCyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }

            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        if (interfaces.isEmpty()) {
                            Text(
                                text = "No active network interfaces detected.",
                                color = colors.textSecondary,
                                fontSize = 12.sp
                            )
                        } else {
                            interfaces.forEach { iface ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(if (iface.isConnected) colors.accentEmerald else colors.textMuted)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "${iface.type} (${iface.name})",
                                            color = colors.textPrimary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Text(
                                        text = iface.ipAddress ?: "No IP",
                                        color = colors.accentCyan,
                                        fontSize = 12.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Interface Pinning Section
            item {
                Text(
                    text = "HARDWARE INTERFACE PINNING",
                    color = colors.accentCyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }

            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "Forces all outbound sockets (port scanner, ping, SNMP, SSH) to traverse a specific physical interface, even if Android default route prefers another.",
                            color = colors.textSecondary,
                            fontSize = 11.sp
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        InterfaceRadioOption(
                            title = "System Default (Android OS Routing)",
                            subtitle = "Automatic selection governed by Android connectivity priorities",
                            selected = bindingMode == InterfaceBindingMode.SYSTEM_DEFAULT,
                            colors = colors,
                            onSelect = {
                                bindingMode = InterfaceBindingMode.SYSTEM_DEFAULT
                                routingProvider.updateConfig(currentConfig.copy(interfaceBindingMode = InterfaceBindingMode.SYSTEM_DEFAULT))
                            }
                        )

                        InterfaceRadioOption(
                            title = "Wi-Fi Only (TRANSPORT_WIFI)",
                            subtitle = "Pins probes strictly to the local WLAN subnet interface",
                            selected = bindingMode == InterfaceBindingMode.WIFI_ONLY,
                            colors = colors,
                            onSelect = {
                                bindingMode = InterfaceBindingMode.WIFI_ONLY
                                routingProvider.updateConfig(currentConfig.copy(interfaceBindingMode = InterfaceBindingMode.WIFI_ONLY))
                            }
                        )

                        InterfaceRadioOption(
                            title = "Ethernet Only (TRANSPORT_ETHERNET / USB)",
                            subtitle = "Direct OTG Gigabit adapter or docking station Ethernet link",
                            selected = bindingMode == InterfaceBindingMode.ETHERNET_ONLY,
                            colors = colors,
                            onSelect = {
                                bindingMode = InterfaceBindingMode.ETHERNET_ONLY
                                routingProvider.updateConfig(currentConfig.copy(interfaceBindingMode = InterfaceBindingMode.ETHERNET_ONLY))
                            }
                        )

                        InterfaceRadioOption(
                            title = "Cellular Only (TRANSPORT_CELLULAR)",
                            subtitle = "Force WAN traffic over 5G/LTE even while connected to Wi-Fi",
                            selected = bindingMode == InterfaceBindingMode.CELLULAR_ONLY,
                            colors = colors,
                            onSelect = {
                                bindingMode = InterfaceBindingMode.CELLULAR_ONLY
                                routingProvider.updateConfig(currentConfig.copy(interfaceBindingMode = InterfaceBindingMode.CELLULAR_ONLY))
                            }
                        )

                        InterfaceRadioOption(
                            title = "VPN Only (TRANSPORT_VPN)",
                            subtitle = "Route all diagnostic traffic strictly through active VPN tunnel",
                            selected = bindingMode == InterfaceBindingMode.VPN_ONLY,
                            colors = colors,
                            onSelect = {
                                bindingMode = InterfaceBindingMode.VPN_ONLY
                                routingProvider.updateConfig(currentConfig.copy(interfaceBindingMode = InterfaceBindingMode.VPN_ONLY))
                            }
                        )
                    }
                }
            }

            // Bastion Proxy Section
            item {
                Text(
                    text = "BASTION / EGRESS PROXY SETTINGS",
                    color = colors.accentCyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }

            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "Routes HTTP/REST, SIEM, and TCP socket requests through a remote jump-host or local SOCKS5 tunnel.",
                            color = colors.textSecondary,
                            fontSize = 11.sp
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        InterfaceRadioOption(
                            title = "Direct (No Proxy)",
                            subtitle = "Outbound connections connect straight to target hosts",
                            selected = proxyMode == ProxyMode.DIRECT,
                            colors = colors,
                            onSelect = {
                                proxyMode = ProxyMode.DIRECT
                                routingProvider.updateConfig(currentConfig.copy(proxyMode = ProxyMode.DIRECT))
                            }
                        )

                        InterfaceRadioOption(
                            title = "Active SSH Dynamic Port Forward (-D SOCKS5)",
                            subtitle = "Auto-binds to running SSH session SOCKS5 proxy in Active Sessions",
                            selected = proxyMode == ProxyMode.ACTIVE_SSH_SOCKS5,
                            colors = colors,
                            onSelect = {
                                proxyMode = ProxyMode.ACTIVE_SSH_SOCKS5
                                routingProvider.updateConfig(currentConfig.copy(proxyMode = ProxyMode.ACTIVE_SSH_SOCKS5))
                            }
                        )

                        InterfaceRadioOption(
                            title = "SOCKS5 Proxy (Manual Host & Port)",
                            subtitle = "Standard RFC 1928 SOCKS5 tunnel gateway",
                            selected = proxyMode == ProxyMode.SOCKS5,
                            colors = colors,
                            onSelect = {
                                proxyMode = ProxyMode.SOCKS5
                                routingProvider.updateConfig(currentConfig.copy(proxyMode = ProxyMode.SOCKS5))
                            }
                        )

                        InterfaceRadioOption(
                            title = "HTTP / HTTPS Proxy",
                            subtitle = "Forwarding web proxy with HTTP CONNECT tunneling",
                            selected = proxyMode == ProxyMode.HTTP_HTTPS,
                            colors = colors,
                            onSelect = {
                                proxyMode = ProxyMode.HTTP_HTTPS
                                routingProvider.updateConfig(currentConfig.copy(proxyMode = ProxyMode.HTTP_HTTPS))
                            }
                        )

                        if (proxyMode != ProxyMode.DIRECT) {
                            Spacer(modifier = Modifier.height(12.dp))

                            Row(modifier = Modifier.fillMaxWidth()) {
                                OutlinedTextField(
                                    value = proxyHost,
                                    onValueChange = {
                                        proxyHost = it
                                        routingProvider.updateConfig(currentConfig.copy(proxyHost = it))
                                    },
                                    label = { Text("Proxy Host", fontSize = 11.sp) },
                                    singleLine = true,
                                    modifier = Modifier.weight(2f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                OutlinedTextField(
                                    value = proxyPort,
                                    onValueChange = {
                                        proxyPort = it
                                        val portInt = it.toIntOrNull() ?: 1080
                                        routingProvider.updateConfig(currentConfig.copy(proxyPort = portInt))
                                    },
                                    label = { Text("Port", fontSize = 11.sp) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            OutlinedTextField(
                                value = bypassListStr,
                                onValueChange = {
                                    bypassListStr = it
                                    val list = it.split(",").map { p -> p.trim() }.filter { p -> p.isNotEmpty() }
                                    routingProvider.updateConfig(currentConfig.copy(bypassList = list))
                                },
                                label = { Text("Bypass / No-Proxy List (Comma-separated)", fontSize = 11.sp) },
                                maxLines = 2,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            // Test Egress Section
            item {
                Text(
                    text = "EGRESS ROUTING VERIFICATION",
                    color = colors.accentCyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }

            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "Sends a live probe through the bound interface and proxy to verify egress path and public IP.",
                            color = colors.textSecondary,
                            fontSize = 11.sp
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        GlassButton(
                            onClick = {
                                scope.launch {
                                    isTesting = true
                                    testResult = null
                                    testResult = routingProvider.testEgressRouting()
                                    isTesting = false
                                }
                            },
                            enabled = !isTesting,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (isTesting) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), color = colors.accentCyan)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("PROBING EGRESS ROUTE...", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            } else {
                                Icon(Icons.Default.Speed, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("TEST ROUTING & EGRESS IP", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        testResult?.let { res ->
                            Spacer(modifier = Modifier.height(14.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(colors.surfaceGlass, RoundedCornerShape(8.dp))
                                    .border(1.dp, if (res.success) colors.accentEmerald else colors.accentRed, RoundedCornerShape(8.dp))
                                    .padding(12.dp)
                            ) {
                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = if (res.success) Icons.Default.CheckCircle else Icons.Default.Error,
                                            contentDescription = null,
                                            tint = if (res.success) colors.accentEmerald else colors.accentRed,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (res.success) "ROUTING VERIFIED" else "ROUTING FAILED",
                                            color = if (res.success) colors.accentEmerald else colors.accentRed,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(6.dp))

                                    if (res.success) {
                                        Text("Public Egress IP: ${res.egressIp}", color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                                        Text("Round-Trip Time: ${res.rttMs} ms", color = colors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                        Text("Bound Interface: ${res.boundInterface}", color = colors.textSecondary, fontSize = 11.sp)
                                        res.proxyUsed?.let {
                                            Text("Proxy Used: $it", color = colors.textSecondary, fontSize = 11.sp)
                                        }
                                    } else {
                                        Text("Error: ${res.errorMessage}", color = colors.accentRed, fontSize = 11.sp)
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

@Composable
private fun InterfaceRadioOption(
    title: String,
    subtitle: String,
    selected: Boolean,
    colors: `in`.enterweb.slinger.core.designsystem.theme.SlingerGlassColors,
    onSelect: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(
            selected = selected,
            onClick = onSelect,
            colors = RadioButtonDefaults.colors(selectedColor = colors.accentCyan)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = colors.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = subtitle,
                color = colors.textSecondary,
                fontSize = 10.sp
            )
        }
    }
}
