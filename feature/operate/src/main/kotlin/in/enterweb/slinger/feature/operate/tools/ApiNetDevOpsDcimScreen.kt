package `in`.enterweb.slinger.feature.operate.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Http
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.core.network.iot.CoapMethod
import `in`.enterweb.slinger.feature.operate.OperateViewModel

@Composable
fun ApiNetDevOpsDcimScreen(
    modifier: Modifier = Modifier,
    viewModel: OperateViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val colors = LocalSlingerGlassColors.current

    // 0 = API & NetDevOps, 1 = NetBox & Git Vault, 2 = DCIM Scanner & ITSM
    var selectedTab by remember { mutableIntStateOf(0) }

    // Tab 0: API & NetDevOps Sub-mode (0 = HTTP/REST, 1 = WebSocket, 2 = MQTT, 3 = CoAP, 4 = NETCONF)
    var apiSubMode by remember { mutableIntStateOf(0) }
    var httpMethod by remember { mutableStateOf("GET") }
    var httpUrl by remember { mutableStateOf("https://httpbin.org/get") }
    var httpHeaders by remember { mutableStateOf("Accept: application/json") }
    var httpBody by remember { mutableStateOf("") }
    var wsUrl by remember { mutableStateOf("wss://echo.websocket.org") }
    var mqttBroker by remember { mutableStateOf("tcp://broker.hivemq.com:1883") }
    var mqttTopic by remember { mutableStateOf("slinger/telemetry/#") }
    var mqttPublishPayload by remember { mutableStateOf("{\"status\":\"operational\"}") }
    var coapHost by remember { mutableStateOf("coap.me") }
    var coapPort by remember { mutableStateOf("5683") }
    var coapPath by remember { mutableStateOf(".well-known/core") }
    var netconfHost by remember { mutableStateOf("10.0.0.1") }
    var netconfPort by remember { mutableStateOf("830") }
    var netconfUser by remember { mutableStateOf("admin") }
    var netconfPass by remember { mutableStateOf("") }
    var netconfRpc by remember { mutableStateOf("<get-config><source><running/></source></get-config>") }

    // Tab 1: NetBox & Git Vault
    var netboxUrl by remember { mutableStateOf("https://netbox.local") }
    var netboxToken by remember { mutableStateOf("") }
    var netboxQuery by remember { mutableStateOf("") }
    var gitRemoteUrl by remember { mutableStateOf("https://github.com/my-org/network-configs.git") }
    var gitUser by remember { mutableStateOf("") }
    var gitToken by remember { mutableStateOf("") }

    // Tab 2: DCIM & ITSM
    var barcodeRawInput by remember { mutableStateOf("AST-98214;SW-CORE-01;SN:FOC241908AB;RACK-A04-U12") }
    var itsmProvider by remember { mutableIntStateOf(0) } // 0 = PagerDuty, 1 = Jira SM, 2 = ServiceNow
    var itsmUrl by remember { mutableStateOf("https://my-domain.atlassian.net") }
    var itsmUser by remember { mutableStateOf("admin@enterweb.in") }
    var itsmToken by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceGlass.copy(alpha = 0.3f))
            .padding(16.dp)
    ) {
        // Top Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = "OPR-15, 16 & 17: NETDEVOPS, NETBOX, GIT & ITSM",
                    color = colors.accentCyan,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "REST/GraphQL/WS, MQTT/CoAP/NETCONF, NetBox IPAM, JGit & PagerDuty/Jira/ServiceNow",
                    color = colors.textSecondary,
                    fontSize = 11.sp
                )
            }
            NocStatusBadge(
                status = if (uiState.errorMessage != null) NocStatus.CRITICAL else if (uiState.httpWorkbenchResponse != null || uiState.netBoxDevices.isNotEmpty() || uiState.itsmIncidents.isNotEmpty()) NocStatus.HEALTHY else NocStatus.NEUTRAL,
                label = if (uiState.errorMessage != null) "ERROR" else uiState.lastOperationStatus
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Main Navigation Tabs
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val tabs = listOf(
                Triple(0, "API & NetDevOps", Icons.Default.Http),
                Triple(1, "NetBox & Git Vault", Icons.Default.Code),
                Triple(2, "DCIM & ITSM", Icons.Default.QrCodeScanner)
            )
            tabs.forEach { (idx, title, icon) ->
                OutlinedButton(
                    onClick = { selectedTab = idx },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (selectedTab == idx) colors.surfaceGlassElevated else colors.surfaceGlass,
                        contentColor = if (selectedTab == idx) colors.accentCyan else colors.textSecondary
                    )
                ) {
                    Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(title, fontSize = 10.sp, fontFamily = FontFamily.Monospace, maxLines = 1)
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Contextual Controls per Tab
        when (selectedTab) {
            0 -> {
                // API & NetDevOps Controls
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                        .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
                        .padding(10.dp)
                ) {
                    // Protocol selector
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("HTTP / REST", "WebSocket", "MQTT 3/5", "CoAP (UDP)", "NETCONF (SSH 830)").forEachIndexed { i, label ->
                            FilterChip(
                                selected = apiSubMode == i,
                                onClick = { apiSubMode = i },
                                label = { Text(label, fontSize = 10.sp, fontFamily = FontFamily.Monospace) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.surfaceGlass, selectedLabelColor = colors.accentCyan)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    when (apiSubMode) {
                        0 -> {
                            // HTTP Request Builder
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(
                                    value = httpMethod,
                                    onValueChange = { httpMethod = it.uppercase() },
                                    label = { Text("Method", fontSize = 10.sp) },
                                    modifier = Modifier.weight(0.7f),
                                    singleLine = true
                                )
                                OutlinedTextField(
                                    value = httpUrl,
                                    onValueChange = { httpUrl = it },
                                    label = { Text("URL / Endpoint", fontSize = 10.sp) },
                                    modifier = Modifier.weight(2.3f),
                                    singleLine = true
                                )
                                OutlinedButton(
                                    onClick = {
                                        val headersMap = httpHeaders.lines().mapNotNull { line ->
                                            val parts = line.split(":", limit = 2)
                                            if (parts.size == 2) parts[0].trim() to parts[1].trim() else null
                                        }.toMap()
                                        viewModel.executeHttpRequest(httpMethod, httpUrl.trim(), headersMap, httpBody.takeIf { it.isNotBlank() })
                                    },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan),
                                    modifier = Modifier.align(Alignment.CenterVertically)
                                ) {
                                    Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text("Send", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                }
                            }
                        }

                        1 -> {
                            // WebSocket Live Frame Stream
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(
                                    value = wsUrl,
                                    onValueChange = { wsUrl = it },
                                    label = { Text("WebSocket URL (ws:// or wss://)", fontSize = 10.sp) },
                                    modifier = Modifier.weight(2f),
                                    singleLine = true
                                )
                                OutlinedButton(
                                    onClick = { viewModel.connectWebSocket(wsUrl.trim()) },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan),
                                    modifier = Modifier.align(Alignment.CenterVertically)
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text("Connect", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                }
                            }
                        }

                        2 -> {
                            // MQTT Subscribe & Publish
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedTextField(
                                        value = mqttBroker,
                                        onValueChange = { mqttBroker = it },
                                        label = { Text("Broker (tcp:// or ssl://)", fontSize = 10.sp) },
                                        modifier = Modifier.weight(1.3f),
                                        singleLine = true
                                    )
                                    OutlinedTextField(
                                        value = mqttTopic,
                                        onValueChange = { mqttTopic = it },
                                        label = { Text("Topic / Wildcard (#)", fontSize = 10.sp) },
                                        modifier = Modifier.weight(1.1f),
                                        singleLine = true
                                    )
                                    OutlinedButton(
                                        onClick = { viewModel.subscribeMqtt(mqttBroker.trim(), mqttTopic.trim()) },
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan),
                                        modifier = Modifier.align(Alignment.CenterVertically)
                                    ) {
                                        Text("Sub", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedTextField(
                                        value = mqttPublishPayload,
                                        onValueChange = { mqttPublishPayload = it },
                                        label = { Text("Publish Payload", fontSize = 10.sp) },
                                        modifier = Modifier.weight(2f),
                                        singleLine = true
                                    )
                                    OutlinedButton(
                                        onClick = { viewModel.publishMqtt(mqttBroker.trim(), mqttTopic.trim().replace("#", "device1"), mqttPublishPayload.trim()) },
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentEmerald),
                                        modifier = Modifier.align(Alignment.CenterVertically)
                                    ) {
                                        Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(12.dp))
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text("Pub", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                    }
                                }
                            }
                        }

                        3 -> {
                            // CoAP RFC 7252
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(
                                    value = coapHost,
                                    onValueChange = { coapHost = it },
                                    label = { Text("CoAP Host", fontSize = 10.sp) },
                                    modifier = Modifier.weight(1.2f),
                                    singleLine = true
                                )
                                OutlinedTextField(
                                    value = coapPort,
                                    onValueChange = { coapPort = it },
                                    label = { Text("Port", fontSize = 10.sp) },
                                    modifier = Modifier.weight(0.6f),
                                    singleLine = true
                                )
                                OutlinedTextField(
                                    value = coapPath,
                                    onValueChange = { coapPath = it },
                                    label = { Text("Resource Path", fontSize = 10.sp) },
                                    modifier = Modifier.weight(1.2f),
                                    singleLine = true
                                )
                                OutlinedButton(
                                    onClick = {
                                        val port = coapPort.toIntOrNull() ?: 5683
                                        viewModel.executeCoap(coapHost.trim(), port, CoapMethod.GET, coapPath.trim())
                                    },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan),
                                    modifier = Modifier.align(Alignment.CenterVertically)
                                ) {
                                    Text("CoAP GET", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                }
                            }
                        }

                        4 -> {
                            // NETCONF SSH 830
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedTextField(
                                        value = netconfHost,
                                        onValueChange = { netconfHost = it },
                                        label = { Text("Host", fontSize = 10.sp) },
                                        modifier = Modifier.weight(1.2f),
                                        singleLine = true
                                    )
                                    OutlinedTextField(
                                        value = netconfPort,
                                        onValueChange = { netconfPort = it },
                                        label = { Text("Port", fontSize = 10.sp) },
                                        modifier = Modifier.weight(0.6f),
                                        singleLine = true
                                    )
                                    OutlinedTextField(
                                        value = netconfUser,
                                        onValueChange = { netconfUser = it },
                                        label = { Text("User", fontSize = 10.sp) },
                                        modifier = Modifier.weight(0.9f),
                                        singleLine = true
                                    )
                                    OutlinedTextField(
                                        value = netconfPass,
                                        onValueChange = { netconfPass = it },
                                        label = { Text("Password", fontSize = 10.sp) },
                                        modifier = Modifier.weight(1f),
                                        singleLine = true,
                                        visualTransformation = PasswordVisualTransformation()
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedTextField(
                                        value = netconfRpc,
                                        onValueChange = { netconfRpc = it },
                                        label = { Text("NETCONF XML RPC", fontSize = 10.sp) },
                                        modifier = Modifier.weight(2f),
                                        singleLine = true
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            val port = netconfPort.toIntOrNull() ?: 830
                                            viewModel.executeNetconf(netconfHost.trim(), port, netconfUser.trim(), netconfPass, netconfRpc.trim())
                                        },
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan),
                                        modifier = Modifier.align(Alignment.CenterVertically)
                                    ) {
                                        Text("Send RPC", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                // NetBox & Git Vault Controls
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                        .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
                        .padding(10.dp)
                ) {
                    Text(
                        text = "NETBOX / NAUTOBOT REST API & JGIT CONFIG REPOSITORY",
                        color = colors.accentCyan,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = netboxUrl,
                            onValueChange = { netboxUrl = it },
                            label = { Text("NetBox URL", fontSize = 10.sp) },
                            modifier = Modifier.weight(1.3f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = netboxToken,
                            onValueChange = { netboxToken = it },
                            label = { Text("API Token", fontSize = 10.sp) },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation()
                        )
                        OutlinedTextField(
                            value = netboxQuery,
                            onValueChange = { netboxQuery = it },
                            label = { Text("Search Filter", fontSize = 10.sp) },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = { viewModel.fetchNetBoxDevices(netboxUrl.trim(), netboxToken.trim(), netboxQuery.trim()) },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Devices", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        }
                        OutlinedButton(
                            onClick = { viewModel.fetchNetBoxIpAddresses(netboxUrl.trim(), netboxToken.trim(), netboxQuery.trim()) },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("IP Addresses", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        }
                        OutlinedButton(
                            onClick = { viewModel.fetchNetBoxPrefixes(netboxUrl.trim(), netboxToken.trim()) },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Prefixes", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        }
                        OutlinedButton(
                            onClick = { viewModel.cloneOrPullGitRepo(gitRemoteUrl.trim(), gitUser.trim(), gitToken.trim()) },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentEmerald),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(12.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("Sync Git", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }

            2 -> {
                // DCIM Scanner & ITSM Controls
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                        .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
                        .padding(10.dp)
                ) {
                    Text(
                        text = "DCIM BARCODE / NFC TAG PARSER & ITSM INCIDENTS",
                        color = colors.accentCyan,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = barcodeRawInput,
                            onValueChange = { barcodeRawInput = it },
                            label = { Text("Barcode / QR Raw Payload (or scan)", fontSize = 10.sp) },
                            modifier = Modifier.weight(2f),
                            singleLine = true
                        )
                        OutlinedButton(
                            onClick = { viewModel.processScannedBarcode(barcodeRawInput.trim()) },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan),
                            modifier = Modifier.align(Alignment.CenterVertically)
                        ) {
                            Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("Parse Tag", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // ITSM Provider Selector & Fetch
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        listOf("PagerDuty", "Jira SM", "ServiceNow").forEachIndexed { i, label ->
                            FilterChip(
                                selected = itsmProvider == i,
                                onClick = { itsmProvider = i },
                                label = { Text(label, fontSize = 10.sp, fontFamily = FontFamily.Monospace) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.surfaceGlass, selectedLabelColor = colors.accentCyan)
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        OutlinedButton(
                            onClick = {
                                when (itsmProvider) {
                                    0 -> viewModel.fetchPagerDutyIncidents(itsmToken.trim())
                                    1 -> viewModel.fetchJiraIncidents(itsmUrl.trim(), itsmUser.trim(), itsmToken.trim())
                                    2 -> viewModel.fetchServiceNowIncidents(itsmUrl.trim(), itsmUser.trim(), itsmToken.trim())
                                }
                            },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan)
                        ) {
                            Icon(Icons.Default.Notifications, contentDescription = null, modifier = Modifier.size(12.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("Poll Incidents", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Results Viewport Box
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(colors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
                .padding(12.dp)
        ) {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (uiState.errorMessage != null) {
                    Text(
                        text = "[!] ${uiState.errorMessage}",
                        color = colors.accentRed,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }

                when (selectedTab) {
                    0 -> {
                        // API & NetDevOps Viewport
                        when (apiSubMode) {
                            0 -> {
                                val resp = uiState.httpWorkbenchResponse
                                Text(text = "--- HTTP / REST WORKBENCH RESPONSE ---", color = colors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.height(4.dp))
                                if (resp != null) {
                                    Text(text = "Status: ${resp.statusCode} | Latency: ${resp.latencyMs} ms | Size: ${resp.body.length} bytes", color = if (resp.isSuccess) colors.accentEmerald else colors.accentRed, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                    Text(text = "TLS Version: ${resp.tlsVersion ?: "none"} | Cipher: ${resp.cipherSuite ?: "none"}", color = colors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(text = "Headers:\n" + resp.headers.entries.joinToString("\n") { "${it.key}: ${it.value}" }, color = colors.textSecondary, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(text = "Body:\n${resp.body}", color = colors.textPrimary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                } else {
                                    Text(text = "[*] Enter URL, select method, and tap Send to dispatch an HTTP/REST, RESTCONF, or GraphQL query.", color = colors.textSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                }
                            }

                            1 -> {
                                Text(text = "--- WEBSOCKET LIVE FRAME LOG (${uiState.webSocketFrames.size}) ---", color = colors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.height(4.dp))
                                if (uiState.webSocketFrames.isEmpty()) {
                                    Text(text = "[*] Connect to a WebSocket endpoint to view live incoming text and binary frames.", color = colors.textSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                } else {
                                    uiState.webSocketFrames.forEach { frame ->
                                        Text(text = "[${frame.timestampMs}] ${if (frame.isIncoming) "<-" else "->"} ${frame.text}", color = if (frame.isIncoming) colors.accentEmerald else colors.accentCyan, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                    }
                                }
                            }

                            2 -> {
                                Text(text = "--- MQTT STREAM MESSAGES (${uiState.mqttMessages.size}) ---", color = colors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.height(4.dp))
                                if (uiState.mqttMessages.isEmpty()) {
                                    Text(text = "[*] Subscribe to an MQTT topic with wildcards (#) to stream IoT telemetry on Android 14–17.", color = colors.textSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                } else {
                                    uiState.mqttMessages.forEach { msg ->
                                        Text(text = "[${msg.topic}] QoS:${msg.qos}\n  ${msg.payload}", color = colors.textPrimary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                    }
                                }
                            }

                            3 -> {
                                val coap = uiState.coapResponse
                                Text(text = "--- CoAP (RFC 7252 UDP 5683) RESPONSE ---", color = colors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.height(4.dp))
                                if (coap != null) {
                                    Text(text = "Code: ${coap.responseCode} | Message ID: ${coap.messageId} | Latency: ${coap.latencyMs} ms", color = if (coap.isSuccess) colors.accentEmerald else colors.accentAmber, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(text = "Payload:\n${coap.payload}", color = colors.textPrimary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                } else {
                                    Text(text = "[*] Dispatch binary UDP CoAP requests to IoT gateways (.well-known/core discovery).", color = colors.textSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                }
                            }

                            4 -> {
                                Text(text = "--- NETCONF SSH SUBSYSTEM 830 XML REPLY ---", color = colors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.height(4.dp))
                                if (uiState.netconfOutput.isNotBlank()) {
                                    Text(text = uiState.netconfOutput, color = colors.textPrimary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                } else {
                                    Text(text = "[*] Query router running configurations and interface state via NETCONF over SSH port 830.", color = colors.textSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                }
                            }
                        }
                    }

                    1 -> {
                        // NetBox & Git Vault Viewport
                        Text(text = "--- NETBOX DCIM & IPAM ASSETS (${uiState.netBoxDevices.size}) ---", color = colors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(4.dp))
                        if (uiState.netBoxDevices.isNotEmpty()) {
                            uiState.netBoxDevices.forEach { dev ->
                                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).background(colors.surfaceGlass.copy(alpha = 0.5f), RoundedCornerShape(4.dp)).padding(8.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(text = "${dev.name} [${dev.deviceType}]", color = colors.textPrimary, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                                            Text(text = "IP: ${dev.primaryIp} | Site: ${dev.siteName} | Rack: ${dev.rackName.ifEmpty { "unracked" }} | Status: ${dev.status}", color = colors.accentEmerald, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            OutlinedButton(onClick = { viewModel.connectSsh(dev.primaryIp.substringBefore("/")) }) {
                                                Text("SSH", fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (uiState.netBoxIpAddresses.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(text = "--- IP ADDRESSES (${uiState.netBoxIpAddresses.size}) ---", color = colors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                            uiState.netBoxIpAddresses.forEach { ip ->
                                Text(text = "• ${ip.address} - Status: ${ip.status} [Device: ${ip.assignedDevice ?: "none"}]", color = colors.textPrimary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            }
                        }

                        val git = uiState.gitStatus
                        if (git != null) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(text = "--- JGIT ENCRYPTED CONFIG VAULT ---", color = colors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                            Text(text = "Branch: ${git.currentBranch} | Status: ${if (git.isClean) "Clean" else "Modified"}", color = colors.accentEmerald, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            if (git.modified.isNotEmpty()) {
                                Text(text = "Modified files: " + git.modified.joinToString(", "), color = colors.accentAmber, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            }
                            if (git.untracked.isNotEmpty()) {
                                Text(text = "Untracked files: " + git.untracked.joinToString(", "), color = colors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }

                    2 -> {
                        // DCIM & ITSM Viewport
                        val asset = uiState.scannedAssetPayload
                        if (asset != null) {
                            Text(text = "--- SCANNED DCIM ASSET TAG ---", color = colors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(4.dp))
                            Column(modifier = Modifier.fillMaxWidth().background(colors.surfaceGlass.copy(alpha = 0.5f), RoundedCornerShape(4.dp)).padding(8.dp)) {
                                Text(text = "Type        : ${asset.type}", color = colors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                                Text(text = "Identifier  : ${asset.detectedIdentifier}", color = colors.textPrimary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                Text(text = "Raw Value   : ${asset.rawValue}", color = colors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(onClick = { viewModel.fetchNetBoxDevices(netboxUrl, netboxToken, asset.detectedIdentifier) }) {
                                        Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(12.dp))
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text("Lookup in NetBox", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                    }
                                    OutlinedButton(onClick = { viewModel.saveInventoryDevice(name = asset.detectedIdentifier, hostOrIp = asset.detectedIdentifier, notes = "Scanned Asset: ${asset.rawValue}") }) {
                                        Text("Save to Inventory", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                        }

                        Text(text = "--- ACTIVE ITSM INCIDENTS (${uiState.itsmIncidents.size}) ---", color = colors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(4.dp))
                        if (uiState.itsmIncidents.isEmpty()) {
                            Text(text = "[*] Authenticate with PagerDuty, Jira Service Management, or ServiceNow to poll active alerts and acknowledge them with one tap.", color = colors.textSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        } else {
                            uiState.itsmIncidents.forEach { inc ->
                                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).background(colors.surfaceGlass.copy(alpha = 0.5f), RoundedCornerShape(4.dp)).padding(8.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(text = "[${inc.incidentId}] ${inc.title}", color = colors.textPrimary, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                                            Text(text = "Platform: ${inc.servicePlatform} | Severity: ${inc.severity} (${inc.urgency}) | Status: ${inc.status}", color = if (inc.status.contains("acknowledged", ignoreCase = true)) colors.accentEmerald else colors.accentRed, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                        }
                                        if (!inc.status.contains("acknowledged", ignoreCase = true)) {
                                            OutlinedButton(
                                                onClick = { viewModel.ackPagerDutyIncident(inc.incidentId, itsmToken.trim(), itsmUser.trim()) },
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentEmerald)
                                            ) {
                                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(12.dp))
                                                Spacer(modifier = Modifier.width(3.dp))
                                                Text("Ack", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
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
