package `in`.enterweb.slinger.feature.probe.tools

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import `in`.enterweb.slinger.core.designsystem.components.EntityChip
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.core.sessions.model.NetworkEntity

@Composable
fun TlsHttpSecurityGraderScreen(
    modifier: Modifier = Modifier,
    viewModel: TlsGraderViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = LocalSlingerGlassColors.current
    val onAccentFg = colors.onAccent

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceGlass.copy(alpha = 0.3f))
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "TLS & HTTP SECURITY GRADER",
                    color = colors.accentCyan,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "A+ to F endpoint grader, cipher strength, X.509 cert chain & HSTS/CSP/XFO headers",
                    color = colors.textSecondary,
                    fontSize = 11.sp
                )
            }
            IconButton(onClick = { viewModel.refresh() }) {
                Icon(imageVector = Icons.Default.Refresh, contentDescription = "Refresh / Grade", tint = colors.accentCyan)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = state.domain,
                onValueChange = { viewModel.updateDomain(it) },
                label = { Text("Hostname / Domain / IP") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            OutlinedTextField(
                value = state.port.toString(),
                onValueChange = { viewModel.updatePort(it.toIntOrNull() ?: 443) },
                label = { Text("Port") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.width(75.dp)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EntityChip(entity = NetworkEntity.Domain("cloudflare.com"), onClick = { viewModel.updateDomain(it.rawValue) })
            EntityChip(entity = NetworkEntity.Domain("google.com"), onClick = { viewModel.updateDomain(it.rawValue) })
            EntityChip(entity = NetworkEntity.Domain("slinger.enterweb.in"), onClick = { viewModel.updateDomain(it.rawValue) })
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (state.errorMessage != null) {
            Text(text = state.errorMessage ?: "", color = colors.accentRed, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
            Spacer(modifier = Modifier.height(4.dp))
        }

        Button(
            onClick = { viewModel.gradeEndpoint() },
            enabled = !state.isLoading,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (state.isLoading) {
                CircularProgressIndicator(
                    color = onAccentFg,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
            } else {
                Icon(imageVector = Icons.Default.Shield, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
            }
            Text(
                text = if (state.isLoading) "GRADING TLS ENDPOINT..." else "PROBE TLS & GRADE ENDPOINT",
                fontWeight = FontWeight.Bold
            )
        }

        if (state.isLoading) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(color = colors.accentCyan, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Probing TLS handshake, ciphers & HTTP headers on ${state.domain}:${state.port}...",
                    color = colors.accentCyan,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (state.result != null) {
            val res = state.result!!
            LazyColumn(modifier = Modifier.weight(1f)) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated), modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "SECURITY GRADE: ${res.grade}",
                                    color = when (res.grade) {
                                        "A+", "A" -> colors.accentEmerald
                                        "B" -> colors.accentAmber
                                        else -> colors.accentRed
                                    },
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                                Spacer(modifier = Modifier.weight(1f))
                                NocStatusBadge(
                                    status = if (res.grade in listOf("A+", "A")) NocStatus.HEALTHY else if (res.grade == "B") NocStatus.WARNING else NocStatus.CRITICAL,
                                    label = res.tlsVersion
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(text = "Negotiated Cipher: ${res.cipherSuite}", color = colors.accentCyan, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                            Text(
                                text = "Supported Protocols: ${res.supportedTlsVersions.joinToString(", ")}",
                                color = colors.textSecondary,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }

                item {
                    Card(colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated), modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("HTTP HARDENING HEADERS", color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("HSTS:", color = colors.textSecondary, fontSize = 11.sp, modifier = Modifier.width(60.dp))
                                NocStatusBadge(
                                    status = if (res.isHstsActive) NocStatus.HEALTHY else NocStatus.CRITICAL,
                                    label = if (res.isHstsActive) "ACTIVE (max-age=${res.hstsMaxAge ?: 0}s)" else "MISSING"
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("CSP:", color = colors.textSecondary, fontSize = 11.sp, modifier = Modifier.width(60.dp))
                                NocStatusBadge(
                                    status = if (res.isCspActive) NocStatus.HEALTHY else NocStatus.WARNING,
                                    label = if (res.isCspActive) "PRESENT" else "NOT SET"
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("XFO:", color = colors.textSecondary, fontSize = 11.sp, modifier = Modifier.width(60.dp))
                                Text(res.xFrameOptions ?: "Not configured", color = colors.textPrimary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                }

                if (res.findings.isNotEmpty()) {
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated), modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text("AUDIT FINDINGS & RECOMMENDATIONS", color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.height(6.dp))
                                res.findings.forEach { f ->
                                    Text("• $f", color = colors.textSecondary, fontSize = 11.sp, modifier = Modifier.padding(vertical = 1.dp))
                                }
                            }
                        }
                    }
                }

                if (res.certificateChain.isNotEmpty()) {
                    item {
                        Text("X.509 CERTIFICATE CHAIN (${res.certificateChain.size})", color = colors.accentCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(vertical = 4.dp))
                    }
                    items(res.certificateChain) { cert ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                                .background(colors.surfaceGlassElevated, RoundedCornerShape(4.dp))
                                .border(1.dp, if (cert.isExpired) colors.accentRed else colors.borderHairline, RoundedCornerShape(4.dp))
                                .padding(10.dp)
                        ) {
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(imageVector = Icons.Default.Lock, contentDescription = null, tint = colors.accentCyan, modifier = Modifier.padding(end = 6.dp))
                                    Text(text = cert.subjectDn, color = colors.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f))
                                    NocStatusBadge(status = if (cert.isExpired) NocStatus.CRITICAL else NocStatus.HEALTHY, label = if (cert.isExpired) "EXPIRED" else "VALID")
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(text = "Issuer: ${cert.issuerDn}", color = colors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                Text(text = "Valid: ${cert.notBefore} -> ${cert.notAfter}", color = colors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                if (cert.subjectAltNames.isNotEmpty()) {
                                    Text(text = "SANs: ${cert.subjectAltNames.take(5).joinToString(", ")}", color = colors.accentCyan, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
