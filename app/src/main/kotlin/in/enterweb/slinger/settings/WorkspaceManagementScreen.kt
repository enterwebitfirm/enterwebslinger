package `in`.enterweb.slinger.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.enterweb.slinger.core.data.local.WorkspaceEntity
import `in`.enterweb.slinger.core.data.workspace.WorkspaceItemCounts
import `in`.enterweb.slinger.core.data.workspace.WorkspaceManager
import `in`.enterweb.slinger.core.designsystem.components.GlassButton
import `in`.enterweb.slinger.core.designsystem.components.GlassCard
import `in`.enterweb.slinger.core.designsystem.components.GlassTopAppBar
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import kotlinx.coroutines.launch

@Composable
fun WorkspaceManagementScreen(
    workspaceManager: WorkspaceManager,
    onNavigateBack: () -> Unit
) {
    val colors = LocalSlingerGlassColors.current
    val scope = rememberCoroutineScope()
    val workspaces by workspaceManager.workspaces.collectAsState()
    val activeWorkspace by workspaceManager.activeWorkspace.collectAsState()

    var showCreateDialog by remember { mutableStateOf(false) }
    var workspaceToDelete by remember { mutableStateOf<WorkspaceEntity?>(null) }
    val itemCountsMap = remember { mutableStateMapOf<String, WorkspaceItemCounts>() }

    LaunchedEffect(workspaces) {
        workspaces.forEach { ws ->
            itemCountsMap[ws.id] = workspaceManager.getItemCounts(ws.id)
        }
    }

    Scaffold(
        topBar = {
            GlassTopAppBar(
                title = "CLIENT WORKSPACES (MSP)",
                subtitle = "Multi-site isolation for hosts, vaults & watchers",
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = colors.accentCyan
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showCreateDialog = true }) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Add Workspace",
                            tint = colors.accentCyan
                        )
                    }
                }
            )
        },
        containerColor = Color.Transparent
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(colors.backgroundStart, colors.backgroundEnd)
                    )
                )
                .padding(16.dp)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(workspaces) { ws ->
                    val isActive = ws.id == activeWorkspace.id
                    val counts = itemCountsMap[ws.id] ?: WorkspaceItemCounts()
                    val dotColor = Color(ws.colorHex)

                    GlassCard(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .background(dotColor)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = ws.name,
                                                color = colors.textPrimary,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Box(
                                                modifier = Modifier
                                                    .background(colors.surfaceGlass, RoundedCornerShape(4.dp))
                                                    .border(1.dp, colors.borderHairline, RoundedCornerShape(4.dp))
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = ws.clientCode,
                                                    color = colors.accentCyan,
                                                    fontSize = 9.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                        if (!ws.subnetHint.isNullOrBlank()) {
                                            Text(
                                                text = "Subnet: ${ws.subnetHint}",
                                                color = colors.textSecondary,
                                                fontSize = 11.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }
                                    }
                                }

                                if (isActive) {
                                    Box(
                                        modifier = Modifier
                                            .background(colors.accentEmerald.copy(alpha = 0.15f), RoundedCornerShape(6.dp))
                                            .border(1.dp, colors.accentEmerald, RoundedCornerShape(6.dp))
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = "ACTIVE",
                                            color = colors.accentEmerald,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }
                            }

                            if (ws.notes.isNotBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = ws.notes,
                                    color = colors.textSecondary,
                                    fontSize = 12.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            // Scoped Item Counts Row
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(colors.surfaceGlass, RoundedCornerShape(8.dp))
                                    .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
                                    .padding(vertical = 8.dp, horizontal = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                CountBadge(label = "Hosts", count = counts.hostsCount, colors = colors)
                                CountBadge(label = "Vault", count = counts.credentialsCount, colors = colors)
                                CountBadge(label = "Watchers", count = counts.watchersCount, colors = colors)
                                CountBadge(label = "Runbooks", count = counts.runbooksCount, colors = colors)
                                CountBadge(label = "Speed", count = counts.speedTestsCount, colors = colors)
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            // Action buttons
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (!isActive) {
                                    GlassButton(
                                        onClick = { workspaceManager.setActiveWorkspace(ws.id) },
                                        modifier = Modifier.padding(end = 8.dp)
                                    ) {
                                        Text("SWITCH TO SITE", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }

                                if (!ws.isDefault) {
                                    IconButton(
                                        onClick = { workspaceToDelete = ws }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = "Delete Workspace",
                                            tint = colors.accentRed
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

    // Delete Confirmation Dialog
    workspaceToDelete?.let { ws ->
        AlertDialog(
            onDismissRequest = { workspaceToDelete = null },
            title = {
                Text(
                    text = "DELETE CLIENT WORKSPACE?",
                    color = colors.accentRed,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "Deleting '${ws.name}' (${ws.clientCode}) will permanently wipe all scoped saved hosts, vault credentials, uptime watchers, and runbooks belonging to this site. This action cannot be undone.",
                    color = colors.textPrimary,
                    fontSize = 12.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            workspaceManager.deleteWorkspace(ws.id)
                            workspaceToDelete = null
                        }
                    }
                ) {
                    Text("PERMANENTLY DELETE", color = colors.accentRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { workspaceToDelete = null }) {
                    Text("CANCEL", color = colors.textSecondary)
                }
            },
            containerColor = colors.surfaceGlassElevated
        )
    }

    // Create Workspace Dialog
    if (showCreateDialog) {
        var newName by remember { mutableStateOf("") }
        var newCode by remember { mutableStateOf("") }
        var newSubnet by remember { mutableStateOf("") }
        var newNotes by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = {
                Text(
                    text = "NEW CLIENT WORKSPACE",
                    color = colors.accentCyan,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("Client / Site Name", fontSize = 12.sp) },
                        placeholder = { Text("e.g. Acme Corp Dallas", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newCode,
                        onValueChange = { newCode = it.take(8).uppercase() },
                        label = { Text("Client Code (Max 8 chars)", fontSize = 12.sp) },
                        placeholder = { Text("ACME-DAL", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newSubnet,
                        onValueChange = { newSubnet = it },
                        label = { Text("Subnet Hint (Optional)", fontSize = 12.sp) },
                        placeholder = { Text("10.20.0.0/24", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newNotes,
                        onValueChange = { newNotes = it },
                        label = { Text("Notes", fontSize = 12.sp) },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (newName.isNotBlank() && newCode.isNotBlank()) {
                            scope.launch {
                                val created = workspaceManager.createWorkspace(
                                    name = newName,
                                    clientCode = newCode,
                                    subnetHint = newSubnet.ifBlank { null },
                                    notes = newNotes
                                )
                                workspaceManager.setActiveWorkspace(created.id)
                                showCreateDialog = false
                            }
                        }
                    },
                    enabled = newName.isNotBlank() && newCode.isNotBlank()
                ) {
                    Text("CREATE", color = colors.accentCyan, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text("CANCEL", color = colors.textSecondary)
                }
            },
            containerColor = colors.surfaceGlassElevated
        )
    }
}

@Composable
private fun CountBadge(
    label: String,
    count: Int,
    colors: `in`.enterweb.slinger.core.designsystem.theme.SlingerGlassColors
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = "$count",
            color = colors.accentCyan,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
        Text(
            text = label,
            color = colors.textSecondary,
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace
        )
    }
}
