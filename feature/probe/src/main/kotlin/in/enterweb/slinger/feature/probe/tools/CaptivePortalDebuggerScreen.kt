package `in`.enterweb.slinger.feature.probe.tools

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import `in`.enterweb.slinger.core.designsystem.components.GlassCard
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.components.SlingerErrorBanner
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.core.security.errors.RecoveryAction
import `in`.enterweb.slinger.feature.probe.engine.DnsHijackResult

@Composable
fun CaptivePortalDebuggerScreen(
    modifier: Modifier = Modifier,
    viewModel: CaptivePortalViewModel = hiltViewModel()
) {
    val colors = LocalSlingerGlassColors.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val res = state.result

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .clipToBounds()
            .padding(16.dp)
    ) {
        // Header Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = "CAPTIVE PORTAL & WALLED-GARDEN DEBUGGER",
                    color = colors.accentCyan,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "RFC 8910 Telemetry, Redirect Chain Tracer & Egress Matrix",
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(onClick = { viewModel.runDiagnostic() }) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Run Probe",
                    tint = colors.accentCyan
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Probe URL Input
        OutlinedTextField(
            value = state.probeUrl,
            onValueChange = { viewModel.updateProbeUrl(it) },
            label = { Text("Connectivity Check Probe URL") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Spacer(modifier = Modifier.height(12.dp))

        state.error?.let { err ->
            SlingerErrorBanner(
                error = err,
                modifier = Modifier.padding(bottom = 12.dp),
                onRecoveryAction = { action ->
                    if (action == RecoveryAction.RETRY) {
                        viewModel.runDiagnostic()
                    }
                },
                onDismiss = { viewModel.clearError() }
            )
        }

        if (state.isLoading && res == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = colors.accentCyan)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Executing 4-stage captive portal & egress sweep...",
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
            return
        }

        if (res != null) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Verdict Banner
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = when (res.overallVerdict) {
                                        "NO_CAPTIVE_PORTAL" -> Icons.Default.CheckCircle
                                        "CAPTIVE_PORTAL_DETECTED" -> Icons.Default.Warning
                                        else -> Icons.Default.Security
                                    },
                                    contentDescription = null,
                                    tint = when (res.overallVerdict) {
                                        "NO_CAPTIVE_PORTAL" -> colors.accentCyan
                                        "CAPTIVE_PORTAL_DETECTED" -> colors.accentCyan
                                        else -> colors.textSecondary
                                    },
                                    modifier = Modifier.padding(end = 10.dp)
                                )

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "WALLED-GARDEN VERDICT: ${res.overallVerdict.replace("_", " ")}",
                                        color = colors.textPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Text(
                                        text = "OS Validated: ${res.isNetworkValidated} | Captive Capability: ${res.isOsCaptivePortalDetected}",
                                        color = colors.textSecondary,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }

                                NocStatusBadge(
                                    status = when (res.overallVerdict) {
                                        "NO_CAPTIVE_PORTAL" -> NocStatus.HEALTHY
                                        "DNS_HIJACKED", "PROBE_FAILED" -> NocStatus.CRITICAL
                                        else -> NocStatus.WARNING
                                    },
                                    label = res.overallVerdict
                                )
                            }

                            if (!res.detectedPortalLoginUrl.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Button(
                                    onClick = {
                                        runCatching {
                                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(res.detectedPortalLoginUrl))
                                            context.startActivity(intent)
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.surfaceGlassElevated),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(imageVector = Icons.Default.OpenInBrowser, contentDescription = null, tint = colors.accentCyan)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "OPEN CAPTIVE PORTAL LOGIN URL",
                                        color = colors.accentCyan,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                // Stage 1: RFC 8910 API Data
                if (res.rfc8910Data != null || !res.captivePortalApiUrl.isNullOrBlank()) {
                    item {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = "STAGE 1: RFC 8910 CAPTIVE PORTAL API",
                                    color = colors.accentCyan,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "API Endpoint: ${res.captivePortalApiUrl ?: "None"}",
                                    color = colors.textSecondary,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                                if (res.rfc8910Data != null) {
                                    Text(
                                        text = "User Portal URL: ${res.rfc8910Data.userPortalUrl ?: "N/A"}",
                                        color = colors.textPrimary,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Text(
                                        text = "Captive: ${res.rfc8910Data.isCaptive} | Seconds Remaining: ${res.rfc8910Data.secondsRemaining ?: "Unlimited"}",
                                        color = colors.accentCyan,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }
                    }
                }

                // Stage 2: HTTP Redirect Chain Tracer
                item {
                    val hopWord = if (res.redirectChain.size == 1) "HOP" else "HOPS"
                    Text(
                        text = "STAGE 2: HTTP REDIRECT CHAIN TRACER (${res.redirectChain.size} $hopWord)",
                        color = colors.accentCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }

                items(res.redirectChain) { hop ->
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .background(colors.surfaceGlassElevated, RoundedCornerShape(4.dp))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "Hop #${hop.hopIndex}",
                                    color = colors.accentCyan,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }

                            Spacer(modifier = Modifier.width(10.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = hop.url,
                                    color = colors.textPrimary,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (hop.locationHeader != null) {
                                    Text(
                                        text = "Location Header -> ${hop.locationHeader}",
                                        color = colors.accentCyan,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (hop.usedHttpsFallback) {
                                    Text(
                                        text = "Note: Cleartext HTTP blocked; probed via HTTPS fallback",
                                        color = colors.textSecondary,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                                if (!hop.errorMessage.isNullOrBlank()) {
                                    Text(
                                        text = hop.errorMessage,
                                        color = colors.textSecondary,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                val badgeLabel = if (hop.statusCode > 0) "HTTP ${hop.statusCode}" else if (hop.isCleartextBlocked) "BLOCKED" else "ERROR"
                                val hopStatus = when {
                                    hop.statusCode in 200..204 -> NocStatus.HEALTHY
                                    hop.statusCode <= 0 && !hop.isCleartextBlocked -> NocStatus.CRITICAL
                                    else -> NocStatus.WARNING
                                }
                                NocStatusBadge(
                                    status = hopStatus,
                                    label = badgeLabel
                                )
                                Text(
                                    text = "${hop.latencyMs} ms",
                                    color = colors.textSecondary,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }

                // Stage 3: DNS Hijack Detection
                item {
                    val dns = res.dnsHijackResult
                    val dnsBadgeStatus = when (dns.status) {
                        DnsHijackResult.STATUS_NORMAL -> NocStatus.HEALTHY
                        DnsHijackResult.STATUS_HIJACKED,
                        DnsHijackResult.STATUS_NXDOMAIN_INTERCEPTED -> NocStatus.CRITICAL
                        else -> NocStatus.WARNING
                    }
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "STAGE 3: DNS HIJACK & INTERCEPTION DETECTOR",
                                    color = colors.accentCyan,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                                )
                                NocStatusBadge(
                                    status = dnsBadgeStatus,
                                    label = dns.status
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = dns.details,
                                color = if (dns.isHijacked || dns.status == `in`.enterweb.slinger.feature.probe.engine.DnsHijackResult.STATUS_INCONCLUSIVE) colors.textPrimary else colors.textSecondary,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Test Domain: ${dns.testDomain}",
                                color = colors.textSecondary,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = "System Resolver IPs: ${dns.systemResolvedIps.joinToString().ifBlank { "None" }}",
                                color = colors.textSecondary,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = "DoH Resolver IPs: ${dns.dohResolvedIps.joinToString().ifBlank { "None" }}",
                                color = colors.accentCyan,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )
                            if (dns.systemIpv6Addresses.isNotEmpty() || dns.dohIpv6Addresses.isNotEmpty()) {
                                Text(
                                    text = "System IPv6: ${dns.systemIpv6Addresses.joinToString().ifBlank { "None" }} | DoH IPv6: ${dns.dohIpv6Addresses.joinToString().ifBlank { "None" }}",
                                    color = colors.textSecondary,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            if (!dns.errorMessage.isNullOrBlank()) {
                                Text(
                                    text = "Diagnostics: ${dns.errorMessage}",
                                    color = colors.textSecondary,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }

                // Stage 4: Egress Port Matrix
                item {
                    Text(
                        text = "STAGE 4: EGRESS PORT & FIELD VPN TRAVERSAL MATRIX",
                        color = colors.accentCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }

                item {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp)
                    ) {
                        items(res.egressMatrix) { port ->
                            GlassCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${port.protocol} ${port.port}",
                                            color = colors.textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace
                                        )
                                        Text(
                                            text = port.serviceName,
                                            color = colors.textSecondary,
                                            fontSize = 10.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    NocStatusBadge(
                                        status = if (port.status == "OPEN") NocStatus.HEALTHY else NocStatus.WARNING,
                                        label = port.status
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
