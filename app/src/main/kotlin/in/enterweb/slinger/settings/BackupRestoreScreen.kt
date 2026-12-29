package `in`.enterweb.slinger.settings

import android.content.Context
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.enterweb.slinger.core.data.backup.BackupPreview
import `in`.enterweb.slinger.core.data.backup.RestoreMode
import `in`.enterweb.slinger.core.data.backup.SlingerBackupManager
import `in`.enterweb.slinger.core.designsystem.components.GlassButton
import `in`.enterweb.slinger.core.designsystem.components.GlassCard
import `in`.enterweb.slinger.core.designsystem.components.GlassTopAppBar
import `in`.enterweb.slinger.core.designsystem.components.SecureScreenEffect
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BackupRestoreScreen(
    backupManager: SlingerBackupManager,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = LocalSlingerGlassColors.current

    SecureScreenEffect()

    // Export State
    var exportPassphrase by remember { mutableStateOf("") }
    var exportConfirmPassphrase by remember { mutableStateOf("") }
    var includeVaultSecrets by remember { mutableStateOf(true) }
    var isExporting by remember { mutableStateOf(false) }
    var exportSuccessMessage by remember { mutableStateOf<String?>(null) }
    var exportErrorMessage by remember { mutableStateOf<String?>(null) }
    var showExportPassword by remember { mutableStateOf(false) }

    // Import State
    var selectedImportUri by remember { mutableStateOf<Uri?>(null) }
    var importPassphrase by remember { mutableStateOf("") }
    var isInspecting by remember { mutableStateOf(false) }
    var isRestoring by remember { mutableStateOf(false) }
    var backupPreview by remember { mutableStateOf<BackupPreview?>(null) }
    var restoreMode by remember { mutableStateOf(RestoreMode.MERGE_EXISTING) }
    var importSuccessMessage by remember { mutableStateOf<String?>(null) }
    var importErrorMessage by remember { mutableStateOf<String?>(null) }
    var showImportPassword by remember { mutableStateOf(false) }

    val createDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isExporting = true
                exportSuccessMessage = null
                exportErrorMessage = null
                try {
                    context.contentResolver.openOutputStream(uri)?.use { os ->
                        val bytes = backupManager.createBackup(
                            passphrase = exportPassphrase.toCharArray(),
                            outputStream = os,
                            includeVaultSecrets = includeVaultSecrets
                        )
                        exportSuccessMessage = "Encrypted backup exported successfully ($bytes bytes)."
                        exportPassphrase = ""
                        exportConfirmPassphrase = ""
                    } ?: run {
                        exportErrorMessage = "Failed to open document for writing."
                    }
                } catch (e: Exception) {
                    exportErrorMessage = e.message ?: "Export failed."
                } finally {
                    isExporting = false
                }
            }
        }
    }

    val openDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            selectedImportUri = uri
            backupPreview = null
            importErrorMessage = null
            importSuccessMessage = null
        }
    }

    Scaffold(
        topBar = {
            GlassTopAppBar(
                title = "VAULT & WORKSPACE BACKUP",
                subtitle = "Argon2id + AES-256-GCM encrypted .slingerbackup",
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
            // EXPORT SECTION
            item {
                Text(
                    text = "EXPORT ENCRYPTED ARCHIVE",
                    color = colors.accentCyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }

            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Upload,
                                contentDescription = null,
                                tint = colors.accentCyan,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Create .slingerbackup Container",
                                color = colors.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = "Backs up client workspaces, saved hosts, runbooks, uptime watchers, and credentials into an Argon2id-derived AES-256-GCM authenticated container with AAD integrity verification.",
                            color = colors.textSecondary,
                            fontSize = 12.sp
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        // Include secrets toggle
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.surfaceGlass, RoundedCornerShape(8.dp))
                                .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Include Credential Vault Secrets",
                                    color = colors.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "SSH keys, passwords & API tokens encrypted with backup passphrase",
                                    color = colors.textSecondary,
                                    fontSize = 10.sp
                                )
                            }
                            Switch(
                                checked = includeVaultSecrets,
                                onCheckedChange = { includeVaultSecrets = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = colors.accentCyan,
                                    checkedTrackColor = colors.accentCyan.copy(alpha = 0.3f)
                                )
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Passphrase fields
                        OutlinedTextField(
                            value = exportPassphrase,
                            onValueChange = { exportPassphrase = it },
                            label = { Text("Backup Passphrase (Min 10 chars)", fontSize = 11.sp) },
                            visualTransformation = if (showExportPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showExportPassword = !showExportPassword }) {
                                    Icon(
                                        imageVector = if (showExportPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = null,
                                        tint = colors.textSecondary
                                    )
                                }
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedTextField(
                            value = exportConfirmPassphrase,
                            onValueChange = { exportConfirmPassphrase = it },
                            label = { Text("Confirm Backup Passphrase", fontSize = 11.sp) },
                            visualTransformation = if (showExportPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (exportPassphrase.isNotBlank() && exportPassphrase.length < 10) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Passphrase must be at least 10 characters.",
                                color = colors.accentRed,
                                fontSize = 11.sp
                            )
                        } else if (exportPassphrase.isNotBlank() && exportConfirmPassphrase.isNotBlank() && exportPassphrase != exportConfirmPassphrase) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Passphrases do not match.",
                                color = colors.accentRed,
                                fontSize = 11.sp
                            )
                        }

                        if (exportSuccessMessage != null) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.CheckCircle, null, tint = colors.accentEmerald, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(exportSuccessMessage!!, color = colors.accentEmerald, fontSize = 12.sp)
                            }
                        }

                        if (exportErrorMessage != null) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Error, null, tint = colors.accentRed, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(exportErrorMessage!!, color = colors.accentRed, fontSize = 12.sp)
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        val canExport = exportPassphrase.length >= 10 && exportPassphrase == exportConfirmPassphrase && !isExporting

                        GlassButton(
                            onClick = {
                                val timestamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
                                createDocLauncher.launch("enterweb-slinger-backup-$timestamp.slingerbackup")
                            },
                            enabled = canExport,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (isExporting) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), color = colors.accentCyan)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("ENCRYPTING ARCHIVE...", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            } else {
                                Icon(Icons.Default.Lock, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("EXPORT ENCRYPTED ARCHIVE (SAF)", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // IMPORT SECTION
            item {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "RESTORE FROM BACKUP",
                    color = colors.accentCyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }

            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Download,
                                contentDescription = null,
                                tint = colors.accentCyan,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Restore .slingerbackup Archive",
                                color = colors.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        GlassButton(
                            onClick = { openDocLauncher.launch(arrayOf("*/*")) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (selectedImportUri != null) "FILE SELECTED (CHANGE)" else "SELECT .SLINGERBACKUP FILE",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        selectedImportUri?.let { uri ->
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Selected: ${uri.lastPathSegment ?: uri.toString()}",
                                color = colors.accentCyan,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            OutlinedTextField(
                                value = importPassphrase,
                                onValueChange = { importPassphrase = it },
                                label = { Text("Backup Encryption Passphrase", fontSize = 11.sp) },
                                visualTransformation = if (showImportPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { showImportPassword = !showImportPassword }) {
                                        Icon(
                                            imageVector = if (showImportPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = null,
                                            tint = colors.textSecondary
                                        )
                                    }
                                },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            GlassButton(
                                onClick = {
                                    scope.launch {
                                        isInspecting = true
                                        importErrorMessage = null
                                        backupPreview = null
                                        try {
                                            context.contentResolver.openInputStream(uri)?.use { inputStream ->
                                                val preview = backupManager.inspectBackup(
                                                    passphrase = importPassphrase.toCharArray(),
                                                    inputStream = inputStream
                                                )
                                                backupPreview = preview
                                            } ?: run {
                                                importErrorMessage = "Failed to open backup file."
                                            }
                                        } catch (e: Exception) {
                                            importErrorMessage = e.message ?: "Decryption failed."
                                        } finally {
                                            isInspecting = false
                                        }
                                    }
                                },
                                enabled = importPassphrase.isNotBlank() && !isInspecting,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (isInspecting) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = colors.accentCyan)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("VERIFYING ARCHIVE...", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                } else {
                                    Text("VERIFY & PREVIEW ARCHIVE", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        backupPreview?.let { preview ->
                            Spacer(modifier = Modifier.height(16.dp))

                            // Preview Card
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(colors.surfaceGlass, RoundedCornerShape(8.dp))
                                    .border(1.dp, colors.accentCyan, RoundedCornerShape(8.dp))
                                    .padding(12.dp)
                            ) {
                                Column {
                                    Text(
                                        text = "ARCHIVE CONTENTS (VERIFIED)",
                                        color = colors.accentCyan,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text("• Workspaces: ${preview.workspaceCount} (${preview.workspacesSummary.joinToString()})", color = colors.textPrimary, fontSize = 11.sp)
                                    Text("• Saved Hosts: ${preview.hostsCount}", color = colors.textPrimary, fontSize = 11.sp)
                                    Text("• Vault Credentials: ${preview.credentialsCount} (Secrets: ${if (preview.header.includesVaultSecrets) "Included" else "Metadata Only"})", color = colors.textPrimary, fontSize = 11.sp)
                                    Text("• Uptime Watch Targets: ${preview.watchersCount}", color = colors.textPrimary, fontSize = 11.sp)

                                    Spacer(modifier = Modifier.height(10.dp))

                                    Text("Restore Mode:", color = colors.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        RadioButton(
                                            selected = restoreMode == RestoreMode.MERGE_EXISTING,
                                            onClick = { restoreMode = RestoreMode.MERGE_EXISTING },
                                            colors = RadioButtonDefaults.colors(selectedColor = colors.accentCyan)
                                        )
                                        Text("Merge into Existing Workspaces", color = colors.textPrimary, fontSize = 11.sp)
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        RadioButton(
                                            selected = restoreMode == RestoreMode.IMPORT_AS_NEW,
                                            onClick = { restoreMode = RestoreMode.IMPORT_AS_NEW },
                                            colors = RadioButtonDefaults.colors(selectedColor = colors.accentCyan)
                                        )
                                        Text("Import as New Workspace(s)", color = colors.textPrimary, fontSize = 11.sp)
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))

                                    GlassButton(
                                        onClick = {
                                            scope.launch {
                                                isRestoring = true
                                                importErrorMessage = null
                                                importSuccessMessage = null
                                                try {
                                                    val count = backupManager.restoreBackup(preview.payload, restoreMode)
                                                    importSuccessMessage = "Successfully restored $count items into local vault and database."
                                                    backupPreview = null
                                                    selectedImportUri = null
                                                    importPassphrase = ""
                                                } catch (e: Exception) {
                                                    importErrorMessage = "Restore failed: ${e.message}"
                                                } finally {
                                                    isRestoring = false
                                                }
                                            }
                                        },
                                        enabled = !isRestoring,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        if (isRestoring) {
                                            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = colors.accentCyan)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("RE-ENCRYPTING & IMPORTING...", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        } else {
                                            Text("CONFIRM & RESTORE DATA", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }

                        if (importSuccessMessage != null) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.CheckCircle, null, tint = colors.accentEmerald, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(importSuccessMessage!!, color = colors.accentEmerald, fontSize = 12.sp)
                            }
                        }

                        if (importErrorMessage != null) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Error, null, tint = colors.accentRed, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(importErrorMessage!!, color = colors.accentRed, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}
