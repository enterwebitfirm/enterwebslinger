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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.feature.operate.OperateViewModel

@Composable
fun BmcHypervisorsContainersScreen(
    modifier: Modifier = Modifier,
    viewModel: OperateViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val colors = LocalSlingerGlassColors.current

    // 0 = Redfish & IPMI, 1 = Hypervisors & UC, 2 = Docker & K8s, 3 = Cloud Quick-Ops, 4 = Database Quick-Admin
    var selectedTab by remember { mutableIntStateOf(0) }

    // Common Target Connection parameters
    var hostInput by remember { mutableStateOf("127.0.0.1") }
    var portInput by remember { mutableStateOf("443") }
    var userInput by remember { mutableStateOf("root") }
    var passInput by remember { mutableStateOf("") }
    var passVisible by remember { mutableStateOf(false) }

    // Hypervisor Specific
    var hypervisorMode by remember { mutableIntStateOf(0) } // 0 = Proxmox, 1 = VMware ESXi, 2 = Cisco UC
    var nodeNameInput by remember { mutableStateOf("pve") }

    // Containers & K8s Specific
    var containerSubTab by remember { mutableIntStateOf(0) } // 0 = Docker, 1 = Kubernetes
    var dockerTls by remember { mutableStateOf(false) }
    var selectedContainerId by remember { mutableStateOf("") }
    var k8sNamespaceInput by remember { mutableStateOf("default") }
    var k8sTokenInput by remember { mutableStateOf("") }

    // Cloud Specific
    var cloudProvider by remember { mutableIntStateOf(0) } // 0 = AWS, 1 = Azure, 2 = Cloudflare
    var awsRegionInput by remember { mutableStateOf("us-east-1") }
    var awsKeyInput by remember { mutableStateOf("") }
    var awsSecretInput by remember { mutableStateOf("") }
    var azureTenantInput by remember { mutableStateOf("") }
    var azureSubInput by remember { mutableStateOf("") }
    var azureClientInput by remember { mutableStateOf("") }
    var azureSecretInput by remember { mutableStateOf("") }
    var cloudflareTokenInput by remember { mutableStateOf("") }

    // Database Specific
    var dbEngine by remember { mutableIntStateOf(0) } // 0 = PostgreSQL, 1 = MySQL, 2 = Redis
    var dbNameInput by remember { mutableStateOf("postgres") }
    var dbQueryInput by remember { mutableStateOf("SELECT * FROM pg_stat_activity LIMIT 10;") }
    var redisCommandInput by remember { mutableStateOf("INFO") }
    var redisArgInput by remember { mutableStateOf("server") }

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
                    text = "OPR-12, 13 & 14: BMC, CONTAINERS, CLOUD & DATABASES",
                    color = colors.accentCyan,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "Redfish/IPMI, Proxmox/ESXi, Docker, K8s, AWS/Azure & Postgres/MySQL/Redis",
                    color = colors.textSecondary,
                    fontSize = 11.sp
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { viewModel.refresh() }) {
                    Icon(imageVector = Icons.Default.Refresh, contentDescription = "Refresh", tint = colors.accentCyan)
                }
                NocStatusBadge(
                    status = if (uiState.errorMessage != null) NocStatus.CRITICAL else if (uiState.redfishThermals != null || uiState.dockerContainers.isNotEmpty() || uiState.kubePods.isNotEmpty() || uiState.dbQueryResult != null) NocStatus.HEALTHY else NocStatus.NEUTRAL,
                    label = if (uiState.errorMessage != null) "ERROR" else uiState.lastOperationStatus
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Navigation Tabs (5 tabs, scrollable if narrow)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val tabs = listOf(
                Triple(0, "BMC / IPMI", Icons.Default.Router),
                Triple(1, "Hypervisors", Icons.Default.Cloud),
                Triple(2, "Docker & K8s", Icons.Default.DeveloperBoard),
                Triple(3, "Cloud Ops", Icons.Default.Cloud),
                Triple(4, "Database Admin", Icons.Default.Storage)
            )
            tabs.forEach { (idx, title, icon) ->
                OutlinedButton(
                    onClick = {
                        selectedTab = idx
                        portInput = when (idx) {
                            0 -> "443"
                            1 -> if (hypervisorMode == 0) "8006" else if (hypervisorMode == 1) "443" else "8443"
                            2 -> if (containerSubTab == 0) "2375" else "6443"
                            3 -> "443"
                            4 -> if (dbEngine == 0) "5432" else if (dbEngine == 1) "3306" else "6379"
                            else -> "443"
                        }
                    },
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

        // Connection Card (Contextual per tab)
        if (selectedTab != 3) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
                    .padding(10.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = hostInput,
                        onValueChange = { hostInput = it },
                        label = { Text("Target Host / IP", fontSize = 10.sp) },
                        modifier = Modifier.weight(1.3f),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary,
                            focusedBorderColor = colors.accentCyan,
                            unfocusedBorderColor = colors.borderHairline
                        )
                    )

                    OutlinedTextField(
                        value = portInput,
                        onValueChange = { portInput = it },
                        label = { Text("Port", fontSize = 10.sp) },
                        modifier = Modifier.weight(0.7f),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary,
                            focusedBorderColor = colors.accentCyan,
                            unfocusedBorderColor = colors.borderHairline
                        )
                    )

                    if (selectedTab != 2) {
                        OutlinedTextField(
                            value = userInput,
                            onValueChange = { userInput = it },
                            label = { Text("User", fontSize = 10.sp) },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = colors.textPrimary,
                                unfocusedTextColor = colors.textPrimary,
                                focusedBorderColor = colors.accentCyan,
                                unfocusedBorderColor = colors.borderHairline
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (selectedTab != 2 || (containerSubTab == 0 && dockerTls)) {
                        OutlinedTextField(
                            value = passInput,
                            onValueChange = { passInput = it },
                            label = { Text(if (selectedTab == 1 && hypervisorMode == 0) "Password / Token" else "Password / Auth", fontSize = 10.sp) },
                            modifier = Modifier.weight(1.2f),
                            singleLine = true,
                            visualTransformation = if (passVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { passVisible = !passVisible }) {
                                    Icon(
                                        imageVector = if (passVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                        contentDescription = "Toggle password",
                                        tint = colors.textSecondary
                                    )
                                }
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = colors.textPrimary,
                                unfocusedTextColor = colors.textPrimary,
                                focusedBorderColor = colors.accentCyan,
                                unfocusedBorderColor = colors.borderHairline
                            )
                        )
                    }

                    if (selectedTab == 4 && dbEngine != 2) {
                        OutlinedTextField(
                            value = dbNameInput,
                            onValueChange = { dbNameInput = it },
                            label = { Text("Database", fontSize = 10.sp) },
                            modifier = Modifier.weight(0.9f),
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = colors.textPrimary,
                                unfocusedTextColor = colors.textPrimary,
                                focusedBorderColor = colors.accentCyan,
                                unfocusedBorderColor = colors.borderHairline
                            )
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            val port = portInput.toIntOrNull() ?: 443
                            when (selectedTab) {
                                0 -> viewModel.queryRedfishThermals(hostInput.trim(), port, userInput.trim(), passInput)
                                1 -> {
                                    when (hypervisorMode) {
                                        0 -> viewModel.queryProxmoxVms(hostInput.trim(), port, nodeNameInput.trim(), passInput)
                                        1 -> viewModel.queryVmwareVms(hostInput.trim(), port, passInput)
                                        2 -> viewModel.queryCucmStatus(hostInput.trim(), port, userInput.trim(), passInput)
                                    }
                                }
                                2 -> {
                                    if (containerSubTab == 0) {
                                        viewModel.fetchDockerContainers(hostInput.trim(), port)
                                    } else {
                                        val protocol = if (port == 443 || port == 6443) "https" else "http"
                                        val serverUrl = "$protocol://${hostInput.trim()}:$port"
                                        viewModel.fetchKubePods(serverUrl, k8sTokenInput.takeIf { it.isNotBlank() }, k8sNamespaceInput.trim())
                                    }
                                }
                                4 -> {
                                    when (dbEngine) {
                                        0 -> viewModel.executePostgreSqlQuery(hostInput.trim(), port, userInput.trim(), passInput, dbNameInput.trim(), dbQueryInput.trim())
                                        1 -> viewModel.executeMySqlQuery(hostInput.trim(), port, userInput.trim(), passInput, dbNameInput.trim(), dbQueryInput.trim())
                                        2 -> viewModel.executeRedisCommand(hostInput.trim(), port, passInput.takeIf { it.isNotBlank() }, redisCommandInput.trim(), redisArgInput.trim())
                                    }
                                }
                            }
                        },
                        modifier = Modifier.align(Alignment.CenterVertically),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = when (selectedTab) {
                                0 -> "Query BMC"
                                1 -> "Query VMs"
                                2 -> if (containerSubTab == 0) "List Docker" else "List Pods"
                                4 -> "Exec Query"
                                else -> "Execute"
                            },
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Action Toolbar per Tab
        when (selectedTab) {
            0 -> {
                // BMC Quick Actions
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = { viewModel.queryIpmiChassisStatus(hostInput.trim(), 623) },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("IPMI (UDP 623)", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    }

                    OutlinedButton(
                        onClick = {
                            val port = portInput.toIntOrNull() ?: 443
                            viewModel.setBmcPxeBoot(hostInput.trim(), port, userInput.trim(), passInput)
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentAmber),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(12.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("Arm PXE Boot", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    }

                    OutlinedButton(
                        onClick = {
                            val port = portInput.toIntOrNull() ?: 443
                            viewModel.controlBmcPower(hostInput.trim(), port, userInput.trim(), passInput, "GracefulRestart")
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentRed),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(12.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("Reboot BMC", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }

            1 -> {
                // Hypervisors & UC sub-selector
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = hypervisorMode == 0,
                        onClick = {
                            hypervisorMode = 0
                            portInput = "8006"
                        },
                        label = { Text("Proxmox VE", fontSize = 10.sp, fontFamily = FontFamily.Monospace) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.surfaceGlassElevated, selectedLabelColor = colors.accentCyan)
                    )
                    FilterChip(
                        selected = hypervisorMode == 1,
                        onClick = {
                            hypervisorMode = 1
                            portInput = "443"
                        },
                        label = { Text("VMware ESXi", fontSize = 10.sp, fontFamily = FontFamily.Monospace) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.surfaceGlassElevated, selectedLabelColor = colors.accentCyan)
                    )
                    FilterChip(
                        selected = hypervisorMode == 2,
                        onClick = {
                            hypervisorMode = 2
                            portInput = "8443"
                        },
                        label = { Text("Cisco UC (AXL)", fontSize = 10.sp, fontFamily = FontFamily.Monospace) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.surfaceGlassElevated, selectedLabelColor = colors.accentCyan)
                    )
                }
            }

            2 -> {
                // Docker & K8s sub-selector
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilterChip(
                            selected = containerSubTab == 0,
                            onClick = {
                                containerSubTab = 0
                                portInput = "2375"
                            },
                            label = { Text("Docker Engine REST", fontSize = 10.sp, fontFamily = FontFamily.Monospace) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.surfaceGlassElevated, selectedLabelColor = colors.accentCyan)
                        )
                        FilterChip(
                            selected = containerSubTab == 1,
                            onClick = {
                                containerSubTab = 1
                                portInput = "6443"
                            },
                            label = { Text("Kubernetes API", fontSize = 10.sp, fontFamily = FontFamily.Monospace) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.surfaceGlassElevated, selectedLabelColor = colors.accentCyan)
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        if (containerSubTab == 0) {
                            Text("TLS/mTLS", fontSize = 10.sp, color = colors.textSecondary)
                            Switch(
                                checked = dockerTls,
                                onCheckedChange = { dockerTls = it },
                                modifier = Modifier.size(24.dp),
                                colors = SwitchDefaults.colors(checkedThumbColor = colors.accentCyan)
                            )
                        }
                    }

                    if (containerSubTab == 1) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = k8sNamespaceInput,
                                onValueChange = { k8sNamespaceInput = it },
                                label = { Text("Namespace", fontSize = 10.sp) },
                                modifier = Modifier.weight(0.8f),
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = k8sTokenInput,
                                onValueChange = { k8sTokenInput = it },
                                label = { Text("Bearer Token (optional)", fontSize = 10.sp) },
                                modifier = Modifier.weight(1.2f),
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation()
                            )
                            val port = portInput.toIntOrNull() ?: 6443
                            val protocol = if (port == 443 || port == 6443) "https" else "http"
                            val serverUrl = "$protocol://${hostInput.trim()}:$port"
                            OutlinedButton(
                                onClick = { viewModel.fetchKubeNodes(serverUrl, k8sTokenInput.takeIf { it.isNotBlank() }) },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan)
                            ) {
                                Text("Nodes", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            }
                            OutlinedButton(
                                onClick = { viewModel.fetchKubeNamespaces(serverUrl, k8sTokenInput.takeIf { it.isNotBlank() }) },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan)
                            ) {
                                Text("Namespaces", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                }
            }

            3 -> {
                // Cloud Provider Selector & Inputs
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                        .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
                        .padding(10.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = cloudProvider == 0,
                            onClick = { cloudProvider = 0 },
                            label = { Text("AWS (SigV4)", fontSize = 10.sp, fontFamily = FontFamily.Monospace) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.surfaceGlass, selectedLabelColor = colors.accentCyan)
                        )
                        FilterChip(
                            selected = cloudProvider == 1,
                            onClick = { cloudProvider = 1 },
                            label = { Text("Azure / Entra ID", fontSize = 10.sp, fontFamily = FontFamily.Monospace) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.surfaceGlass, selectedLabelColor = colors.accentCyan)
                        )
                        FilterChip(
                            selected = cloudProvider == 2,
                            onClick = { cloudProvider = 2 },
                            label = { Text("Cloudflare", fontSize = 10.sp, fontFamily = FontFamily.Monospace) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.surfaceGlass, selectedLabelColor = colors.accentCyan)
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    when (cloudProvider) {
                        0 -> {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(
                                    value = awsRegionInput,
                                    onValueChange = { awsRegionInput = it },
                                    label = { Text("Region", fontSize = 10.sp) },
                                    modifier = Modifier.weight(0.8f),
                                    singleLine = true
                                )
                                OutlinedTextField(
                                    value = awsKeyInput,
                                    onValueChange = { awsKeyInput = it },
                                    label = { Text("Access Key ID", fontSize = 10.sp) },
                                    modifier = Modifier.weight(1.2f),
                                    singleLine = true
                                )
                                OutlinedTextField(
                                    value = awsSecretInput,
                                    onValueChange = { awsSecretInput = it },
                                    label = { Text("Secret Key", fontSize = 10.sp) },
                                    modifier = Modifier.weight(1.2f),
                                    singleLine = true,
                                    visualTransformation = PasswordVisualTransformation()
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedButton(
                                onClick = { viewModel.queryAwsEc2(awsKeyInput.trim(), awsSecretInput.trim(), awsRegionInput.trim()) },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan)
                            ) {
                                Text("Poll EC2 Status (SigV4)", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            }
                        }

                        1 -> {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(
                                    value = azureSubInput,
                                    onValueChange = { azureSubInput = it },
                                    label = { Text("Subscription ID", fontSize = 10.sp) },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true
                                )
                                OutlinedTextField(
                                    value = azureTenantInput,
                                    onValueChange = { azureTenantInput = it },
                                    label = { Text("Tenant ID", fontSize = 10.sp) },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(
                                    value = azureClientInput,
                                    onValueChange = { azureClientInput = it },
                                    label = { Text("Client ID", fontSize = 10.sp) },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true
                                )
                                OutlinedTextField(
                                    value = azureSecretInput,
                                    onValueChange = { azureSecretInput = it },
                                    label = { Text("Client Secret", fontSize = 10.sp) },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true,
                                    visualTransformation = PasswordVisualTransformation()
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedButton(
                                onClick = { viewModel.queryAzureVms(azureTenantInput.trim(), azureClientInput.trim(), azureSecretInput.trim(), azureSubInput.trim()) },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan)
                            ) {
                                Text("Poll Azure VMs (OAuth2)", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            }
                        }

                        2 -> {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(
                                    value = cloudflareTokenInput,
                                    onValueChange = { cloudflareTokenInput = it },
                                    label = { Text("Cloudflare API Bearer Token", fontSize = 10.sp) },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true,
                                    visualTransformation = PasswordVisualTransformation()
                                )
                                OutlinedButton(
                                    onClick = { viewModel.queryCloudflareZones(cloudflareTokenInput.trim()) },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan),
                                    modifier = Modifier.align(Alignment.CenterVertically)
                                ) {
                                    Text("Poll Zones", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                }
                            }
                        }
                    }
                }
            }

            4 -> {
                // Database Engine Selector & Read-Only Gate
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = dbEngine == 0,
                                onClick = {
                                    dbEngine = 0
                                    portInput = "5432"
                                    dbQueryInput = "SELECT * FROM pg_stat_activity LIMIT 10;"
                                },
                                label = { Text("PostgreSQL", fontSize = 10.sp, fontFamily = FontFamily.Monospace) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.surfaceGlassElevated, selectedLabelColor = colors.accentCyan)
                            )
                            FilterChip(
                                selected = dbEngine == 1,
                                onClick = {
                                    dbEngine = 1
                                    portInput = "3306"
                                    dbQueryInput = "SHOW PROCESSLIST;"
                                },
                                label = { Text("MySQL / MariaDB", fontSize = 10.sp, fontFamily = FontFamily.Monospace) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.surfaceGlassElevated, selectedLabelColor = colors.accentCyan)
                            )
                            FilterChip(
                                selected = dbEngine == 2,
                                onClick = {
                                    dbEngine = 2
                                    portInput = "6379"
                                },
                                label = { Text("Redis RESP", fontSize = 10.sp, fontFamily = FontFamily.Monospace) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.surfaceGlassElevated, selectedLabelColor = colors.accentCyan)
                            )
                        }

                        // Read-Only Toggle
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (uiState.isDbReadOnlyMode) Icons.Default.Lock else Icons.Default.LockOpen,
                                contentDescription = null,
                                tint = if (uiState.isDbReadOnlyMode) colors.accentEmerald else colors.accentAmber,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (uiState.isDbReadOnlyMode) "READ-ONLY" else "MUTATE ACTIVE",
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace,
                                color = if (uiState.isDbReadOnlyMode) colors.accentEmerald else colors.accentAmber
                            )
                            Switch(
                                checked = uiState.isDbReadOnlyMode,
                                onCheckedChange = { viewModel.setDbReadOnlyMode(it) },
                                modifier = Modifier.size(24.dp).padding(start = 4.dp),
                                colors = SwitchDefaults.colors(checkedThumbColor = colors.accentEmerald, checkedTrackColor = colors.accentEmerald.copy(alpha = 0.3f))
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    if (dbEngine == 2) {
                        // Redis Command Input
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = redisCommandInput,
                                onValueChange = { redisCommandInput = it },
                                label = { Text("RESP Command (INFO, CLIENT LIST, SCAN, GET)", fontSize = 10.sp) },
                                modifier = Modifier.weight(1.2f),
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = redisArgInput,
                                onValueChange = { redisArgInput = it },
                                label = { Text("Args", fontSize = 10.sp) },
                                modifier = Modifier.weight(1f),
                                singleLine = true
                            )
                        }
                    } else {
                        // SQL Query Text Field
                        OutlinedTextField(
                            value = dbQueryInput,
                            onValueChange = { dbQueryInput = it },
                            label = { Text("SQL Statement (Read-Only enforced by default)", fontSize = 10.sp) },
                            modifier = Modifier.fillMaxWidth(),
                            maxLines = 3,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = colors.textPrimary,
                                unfocusedTextColor = colors.textPrimary,
                                focusedBorderColor = colors.accentCyan,
                                unfocusedBorderColor = colors.borderHairline
                            )
                        )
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
                        // Redfish & IPMI BMC
                        val therm = uiState.redfishThermals
                        if (therm != null) {
                            Text(
                                text = "--- REDFISH CHASSIS THERMALS & POWER ---",
                                color = colors.accentCyan,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(text = "Model: ${therm.serverName} | Health: ${therm.health} | Power: ${therm.powerState}", color = colors.textPrimary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            Text(text = "CPU Temperature : ${therm.cpuTempCelsius}°C (Threshold: 85°C)", color = if (therm.cpuTempCelsius > 75) colors.accentRed else colors.accentEmerald, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            Text(text = "Fan Speed       : ${therm.fanRpm} RPM", color = colors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            Text(text = "Power Draw      : ${therm.powerConsumptionWatts} Watts", color = colors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        }

                        val ipmi = uiState.ipmiStatus
                        if (ipmi != null) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "--- IPMI V2.0 RMCP+ (UDP 623) CHASSIS STATUS ---",
                                color = colors.accentCyan,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(text = "Power State : ${if (ipmi.isPowerOn) "ON" else "OFF"}", color = if (ipmi.isPowerOn) colors.accentEmerald else colors.accentRed, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            Text(text = "Fault Flags : Overload=${ipmi.isOverload} | ChassisFault=${ipmi.isFault}", color = colors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            Text(text = "Last Event  : ${ipmi.lastPowerEvent}", color = colors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        }

                        if (therm == null && ipmi == null) {
                            Text(
                                text = "[*] Query BMC via Redfish HTTPS (443) or IPMI RMCP+ (UDP 623) to view hardware thermals, power draw, and arm one-time PXE boots.",
                                color = colors.textSecondary,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }

                    1 -> {
                        // Hypervisors & Cisco UC
                        if (hypervisorMode == 2) {
                            val cucm = uiState.cucmStatus
                            Text(text = "--- CISCO UNIFIED COMMUNICATIONS MANAGER (AXL SOAP) ---", color = colors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(4.dp))
                            if (cucm == null || !cucm.isConfigured) {
                                Text(text = "[*] CUCM AXL endpoint unconfigured. Provide CUCM Publisher FQDN/IP and AXL credentials above to poll phone registrations.", color = colors.textSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            } else {
                                Text(text = "Cluster Version       : ${cucm.clusterVersion}", color = colors.textPrimary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                Text(text = "Registered IP Phones  : ${cucm.registeredPhones}", color = colors.accentEmerald, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                Text(text = "Active SIP Trunks     : ${cucm.activeSipTrunks}", color = colors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                Text(text = "DSP Resource Usage    : ${cucm.dspUtilizationPercent}%", color = if (cucm.dspUtilizationPercent > 80) colors.accentRed else colors.accentCyan, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            }
                        } else {
                            Text(text = "--- HYPERVISOR VIRTUAL MACHINES (${uiState.hypervisorVms.size}) ---", color = colors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(6.dp))
                            if (uiState.hypervisorVms.isEmpty()) {
                                Text(text = "[*] Connect to Proxmox VE or VMware ESXi to list VMs, monitor CPU/RAM, and trigger Biometric-gated power actions.", color = colors.textSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            } else {
                                uiState.hypervisorVms.forEach { vm ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).background(colors.surfaceGlass.copy(alpha = 0.5f), RoundedCornerShape(4.dp)).padding(horizontal = 8.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(text = "[${vm.vmId}] ${vm.name} (${vm.hypervisorType})", color = colors.textPrimary, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                                            Text(text = "Status: ${vm.status} | CPU: ${String.format(java.util.Locale.US, "%.1f", vm.cpuUsagePercent * 100)}% | RAM: ${vm.memoryBytes / (1024 * 1024)} MB", color = if (vm.status.equals("running", ignoreCase = true)) colors.accentEmerald else colors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                        }
                                        if (hypervisorMode == 0) {
                                            val port = portInput.toIntOrNull() ?: 8006
                                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                OutlinedButton(onClick = { viewModel.controlProxmoxVm(hostInput.trim(), port, nodeNameInput.trim(), vm.vmId, false, if (vm.status == "running") "stop" else "start", passInput) }) {
                                                    Text(if (vm.status == "running") "Stop" else "Start", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    2 -> {
                        // Docker & K8s Results
                        if (containerSubTab == 0) {
                            Text(text = "--- DOCKER CONTAINERS (${uiState.dockerContainers.size}) ---", color = colors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(6.dp))
                            if (uiState.dockerContainers.isEmpty()) {
                                Text(text = "[*] Query Docker Engine REST API on TCP 2375 (or 2376 TLS) to list containers, view multiplexed logs, and execute Biometric-gated power actions.", color = colors.textSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            } else {
                                uiState.dockerContainers.forEach { c ->
                                    val isRunning = c.state.equals("running", ignoreCase = true)
                                    val port = portInput.toIntOrNull() ?: 2375
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).background(colors.surfaceGlass.copy(alpha = 0.5f), RoundedCornerShape(4.dp)).padding(8.dp)
                                    ) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(text = "${c.name} [${c.id.take(12)}]", color = colors.textPrimary, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                                                Text(text = "Image: ${c.image} | State: ${c.state} (${c.status})", color = if (isRunning) colors.accentEmerald else colors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                OutlinedButton(
                                                    onClick = {
                                                        selectedContainerId = c.id
                                                        viewModel.fetchDockerContainerLogs(hostInput.trim(), port, c.id, 50, dockerTls)
                                                    },
                                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan)
                                                ) {
                                                    Icon(Icons.Default.Terminal, contentDescription = null, modifier = Modifier.size(12.dp))
                                                    Spacer(modifier = Modifier.width(3.dp))
                                                    Text("Logs", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                                }
                                                OutlinedButton(
                                                    onClick = {
                                                        viewModel.controlDockerContainer(hostInput.trim(), port, c.id, c.name, if (isRunning) "stop" else "start")
                                                    },
                                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = if (isRunning) colors.accentRed else colors.accentEmerald)
                                                ) {
                                                    Text(if (isRunning) "Stop" else "Start", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                                }
                                            }
                                        }
                                    }
                                }

                                if (uiState.dockerContainerLogs.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(text = "--- DEMULTIPLEXED CONTAINER LOGS [${selectedContainerId.take(12)}] ---", color = colors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(text = uiState.dockerContainerLogs, color = colors.textPrimary, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                                }
                            }
                        } else {
                            // Kubernetes View
                            Text(text = "--- KUBERNETES PODS (${uiState.kubePods.size}) ---", color = colors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(6.dp))
                            if (uiState.kubePods.isEmpty()) {
                                Text(text = "[*] Query Kubernetes API (/api/v1/pods). Use Namespaces or Nodes buttons to explore the cluster.", color = colors.textSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            } else {
                                val port = portInput.toIntOrNull() ?: 6443
                                val protocol = if (port == 443 || port == 6443) "https" else "http"
                                val serverUrl = "$protocol://${hostInput.trim()}:$port"
                                uiState.kubePods.forEach { pod ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp).background(colors.surfaceGlass.copy(alpha = 0.5f), RoundedCornerShape(4.dp)).padding(8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(text = "${pod.namespace}/${pod.name}", color = colors.textPrimary, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                                            Text(text = "Phase: ${pod.phase} | IP: ${pod.podIp} | Node: ${pod.nodeName} | Restarts: ${pod.restarts}", color = if (pod.phase == "Running") colors.accentEmerald else colors.accentAmber, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                        }
                                        OutlinedButton(
                                            onClick = { viewModel.fetchKubePodLogs(serverUrl, k8sTokenInput.takeIf { it.isNotBlank() }, pod.namespace, pod.name) },
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan)
                                        ) {
                                            Text("Logs", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                        }
                                    }
                                }
                            }

                            if (uiState.kubePodLogs.isNotBlank()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(text = "--- LIVE POD LOG STREAM ---", color = colors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(text = uiState.kubePodLogs, color = colors.textPrimary, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                            }

                            if (uiState.kubeNodes.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(text = "--- CLUSTER NODES (${uiState.kubeNodes.size}) ---", color = colors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                                uiState.kubeNodes.forEach { node ->
                                    Text(text = "• ${node.name} [${node.status}] | Version: ${node.version} | Roles: ${node.roles} | CIDR: ${node.internalIp}", color = colors.textPrimary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                }
                            }
                        }
                    }

                    3 -> {
                        // Cloud Quick-Ops Results
                        Text(text = "--- CLOUD RESOURCES (${uiState.cloudResources.size}) ---", color = colors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(6.dp))
                        if (uiState.cloudResources.isEmpty()) {
                            Text(text = "[*] Authenticate with AWS (SigV4), Azure (OAuth2 service principal), or Cloudflare (API Token) to view live instances, VMs, and zones.", color = colors.textSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        } else {
                            uiState.cloudResources.forEach { res ->
                                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp).background(colors.surfaceGlass.copy(alpha = 0.5f), RoundedCornerShape(4.dp)).padding(8.dp)) {
                                    Text(text = "[${res.provider}] ${res.name} (${res.id})", color = colors.textPrimary, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                                    Text(text = "Type: ${res.type} | Status: ${res.status} | Details: ${res.details}", color = if (res.status.contains("running", ignoreCase = true) || res.status.contains("active", ignoreCase = true) || res.status.contains("Succeeded", ignoreCase = true)) colors.accentEmerald else colors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                }
                            }
                        }
                    }

                    4 -> {
                        // Database Quick-Admin Results
                        if (dbEngine == 2) {
                            Text(text = "--- REDIS RESP PROTOCOL CONSOLE ---", color = colors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(4.dp))
                            val redis = uiState.redisResult
                            val dbRes = uiState.dbQueryResult
                            if (dbRes != null) {
                                Text(text = "Rows: ${dbRes.rows.size} (${dbRes.executionTimeMs} ms)", color = colors.accentCyan, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                dbRes.rows.forEach { r ->
                                    Text(text = r.joinToString(" | "), color = colors.textPrimary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                }
                            } else if (redis != null) {
                                Text(text = redis.output, color = colors.textPrimary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            } else {
                                Text(text = "[*] Execute Redis RESP commands against target host (INFO, CLIENT LIST, SLOWLOG GET, SCAN, GET).", color = colors.textSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            }
                        } else {
                            val res = uiState.dbQueryResult
                            if (res != null) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column {
                                        Text(text = "--- QUERY RESULT: ${res.rows.size} ROWS (${res.executionTimeMs} ms) ---", color = colors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                                        Text(text = "Status: ${if (res.isSuccess) "Completed" else (res.errorMessage ?: "Failed")}", color = colors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        OutlinedButton(
                                            onClick = { viewModel.exportDatabaseCsv() },
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan)
                                        ) {
                                            Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(12.dp))
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text("CSV", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                        }
                                        OutlinedButton(
                                            onClick = { viewModel.exportDatabaseJson() },
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan)
                                        ) {
                                            Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(12.dp))
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text("JSON", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))

                                // Render Tabular Result
                                if (res.columns.isNotEmpty()) {
                                    Column(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                                        // Header Row
                                        Row(modifier = Modifier.background(colors.surfaceGlass).padding(vertical = 4.dp, horizontal = 6.dp)) {
                                            res.columns.forEach { col ->
                                                Text(text = col.padEnd(20), color = colors.accentCyan, fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                        // Data Rows
                                        res.rows.forEach { row ->
                                            Row(modifier = Modifier.padding(vertical = 2.dp, horizontal = 6.dp)) {
                                                row.forEach { cell ->
                                                    Text(text = cell.padEnd(20), color = colors.textPrimary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                Text(text = "[*] Execute SQL statement across PostgreSQL v3 wire protocol or MySQL handshake. Read-Only Query Mode is active by default to protect production databases.", color = colors.textSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                }
            }
        }
    }
}
