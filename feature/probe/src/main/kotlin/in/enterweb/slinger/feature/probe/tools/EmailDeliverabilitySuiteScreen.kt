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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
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
fun EmailDeliverabilitySuiteScreen(
    modifier: Modifier = Modifier,
    viewModel: EmailDeliverabilityViewModel = hiltViewModel()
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
        Text(
            text = "EMAIL DELIVERABILITY & REPUTATION SUITE",
            color = colors.accentCyan,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
        Text(
            text = "SPF 10-lookup depth, DKIM/DMARC policies, 50+ DNSBL check & SMTP STARTTLS banner",
            color = colors.textSecondary,
            fontSize = 11.sp
        )

        Spacer(modifier = Modifier.height(10.dp))

        TabRow(
            selectedTabIndex = state.selectedTab.ordinal,
            containerColor = colors.surfaceGlassElevated,
            contentColor = colors.accentCyan
        ) {
            Tab(selected = state.selectedTab == EmailSuiteTab.SPF_DKIM_DMARC, onClick = { viewModel.setTab(EmailSuiteTab.SPF_DKIM_DMARC) }, text = { Text("POLICIES", fontFamily = FontFamily.Monospace, fontSize = 11.sp) })
            Tab(selected = state.selectedTab == EmailSuiteTab.RBL_BLACKLIST, onClick = { viewModel.setTab(EmailSuiteTab.RBL_BLACKLIST) }, text = { Text("50+ RBLS", fontFamily = FontFamily.Monospace, fontSize = 11.sp) })
            Tab(selected = state.selectedTab == EmailSuiteTab.SMTP_STARTTLS, onClick = { viewModel.setTab(EmailSuiteTab.SMTP_STARTTLS) }, text = { Text("STARTTLS", fontFamily = FontFamily.Monospace, fontSize = 11.sp) })
            Tab(selected = state.selectedTab == EmailSuiteTab.HEADER_DELAYS, onClick = { viewModel.setTab(EmailSuiteTab.HEADER_DELAYS) }, text = { Text("HEADERS", fontFamily = FontFamily.Monospace, fontSize = 11.sp) })
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (state.errorMessage != null) {
            Text(text = state.errorMessage ?: "", color = colors.accentRed, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
            Spacer(modifier = Modifier.height(4.dp))
        }

        when (state.selectedTab) {
            EmailSuiteTab.SPF_DKIM_DMARC -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = state.domain,
                        onValueChange = { viewModel.updateDomain(it) },
                        label = { Text("Domain to Audit") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedTextField(
                        value = state.dkimSelector,
                        onValueChange = { viewModel.updateDkimSelector(it) },
                        label = { Text("Selector") },
                        singleLine = true,
                        modifier = Modifier.width(90.dp)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EntityChip(entity = NetworkEntity.Domain("enterweb.in"), onClick = { viewModel.updateDomain(it.rawValue) })
                    EntityChip(entity = NetworkEntity.Domain("gmail.com"), onClick = { viewModel.updateDomain(it.rawValue) })
                    EntityChip(entity = NetworkEntity.Domain("microsoft.com"), onClick = { viewModel.updateDomain(it.rawValue) })
                }

                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = { viewModel.auditDomainSecurity() },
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
                        Icon(imageVector = Icons.Default.Security, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                    }
                    Text(
                        text = if (state.isLoading) "AUDITING EMAIL POLICIES..." else "AUDIT SPF (10-LOOKUP), DKIM & DMARC",
                        fontWeight = FontWeight.Bold
                    )
                }

                if (state.isLoading) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(color = colors.accentCyan, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Auditing SPF, DKIM (${state.dkimSelector}) & DMARC for ${state.domain}...",
                            color = colors.accentCyan,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                LazyColumn(modifier = Modifier.weight(1f)) {
                    if (state.spfResult != null) {
                        val s = state.spfResult!!
                        item {
                            Card(colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("SPF LOOKUP LIMIT (RFC 7208)", color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                        Spacer(modifier = Modifier.weight(1f))
                                        NocStatusBadge(
                                            status = if (s.isValidDepth) NocStatus.HEALTHY else NocStatus.CRITICAL,
                                            label = "${s.lookupCount}/10 LOOKUPS"
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(text = s.spfRecord, color = colors.textSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                    if (s.warnings.isNotEmpty()) {
                                        s.warnings.forEach { w ->
                                            Text(text = "⚠ $w", color = colors.accentAmber, fontSize = 11.sp, modifier = Modifier.padding(top = 2.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (state.dmarcResult != null) {
                        val d = state.dmarcResult!!
                        item {
                            Card(colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("DMARC ENFORCEMENT POLICY", color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                        Spacer(modifier = Modifier.weight(1f))
                                        NocStatusBadge(
                                            status = if (d.isStrict) NocStatus.HEALTHY else NocStatus.WARNING,
                                            label = "POLICY: ${d.policy.uppercase()}"
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(text = "Subdomain Policy: ${d.subdomainPolicy} | Enforcement: ${d.percentage}%", color = colors.textSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                    Text(text = "RUA Reports: ${d.ruaReportingUri}", color = colors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                    Text(text = d.rawRecord, color = colors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(top = 2.dp))
                                }
                            }
                        }
                    }

                    if (state.dkimResult != null) {
                        val k = state.dkimResult!!
                        item {
                            Card(colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("DKIM PUBLIC KEY (${k.selector})", color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                        Spacer(modifier = Modifier.weight(1f))
                                        NocStatusBadge(
                                            status = if (k.publicKeyFound) NocStatus.HEALTHY else NocStatus.WARNING,
                                            label = if (k.publicKeyFound) "${k.keyAlgorithm} KEY PRESENT" else "KEY MISSING"
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(text = k.rawRecord, color = colors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                }
                            }
                        }
                    }
                }
            }

            EmailSuiteTab.RBL_BLACKLIST -> {
                OutlinedTextField(
                    value = state.ipToCheck,
                    onValueChange = { viewModel.updateIp(it) },
                    label = { Text("Mail Server IPv4 Address") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { viewModel.checkRbls() },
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
                        Icon(imageVector = Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                    }
                    Text(
                        text = if (state.isLoading) "CHECKING 50+ RBLS..." else "CHECK 50+ DNS SPAM BLACKLISTS (RBL)",
                        fontWeight = FontWeight.Bold
                    )
                }

                if (state.isLoading) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(color = colors.accentCyan, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Querying 50+ DNSBL/RBL zones for ${state.ipToCheck}...",
                            color = colors.accentCyan,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                if (state.rblResults.isNotEmpty()) {
                    val listed = state.rblResults.count { it.isListed }
                    Spacer(modifier = Modifier.height(10.dp))
                    Card(colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated), modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("REPUTATION AUDIT SUMMARY", color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.weight(1f))
                            NocStatusBadge(
                                status = if (listed == 0) NocStatus.HEALTHY else NocStatus.CRITICAL,
                                label = if (listed == 0) "0 LISTINGS CLEAN" else "$listed BLACKLISTED"
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyColumn(modifier = Modifier.weight(1f)) {
                        items(state.rblResults) { rbl ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp)
                                    .background(colors.surfaceGlassElevated, RoundedCornerShape(4.dp))
                                    .border(1.dp, colors.borderHairline, RoundedCornerShape(4.dp))
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(text = rbl.zone, color = colors.textPrimary, fontSize = 11.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f))
                                    NocStatusBadge(
                                        status = if (rbl.isListed) NocStatus.CRITICAL else NocStatus.HEALTHY,
                                        label = if (rbl.isListed) "LISTED (${rbl.returnCode})" else "CLEAN"
                                    )
                                }
                            }
                        }
                    }
                }
            }

            EmailSuiteTab.SMTP_STARTTLS -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = state.smtpHost,
                        onValueChange = { viewModel.updateSmtpHost(it) },
                        label = { Text("Mail Exchanger Host") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedTextField(
                        value = state.smtpPort.toString(),
                        onValueChange = { viewModel.updateSmtpPort(it.toIntOrNull() ?: 25) },
                        label = { Text("Port") },
                        singleLine = true,
                        modifier = Modifier.width(75.dp)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { viewModel.probeStartTls() },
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
                        Icon(imageVector = Icons.Default.Email, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                    }
                    Text(
                        text = if (state.isLoading) "PROBING STARTTLS..." else "PROBE SMTP BANNER & STARTTLS",
                        fontWeight = FontWeight.Bold
                    )
                }

                if (state.isLoading) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(color = colors.accentCyan, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Connecting to ${state.smtpHost}:${state.smtpPort} & checking STARTTLS...",
                            color = colors.accentCyan,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                if (state.startTlsResult != null) {
                    val res = state.startTlsResult!!
                    Spacer(modifier = Modifier.height(12.dp))
                    Card(colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("SMTP BANNER & TLS STATUS", color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.weight(1f))
                                NocStatusBadge(
                                    status = if (res.startTlsSupported) NocStatus.HEALTHY else NocStatus.WARNING,
                                    label = if (res.startTlsSupported) "STARTTLS ENFORCED" else "PLAINTEXT ONLY"
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(text = "Banner: ${res.banner}", color = colors.textSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            if (res.tlsVersion != null) {
                                Text(text = "TLS Version: ${res.tlsVersion} | Cipher: ${res.tlsCipher}", color = colors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                }
            }

            EmailSuiteTab.HEADER_DELAYS -> {
                OutlinedTextField(
                    value = state.rawEmailHeaders,
                    onValueChange = { viewModel.updateRawHeaders(it) },
                    label = { Text("Paste Raw RFC 822 / MIME Email Headers") },
                    modifier = Modifier.fillMaxWidth().height(120.dp)
                )

                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = { viewModel.parseHeaders() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("PARSE RECEIVED HOPS & TRANSIT DELAYS", fontWeight = FontWeight.Bold)
                }

                Spacer(modifier = Modifier.height(10.dp))
                LazyColumn(modifier = Modifier.weight(1f)) {
                    items(state.parsedHops) { hop ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                                .background(colors.surfaceGlassElevated, RoundedCornerShape(4.dp))
                                .border(1.dp, colors.borderHairline, RoundedCornerShape(4.dp))
                                .padding(10.dp)
                        ) {
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(text = "${hop.fromHost} -> ${hop.byHost}", color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f))
                                    NocStatusBadge(
                                        status = if (hop.delaySeconds < 10) NocStatus.HEALTHY else NocStatus.WARNING,
                                        label = "+${hop.delaySeconds}s DELAY"
                                    )
                                }
                                Text(text = hop.timestamp, color = colors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                }
            }
        }
    }
}
