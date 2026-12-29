package `in`.enterweb.slinger.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.enterweb.slinger.core.data.assets.OfflineAssetManager
import `in`.enterweb.slinger.core.data.local.OfflineAssetEntity
import `in`.enterweb.slinger.core.designsystem.components.GlassButton
import `in`.enterweb.slinger.core.designsystem.components.GlassCard
import `in`.enterweb.slinger.core.designsystem.components.GlassTopAppBar
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun OfflineAssetManagerScreen(
    assetManager: OfflineAssetManager,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = LocalSlingerGlassColors.current

    val assets by assetManager.assets.collectAsState()
    var isScheduledEnabled by remember { mutableStateOf(assetManager.isScheduledRefreshEnabled()) }
    var activeImportAssetId by remember { mutableStateOf<String?>(null) }
    var actionStatusMessage by remember { mutableStateOf<String?>(null) }
    var isProcessing by remember { mutableStateOf(false) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val assetId = activeImportAssetId
        if (uri != null && assetId != null) {
            scope.launch {
                isProcessing = true
                actionStatusMessage = null
                val success = assetManager.importAssetFromUri(assetId, uri)
                actionStatusMessage = if (success) "Imported asset $assetId successfully." else "Failed to import asset."
                isProcessing = false
                activeImportAssetId = null
            }
        }
    }

    Scaffold(
        topBar = {
            GlassTopAppBar(
                title = "OFFLINE DATABASES & ASSETS",
                subtitle = "On-device intelligence engines & lookup tables",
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Scheduled Refresh Card
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Weekly Background Refresh",
                                color = colors.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Periodically updates IEEE OUI & CVE databases via WorkManager (unmetered Wi-Fi + battery not low).",
                                color = colors.textSecondary,
                                fontSize = 11.sp
                            )
                        }
                        Switch(
                            checked = isScheduledEnabled,
                            onCheckedChange = {
                                isScheduledEnabled = it
                                assetManager.setScheduledRefreshEnabled(it)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = colors.accentCyan,
                                checkedTrackColor = colors.accentCyan.copy(alpha = 0.3f)
                            )
                        )
                    }
                }
            }

            if (actionStatusMessage != null) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.surfaceGlass, RoundedCornerShape(8.dp))
                            .border(1.dp, colors.accentCyan, RoundedCornerShape(8.dp))
                            .padding(10.dp)
                    ) {
                        Text(text = actionStatusMessage!!, color = colors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }

            items(assets) { asset ->
                AssetCard(
                    asset = asset,
                    colors = colors,
                    onUpdate = {
                        actionStatusMessage = "Online feed sync is not configured for ${asset.name}. Use Import to load a verified local file."
                    },
                    onImport = {
                        activeImportAssetId = asset.id
                        importLauncher.launch(arrayOf("*/*"))
                    },
                    onClear = {
                        scope.launch {
                            assetManager.clearAssetCache(asset.id)
                            actionStatusMessage = "Cleared cache for ${asset.name}."
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun AssetCard(
    asset: OfflineAssetEntity,
    colors: `in`.enterweb.slinger.core.designsystem.theme.SlingerGlassColors,
    onUpdate: () -> Unit,
    onImport: () -> Unit,
    onClear: () -> Unit
) {
    val statusColor = when (asset.status) {
        "INSTALLED" -> colors.accentEmerald
        "UPDATING" -> colors.accentAmber
        else -> colors.accentRed
    }

    val lastUpdatedStr = remember(asset.lastUpdatedEpochMs) {
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(asset.lastUpdatedEpochMs))
    }

    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = if (asset.id == "cve") Icons.Default.Security else Icons.Default.Storage,
                        contentDescription = null,
                        tint = colors.accentCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = asset.name,
                        color = colors.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box(
                    modifier = Modifier
                        .background(statusColor.copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                        .border(1.dp, statusColor, RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = asset.status,
                        color = statusColor,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Info Grid
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surfaceGlass, RoundedCornerShape(6.dp))
                    .padding(8.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("VERSION", color = colors.textSecondary, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                    Text(asset.version, color = colors.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Column {
                    Text("RECORDS", color = colors.textSecondary, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                    Text("${asset.recordCount}", color = colors.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Column {
                    Text("DISK FOOTPRINT", color = colors.textSecondary, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                    val diskLabel = when {
                        asset.diskSizeMb <= 0.0 -> "0 KB"
                        asset.diskSizeMb < 0.1 -> "${(asset.diskSizeMb * 1024.0).toInt().coerceAtLeast(1)} KB"
                        asset.diskSizeMb < 1.0 -> "%.2f MB".format(asset.diskSizeMb)
                        else -> "%.1f MB".format(asset.diskSizeMb)
                    }
                    Text(diskLabel, color = colors.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Column {
                    Text("SYNCED", color = colors.textSecondary, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                    Text(lastUpdatedStr.substringBefore(" "), color = colors.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "SHA-256: ${asset.checksumSha256.take(24)}...",
                color = colors.textSecondary,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassButton(
                    onClick = onImport,
                    modifier = Modifier.padding(end = 6.dp)
                ) {
                    Icon(Icons.Default.FileDownload, null, modifier = Modifier.size(12.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("IMPORT (SAF)", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }

                GlassButton(
                    onClick = onUpdate,
                    modifier = Modifier.padding(end = 6.dp)
                ) {
                    Icon(Icons.Default.Refresh, null, modifier = Modifier.size(12.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("UPDATE NOW", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }

                if (asset.diskSizeMb > 0f) {
                    IconButton(onClick = onClear) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Clear Cache",
                            tint = colors.accentRed,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}
