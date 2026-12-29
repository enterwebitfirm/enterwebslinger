package `in`.enterweb.slinger.feature.defend.tools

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.enterweb.slinger.core.data.local.AuditLogEntryEntity
import `in`.enterweb.slinger.core.data.repository.AuditChainIntegrityResult
import `in`.enterweb.slinger.core.data.repository.AuditLogRepository
import `in`.enterweb.slinger.core.designsystem.components.GlassCard
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AuditLogViewerScreen(
    auditLogRepository: AuditLogRepository,
    modifier: Modifier = Modifier
) {
    val colors = LocalSlingerGlassColors.current
    var entries by remember { mutableStateOf<List<AuditLogEntryEntity>>(emptyList()) }
    var integrityResult by remember { mutableStateOf<AuditChainIntegrityResult?>(null) }
    var isVerifying by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val loadAndVerify = suspend {
        isVerifying = true
        integrityResult = auditLogRepository.verifyChainIntegrity()
        isVerifying = false
    }

    LaunchedEffect(Unit) {
        auditLogRepository.getAllAuditEntriesFlow().collect { list ->
            entries = list
            loadAndVerify()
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
                    text = "IMMUTABLE CHANGE & SESSION AUDIT LOG",
                    color = colors.accentCyan,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Cryptographic SHA-256 Hash Chain & AndroidKeyStore Keystore Signatures",
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    enabled = !isVerifying,
                    onClick = { scope.launch { loadAndVerify() } }
                ) {
                    Icon(imageVector = Icons.Default.Refresh, contentDescription = "Refresh", tint = colors.accentCyan)
                }
                val badgeStatus = when {
                    integrityResult == null -> NocStatus.NEUTRAL
                    integrityResult?.isValid == true -> NocStatus.HEALTHY
                    else -> NocStatus.CRITICAL
                }
                val badgeLabel = when {
                    integrityResult == null -> "VERIFYING..."
                    integrityResult?.isValid == true -> "CHAIN VERIFIED"
                    else -> "CHAIN TAMPERED"
                }
                NocStatusBadge(
                    status = badgeStatus,
                    label = badgeLabel
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Integrity Banner
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val isValid = integrityResult?.isValid == true
                val isPending = integrityResult == null
                val bannerTint = when {
                    isPending -> colors.textSecondary
                    isValid -> colors.accentEmerald
                    else -> colors.accentRed
                }
                Icon(
                    imageVector = if (isValid) Icons.Default.CheckCircle else Icons.Default.Warning,
                    contentDescription = null,
                    tint = bannerTint
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            isPending -> "Verifying audit hash chain..."
                            isValid -> "Hash Chain Integrity Verified Seal"
                            else -> "TAMPERING DETECTED IN AUDIT LOG"
                        },
                        color = bannerTint,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = "Total Entries: ${integrityResult?.totalEntriesCount ?: 0}  |  Verified: ${integrityResult?.verifiedCount ?: 0}${if (integrityResult?.failureReason != null) "  |  Error: ${integrityResult?.failureReason}" else ""}",
                        color = colors.textSecondary,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Audit Entries List
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(colors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
                .padding(12.dp)
        ) {
            if (entries.isEmpty()) {
                Text(
                    text = "No audit log entries recorded yet. State mutations and terminal sessions will appear here.",
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(entries, key = { it.sequenceId }) { entry ->
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "#${entry.sequenceId}  [${entry.category}] ${entry.target}",
                                        color = colors.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    NocStatusBadge(
                                        status = if (entry.outcome == "APPROVED" || entry.outcome == "SUCCESS") NocStatus.HEALTHY else NocStatus.WARNING,
                                        label = entry.outcome
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = entry.actionSummary,
                                    color = colors.textSecondary,
                                    fontSize = 11.sp
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Hash: ${entry.entryHash.take(16)}...  |  Prev: ${entry.prevHash.take(16)}...",
                                    color = colors.accentCyan,
                                    fontSize = 9.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
