package `in`.enterweb.slinger.feature.operate.tools

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
import `in`.enterweb.slinger.core.designsystem.components.SecureScreenEffect
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.feature.operate.OperateViewModel
import `in`.enterweb.slinger.feature.operate.engine.AdObjectCategory

@Composable
fun ActiveDirectorySuiteScreen(
    modifier: Modifier = Modifier,
    viewModel: OperateViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val colors = LocalSlingerGlassColors.current
    val context = LocalContext.current

    SecureScreenEffect()

    var hostInput by remember { mutableStateOf("") }
    var portInput by remember { mutableStateOf("636") }
    var useSsl by remember { mutableStateOf(true) }
    var useStartTls by remember { mutableStateOf(false) }
    var bindDnInput by remember { mutableStateOf("") }
    var bindPassInput by remember { mutableStateOf("") }
    var bindPassVisible by remember { mutableStateOf(false) }
    var baseDnInput by remember { mutableStateOf("") }
    var searchCategory by remember { mutableStateOf(AdObjectCategory.USER) }
    var searchQuery by remember { mutableStateOf("*") }

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Domain & FSMO, 1 = Object Browser, 2 = LDIF Export
    var showPasswordResetDialog by remember { mutableStateOf<Pair<String, String>?>(null) } // userDn to sam
    var newPasswordInput by remember { mutableStateOf("") }
    var newPasswordVisible by remember { mutableStateOf(false) }
    var ldifExportText by remember { mutableStateOf<String?>(null) }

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
                    text = "OPR-09: ACTIVE DIRECTORY (AD DS) SUITE",
                    color = colors.accentCyan,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "LDAPS (636)/StartTLS, FSMO Roles, Paged Search, Unlock, Password Reset & LAPS",
                    color = colors.textSecondary,
                    fontSize = 11.sp
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { viewModel.refresh() }) {
                    Icon(imageVector = Icons.Default.Refresh, contentDescription = "Refresh", tint = colors.accentCyan)
                }
                NocStatusBadge(
                    status = if (uiState.errorMessage != null) NocStatus.CRITICAL else if (uiState.adDomainInfo != null) NocStatus.HEALTHY else NocStatus.NEUTRAL,
                    label = if (uiState.adDomainInfo != null) "CONNECTED" else "IDLE"
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Connection Settings Card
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
                    label = { Text("Domain Controller (DC IP/FQDN)", fontSize = 10.sp) },
                    modifier = Modifier.weight(1.4f),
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
                    modifier = Modifier.weight(0.6f),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        focusedBorderColor = colors.accentCyan,
                        unfocusedBorderColor = colors.borderHairline
                    )
                )

                // Quick Port Selector Button
                var portMenuExpanded by remember { mutableStateOf(false) }
                Box(modifier = Modifier.align(Alignment.CenterVertically)) {
                    OutlinedButton(
                        onClick = { portMenuExpanded = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan)
                    ) {
                        Text(if (useSsl) "SSL/TLS" else if (useStartTls) "StartTLS" else "Plain", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    }
                    DropdownMenu(expanded = portMenuExpanded, onDismissRequest = { portMenuExpanded = false }) {
                        DropdownMenuItem(
                            text = { Text("636 - LDAPS (SSL/TLS)", fontFamily = FontFamily.Monospace, fontSize = 11.sp) },
                            onClick = { portInput = "636"; useSsl = true; useStartTls = false; portMenuExpanded = false }
                        )
                        DropdownMenuItem(
                            text = { Text("389 - LDAP + StartTLS", fontFamily = FontFamily.Monospace, fontSize = 11.sp) },
                            onClick = { portInput = "389"; useSsl = false; useStartTls = true; portMenuExpanded = false }
                        )
                        DropdownMenuItem(
                            text = { Text("3269 - Global Catalog (SSL)", fontFamily = FontFamily.Monospace, fontSize = 11.sp) },
                            onClick = { portInput = "3269"; useSsl = true; useStartTls = false; portMenuExpanded = false }
                        )
                        DropdownMenuItem(
                            text = { Text("3268 - Global Catalog (Plain)", fontFamily = FontFamily.Monospace, fontSize = 11.sp) },
                            onClick = { portInput = "3268"; useSsl = false; useStartTls = false; portMenuExpanded = false }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = bindDnInput,
                    onValueChange = { bindDnInput = it },
                    label = { Text("Bind DN / admin@corp.domain", fontSize = 10.sp) },
                    modifier = Modifier.weight(1.2f),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        focusedBorderColor = colors.accentCyan,
                        unfocusedBorderColor = colors.borderHairline
                    )
                )

                OutlinedTextField(
                    value = bindPassInput,
                    onValueChange = { bindPassInput = it },
                    label = { Text("Bind Password", fontSize = 10.sp) },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    visualTransformation = if (bindPassVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { bindPassVisible = !bindPassVisible }) {
                            Icon(
                                imageVector = if (bindPassVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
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

            Spacer(modifier = Modifier.height(6.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = baseDnInput,
                    onValueChange = { baseDnInput = it },
                    label = { Text("Search Base DN (e.g. DC=corp,DC=enterweb,DC=in)", fontSize = 10.sp) },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        focusedBorderColor = colors.accentCyan,
                        unfocusedBorderColor = colors.borderHairline
                    )
                )

                OutlinedButton(
                    onClick = {
                        val port = portInput.toIntOrNull() ?: 636
                        viewModel.discoverAdDomain(
                            host = hostInput.trim(),
                            port = port,
                            bindDn = bindDnInput.trim(),
                            bindPass = bindPassInput,
                            useSsl = useSsl,
                            useStartTls = useStartTls
                        )
                    },
                    modifier = Modifier.align(Alignment.CenterVertically),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan)
                ) {
                    Icon(Icons.Default.AccountTree, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Discover Domain", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Tabs
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val tabs = listOf(
                Triple(0, "Domain & FSMO", Icons.Default.Security),
                Triple(1, "Object Browser", Icons.Default.Search),
                Triple(2, "LDIF Export", Icons.Default.Share)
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

        // Tab Content Box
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
                        // Tab 0: Domain & FSMO Role Holders
                        val domain = uiState.adDomainInfo
                        if (domain != null) {
                            Text(
                                text = "--- ROOTDSE & DOMAIN DISCOVERY ---",
                                color = colors.accentCyan,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Default Naming Context : ${domain.defaultNamingContext}",
                                color = colors.textPrimary,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = "Forest Functional Level: ${domain.forestFunctionalLevel}",
                                color = colors.textSecondary,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = "Domain Functional Level: ${domain.domainFunctionalLevel}",
                                color = colors.textSecondary,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = "DC Hostname: ${domain.dcServerName}",
                                color = colors.textSecondary,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )

                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "--- FSMO ROLE HOLDERS (fSMORoleOwner) ---",
                                color = colors.accentEmerald,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))

                            val fsmoRoles = listOf(
                                "Schema Master" to domain.fsmoRoles.schemaMaster,
                                "Domain Naming Master" to domain.fsmoRoles.domainNamingMaster,
                                "PDC Emulator" to domain.fsmoRoles.pdcEmulator,
                                "RID Master" to domain.fsmoRoles.ridMaster,
                                "Infrastructure Master" to domain.fsmoRoles.infrastructureMaster
                            )

                            fsmoRoles.forEach { (role, holder) ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 2.dp)
                                        .background(colors.surfaceGlass.copy(alpha = 0.4f), RoundedCornerShape(4.dp))
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(role, color = colors.accentCyan, fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                                    Text(holder.substringBefore(','), color = colors.textPrimary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                }
                            }

                            if (uiState.adOus.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "--- ORGANIZATIONAL UNITS (${uiState.adOus.size}) ---",
                                    color = colors.accentCyan,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                                uiState.adOus.forEach { ou ->
                                    Text(
                                        text = "[OU] ${ou.name} (${ou.distinguishedName})",
                                        color = colors.textSecondary,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = "[*] Enter Domain Controller IP / FQDN and Bind credentials above, then tap 'Discover Domain' to auto-detect RootDSE, Forest/Domain functional levels, and all 5 FSMO Role Holders.",
                                color = colors.textSecondary,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }

                    1 -> {
                        // Tab 1: Paged Object Browser & Write Actions
                        Column(modifier = Modifier.fillMaxWidth()) {
                            // Category Filter Chips
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    AdObjectCategory.USER to "Users",
                                    AdObjectCategory.GROUP to "Groups",
                                    AdObjectCategory.COMPUTER to "Computers",
                                    AdObjectCategory.ORGANIZATIONAL_UNIT to "OUs"
                                ).forEach { (cat, label) ->
                                    FilterChip(
                                        selected = searchCategory == cat,
                                        onClick = { searchCategory = cat },
                                        label = { Text(label, fontSize = 10.sp, fontFamily = FontFamily.Monospace) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = colors.surfaceGlassElevated,
                                            selectedLabelColor = colors.accentCyan
                                        )
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    label = { Text("Filter (e.g. jdoe, admin, *)", fontSize = 10.sp) },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = colors.textPrimary,
                                        unfocusedTextColor = colors.textPrimary,
                                        focusedBorderColor = colors.accentCyan,
                                        unfocusedBorderColor = colors.borderHairline
                                    )
                                )

                                OutlinedButton(
                                    onClick = {
                                        val port = portInput.toIntOrNull() ?: 636
                                        val base = baseDnInput.ifBlank { uiState.adDomainInfo?.defaultNamingContext ?: "" }
                                        viewModel.searchAdPaged(
                                            host = hostInput.trim(),
                                            port = port,
                                            bindDn = bindDnInput.trim(),
                                            bindPass = bindPassInput,
                                            baseDn = base,
                                            category = searchCategory,
                                            query = searchQuery.trim(),
                                            useSsl = useSsl,
                                            useStartTls = useStartTls
                                        )
                                    },
                                    modifier = Modifier.align(Alignment.CenterVertically),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan)
                                ) {
                                    Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Search", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Text(
                                text = "--- SEARCH RESULTS (${uiState.adPagedObjects.size} OBJECTS) ---",
                                color = colors.accentCyan,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )

                            if (uiState.adPagedObjects.isEmpty()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "[*] No objects loaded. Execute paginated search across users, groups, or computers.",
                                    color = colors.textSecondary,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            } else {
                                uiState.adPagedObjects.forEach { obj ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp)
                                            .background(colors.surfaceGlass.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                                            .padding(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    imageVector = when (obj.category) {
                                                        AdObjectCategory.USER -> Icons.Default.Person
                                                        AdObjectCategory.GROUP -> Icons.Default.Group
                                                        AdObjectCategory.COMPUTER -> Icons.Default.Computer
                                                        else -> Icons.Default.AccountTree
                                                    },
                                                    contentDescription = null,
                                                    tint = colors.accentCyan,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = obj.displayName ?: obj.name,
                                                    color = colors.textPrimary,
                                                    fontSize = 11.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }

                                            NocStatusBadge(
                                                status = if (obj.isLocked) NocStatus.CRITICAL else if (obj.isEnabled) NocStatus.HEALTHY else NocStatus.WARNING,
                                                label = if (obj.isLocked) "LOCKED" else if (obj.isEnabled) "ACTIVE" else "DISABLED"
                                            )
                                        }

                                        Text(
                                            text = obj.distinguishedName,
                                            color = colors.textSecondary,
                                            fontSize = 9.sp,
                                            fontFamily = FontFamily.Monospace
                                        )

                                        if (obj.userAccountControl > 0) {
                                            Text(
                                                text = "UAC: 0x${obj.userAccountControl.toString(16).uppercase()} | " +
                                                    (if (obj.isEnabled) "ENABLED " else "DISABLED ") +
                                                    (if (obj.isLocked) "LOCKOUT " else "") +
                                                    obj.uacFlags.joinToString(", "),
                                                color = colors.textSecondary,
                                                fontSize = 9.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }

                                        // Biometric-Gated Write Action Buttons
                                        if (obj.category == AdObjectCategory.USER) {
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                if (obj.isLocked) {
                                                    OutlinedButton(
                                                        onClick = {
                                                            val port = portInput.toIntOrNull() ?: 636
                                                            viewModel.unlockAdAccount(
                                                                host = hostInput.trim(),
                                                                port = port,
                                                                bindDn = bindDnInput.trim(),
                                                                bindPass = bindPassInput,
                                                                userDn = obj.distinguishedName,
                                                                sam = obj.name,
                                                                useSsl = useSsl
                                                            )
                                                        },
                                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentEmerald)
                                                    ) {
                                                        Icon(Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(12.dp))
                                                        Spacer(modifier = Modifier.width(3.dp))
                                                        Text("Unlock", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                                    }
                                                }

                                                OutlinedButton(
                                                    onClick = {
                                                        val port = portInput.toIntOrNull() ?: 636
                                                        viewModel.toggleAdAccountEnabled(
                                                            host = hostInput.trim(),
                                                            port = port,
                                                            bindDn = bindDnInput.trim(),
                                                            bindPass = bindPassInput,
                                                            userDn = obj.distinguishedName,
                                                            sam = obj.name,
                                                            enabled = !obj.isEnabled,
                                                            useSsl = useSsl
                                                        )
                                                    },
                                                    colors = ButtonDefaults.outlinedButtonColors(
                                                        contentColor = if (obj.isEnabled) colors.accentAmber else colors.accentEmerald
                                                    )
                                                ) {
                                                    Text(if (obj.isEnabled) "Disable" else "Enable", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                                }

                                                OutlinedButton(
                                                    onClick = {
                                                        showPasswordResetDialog = (obj.distinguishedName to obj.name)
                                                        newPasswordInput = ""
                                                    },
                                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan)
                                                ) {
                                                    Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(12.dp))
                                                    Spacer(modifier = Modifier.width(3.dp))
                                                    Text("Reset Pass", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                                }
                                            }
                                        }

                                        // LAPS / BitLocker Section
                                        if (obj.lapsPassword != null || obj.bitLockerKey != null) {
                                            Spacer(modifier = Modifier.height(4.dp))
                                            val lapsKey = "laps_${obj.distinguishedName}"
                                            val bitlockerKey = "bitlocker_${obj.distinguishedName}"
                                            val isLapsRevealed = uiState.revealedSecrets.containsKey(lapsKey)
                                            val isBitLockerRevealed = uiState.revealedSecrets.containsKey(bitlockerKey)

                                            if (obj.lapsPassword != null) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = "LAPS AdmPwd: ${if (isLapsRevealed) obj.lapsPassword else "••••••••••••••••"}",
                                                        color = colors.accentCyan,
                                                        fontSize = 10.sp,
                                                        fontFamily = FontFamily.Monospace
                                                    )
                                                    IconButton(
                                                        onClick = {
                                                            if (!isLapsRevealed) {
                                                                viewModel.revealSecret(lapsKey, obj.lapsPassword)
                                                            } else {
                                                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                                clipboard.setPrimaryClip(ClipData.newPlainText("LAPS Password", obj.lapsPassword))
                                                                Toast.makeText(context, "LAPS copied (clearing in 30s)", Toast.LENGTH_SHORT).show()
                                                            }
                                                        },
                                                        modifier = Modifier.size(24.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = if (!isLapsRevealed) Icons.Default.Visibility else Icons.Default.ContentCopy,
                                                            contentDescription = "Reveal/Copy LAPS",
                                                            tint = colors.accentCyan,
                                                            modifier = Modifier.size(14.dp)
                                                        )
                                                    }
                                                }
                                            }

                                            if (obj.bitLockerKey != null) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = "BitLocker Key: ${if (isBitLockerRevealed) obj.bitLockerKey else "••••••••••••••••"}",
                                                        color = colors.accentAmber,
                                                        fontSize = 10.sp,
                                                        fontFamily = FontFamily.Monospace
                                                    )
                                                    IconButton(
                                                        onClick = {
                                                            if (!isBitLockerRevealed) {
                                                                viewModel.revealSecret(bitlockerKey, obj.bitLockerKey)
                                                            } else {
                                                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                                clipboard.setPrimaryClip(ClipData.newPlainText("BitLocker Key", obj.bitLockerKey))
                                                                Toast.makeText(context, "BitLocker key copied", Toast.LENGTH_SHORT).show()
                                                            }
                                                        },
                                                        modifier = Modifier.size(24.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = if (!isBitLockerRevealed) Icons.Default.Visibility else Icons.Default.ContentCopy,
                                                            contentDescription = "Reveal/Copy BitLocker",
                                                            tint = colors.accentAmber,
                                                            modifier = Modifier.size(14.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    2 -> {
                        // Tab 2: LDIF Export View
                        Text(
                            text = "--- UNIVERSAL REPORT & LDIF EXPORTER ---",
                            color = colors.accentCyan,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Exports all retrieved Active Directory objects to standard RFC 2849 LDIF format.",
                            color = colors.textSecondary,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedButton(
                            onClick = {
                                ldifExportText = viewModel.exportAdLdif()
                            },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentEmerald)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Generate LDIF Export", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        }

                        val ldif = ldifExportText
                        if (ldif != null) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("RFC 2849 LDIF Preview:", color = colors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                IconButton(
                                    onClick = {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        clipboard.setPrimaryClip(ClipData.newPlainText("LDIF Export", ldif))
                                        Toast.makeText(context, "LDIF copied to clipboard", Toast.LENGTH_SHORT).show()
                                    }
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy LDIF", tint = colors.accentCyan)
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(colors.surfaceGlass, RoundedCornerShape(4.dp))
                                    .border(1.dp, colors.borderHairline, RoundedCornerShape(4.dp))
                                    .padding(8.dp)
                            ) {
                                Text(
                                    text = ldif.ifBlank { "# No objects to export. Perform search first." },
                                    color = colors.textPrimary,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Biometric Password Reset Dialog
    val resetTarget = showPasswordResetDialog
    if (resetTarget != null) {
        val (userDn, sam) = resetTarget
        AlertDialog(
            onDismissRequest = { showPasswordResetDialog = null },
            title = {
                Text(
                    text = "Reset Password: $sam",
                    color = colors.accentCyan,
                    fontSize = 14.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column {
                    Text(
                        text = "Target DN: $userDn",
                        color = colors.textSecondary,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Encodes password via UTF-16LE unicodePwd over encrypted LDAPS/StartTLS session and requires Biometric sign-off.",
                        color = colors.textSecondary,
                        fontSize = 10.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = newPasswordInput,
                        onValueChange = { newPasswordInput = it },
                        label = { Text("New Password", fontSize = 10.sp) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        visualTransformation = if (newPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { newPasswordVisible = !newPasswordVisible }) {
                                Icon(
                                    imageVector = if (newPasswordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                    contentDescription = "Toggle password visibility",
                                    tint = colors.textSecondary
                                )
                            }
                        }
                    )
                }
            },
            confirmButton = {
                OutlinedButton(
                    onClick = {
                        val port = portInput.toIntOrNull() ?: 636
                        viewModel.resetAdPassword(
                            host = hostInput.trim(),
                            port = port,
                            bindDn = bindDnInput.trim(),
                            bindPass = bindPassInput,
                            userDn = userDn,
                            sam = sam,
                            newPass = newPasswordInput,
                            useSsl = useSsl
                        )
                        showPasswordResetDialog = null
                    },
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = colors.accentEmerald.copy(alpha = 0.2f),
                        contentColor = colors.accentEmerald
                    )
                ) {
                    Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Reset (Biometric Gate)", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPasswordResetDialog = null }) {
                    Text("Cancel", fontFamily = FontFamily.Monospace)
                }
            }
        )
    }
}
