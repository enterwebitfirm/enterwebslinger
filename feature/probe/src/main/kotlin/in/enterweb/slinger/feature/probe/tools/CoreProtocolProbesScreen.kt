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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Polyline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import `in`.enterweb.slinger.core.designsystem.components.SlingerErrorBanner
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.core.security.errors.RecoveryAction
import `in`.enterweb.slinger.core.security.errors.SlingerError
import `in`.enterweb.slinger.core.sessions.model.NetworkEntity

@Composable
fun CoreProtocolProbesScreen(
    modifier: Modifier = Modifier,
    viewModel: CoreProtocolViewModel = hiltViewModel()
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
                    text = "CORE INFRASTRUCTURE PROTOCOL PROBES",
                    color = colors.accentCyan,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "DHCP options 43/150, RFC 4330 SNTP offset, SIP OPTIONS & ITU-T G.107 VoIP MOS",
                    color = colors.textSecondary,
                    fontSize = 11.sp
                )
            }
            IconButton(onClick = { viewModel.refresh() }) {
                Icon(imageVector = Icons.Default.Refresh, contentDescription = "Refresh / Re-run", tint = colors.accentCyan)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        TabRow(
            selectedTabIndex = state.selectedTab.ordinal,
            containerColor = colors.surfaceGlassElevated,
            contentColor = colors.accentCyan
        ) {
            Tab(selected = state.selectedTab == CoreProtocolTab.DHCP_OPTIONS, onClick = { viewModel.setTab(CoreProtocolTab.DHCP_OPTIONS) }, text = { Text("DHCP", fontFamily = FontFamily.Monospace, fontSize = 11.sp) })
            Tab(selected = state.selectedTab == CoreProtocolTab.SNTP_CLOCK, onClick = { viewModel.setTab(CoreProtocolTab.SNTP_CLOCK) }, text = { Text("NTP/SNTP", fontFamily = FontFamily.Monospace, fontSize = 11.sp) })
            Tab(selected = state.selectedTab == CoreProtocolTab.SIP_OPTIONS, onClick = { viewModel.setTab(CoreProtocolTab.SIP_OPTIONS) }, text = { Text("SIP PBX", fontFamily = FontFamily.Monospace, fontSize = 11.sp) })
            Tab(selected = state.selectedTab == CoreProtocolTab.VOIP_MOS, onClick = { viewModel.setTab(CoreProtocolTab.VOIP_MOS) }, text = { Text("VOIP MOS", fontFamily = FontFamily.Monospace, fontSize = 11.sp) })
            Tab(selected = state.selectedTab == CoreProtocolTab.TR069_ACS, onClick = { viewModel.setTab(CoreProtocolTab.TR069_ACS) }, text = { Text("TR-069", fontFamily = FontFamily.Monospace, fontSize = 11.sp) })
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (state.errorMessage != null) {
            SlingerErrorBanner(
                error = SlingerError.NetworkTimeout(
                    code = "ERR_PROBE_FAILED",
                    userMessage = state.errorMessage ?: "Protocol probe failed.",
                    recoveryAction = RecoveryAction.RETRY,
                    technicalCause = state.errorMessage ?: "Unknown probe error",
                    protocol = state.selectedTab.name
                ),
                onRecoveryAction = { action ->
                    if (action == RecoveryAction.RETRY) viewModel.refresh()
                }
            )
            Spacer(modifier = Modifier.height(8.dp))
        }

        when (state.selectedTab) {
            CoreProtocolTab.DHCP_OPTIONS -> {
                OutlinedTextField(
                    value = state.dhcpTarget,
                    onValueChange = { viewModel.updateDhcpTarget(it) },
                    label = { Text("DHCP Broadcast or Relay / Gateway IP") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EntityChip(entity = NetworkEntity.Ipv4("255.255.255.255"), onClick = { viewModel.updateDhcpTarget(it.rawValue) })
                    EntityChip(entity = NetworkEntity.Ipv4("10.0.10.1"), onClick = { viewModel.updateDhcpTarget(it.rawValue) })
                }

                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { viewModel.discoverDhcp() },
                    enabled = !state.isLoading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (state.isLoading) {
                        CircularProgressIndicator(color = onAccentFg, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                    } else {
                        Icon(imageVector = Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                    }
                    Text(if (state.isLoading) "SENDING DHCP DISCOVER..." else "SEND DHCP DISCOVER (OPTIONS 43 & 150)", fontWeight = FontWeight.Bold)
                }

                if (state.isLoading) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(color = colors.accentCyan, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Waiting for DHCP Offer on ${state.dhcpTarget}...", color = colors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }
                }

                if (state.dhcpResult != null) {
                    val d = state.dhcpResult!!
                    Spacer(modifier = Modifier.height(12.dp))
                    if (!d.isSuccess) {
                        SlingerErrorBanner(
                            error = SlingerError.NetworkTimeout(
                                code = "ERR_DHCP_PROBE",
                                userMessage = d.error ?: "No DHCP Offer received from ${state.dhcpTarget}. Using gateway fallback values below.",
                                recoveryAction = RecoveryAction.RETRY,
                                technicalCause = d.error ?: "DHCP discover timeout",
                                protocol = "DHCP"
                            ),
                            onRecoveryAction = { action ->
                                if (action == RecoveryAction.RETRY) viewModel.discoverDhcp()
                            }
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    Card(colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("DHCP OFFER RECEIVED", color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.weight(1f))
                                NocStatusBadge(
                                    status = if (d.isSuccess) NocStatus.HEALTHY else NocStatus.WARNING,
                                    label = if (d.isSuccess) "SERVER: ${d.serverIp}" else "GATEWAY FALLBACK"
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(text = "Offered IP: ${d.offeredIp} | Netmask: ${d.subnetMask}", color = colors.accentEmerald, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                            Text(text = "Router / Gateway: ${d.router} | Lease: ${d.leaseTimeSeconds}s", color = colors.textSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            Text(text = "DNS Servers: ${d.dnsServers.joinToString(", ")}", color = colors.textSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            if (d.option43VendorSpecific != null) {
                                Text(text = "Option 43 (Vendor): ${d.option43VendorSpecific}", color = colors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            }
                            if (!d.option150TftpServers.isNullOrEmpty()) {
                                Text(text = "Option 150 (TFTP): ${d.option150TftpServers.joinToString(", ")}", color = colors.accentAmber, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                }
            }

            CoreProtocolTab.SNTP_CLOCK -> {
                OutlinedTextField(
                    value = state.ntpHost,
                    onValueChange = { viewModel.updateNtpHost(it) },
                    label = { Text("NTP / SNTP Time Server Hostname or IP") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EntityChip(entity = NetworkEntity.Domain("pool.ntp.org"), onClick = { viewModel.updateNtpHost(it.rawValue) })
                    EntityChip(entity = NetworkEntity.Domain("time.google.com"), onClick = { viewModel.updateNtpHost(it.rawValue) })
                    EntityChip(entity = NetworkEntity.Domain("time.cloudflare.com"), onClick = { viewModel.updateNtpHost(it.rawValue) })
                }

                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { viewModel.checkSntp() },
                    enabled = !state.isLoading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (state.isLoading) {
                        CircularProgressIndicator(color = onAccentFg, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                    } else {
                        Icon(imageVector = Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                    }
                    Text(if (state.isLoading) "PROBING SNTP SERVER..." else "PROBE RFC 4330 SNTP CLOCK OFFSET", fontWeight = FontWeight.Bold)
                }

                if (state.isLoading) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(color = colors.accentCyan, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Querying UDP/123 on ${state.ntpHost}...", color = colors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }
                }

                if (state.sntpResult != null) {
                    val s = state.sntpResult!!
                    Spacer(modifier = Modifier.height(12.dp))
                    if (!s.isSuccess) {
                        SlingerErrorBanner(
                            error = SlingerError.NetworkTimeout(
                                code = "ERR_SNTP_FAILED",
                                userMessage = s.error ?: "Unable to reach NTP server ${s.ntpServer} (UDP 123 blocked or timed out).",
                                recoveryAction = RecoveryAction.RETRY,
                                technicalCause = s.error ?: "SNTP stratum 0 / no response",
                                protocol = "SNTP/UDP:123"
                            ),
                            onRecoveryAction = { action ->
                                if (action == RecoveryAction.RETRY) viewModel.checkSntp()
                            }
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    Card(colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(text = "NTP STRATUM: ${s.stratum}", color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.weight(1f))
                                NocStatusBadge(
                                    status = if (s.isSuccess) NocStatus.HEALTHY else NocStatus.CRITICAL,
                                    label = if (s.isSuccess) "RTT: ${s.roundTripTimeMs} ms" else "FAILED"
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (s.isSuccess) "Calculated Clock Offset: ${s.clockOffsetMs} ms" else "Cause: ${s.error ?: "No valid SNTP response received"}",
                                color = if (s.isSuccess) colors.accentEmerald else colors.accentRed,
                                fontSize = if (s.isSuccess) 14.sp else 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }

            CoreProtocolTab.SIP_OPTIONS -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = state.sipHost,
                        onValueChange = { viewModel.updateSipHost(it) },
                        label = { Text("SIP PBX / Proxy Host") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedTextField(
                        value = state.sipPort.toString(),
                        onValueChange = { viewModel.updateSipPort(it.toIntOrNull() ?: 5060) },
                        label = { Text("Port") },
                        singleLine = true,
                        modifier = Modifier.width(80.dp)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { viewModel.probeSip() },
                    enabled = !state.isLoading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (state.isLoading) {
                        CircularProgressIndicator(color = onAccentFg, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                    } else {
                        Icon(imageVector = Icons.Default.Polyline, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                    }
                    Text(if (state.isLoading) "PROBING SIP PBX..." else "SEND SIP OPTIONS PING (PORT 5060)", fontWeight = FontWeight.Bold)
                }

                if (state.isLoading) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(color = colors.accentCyan, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Sending SIP OPTIONS to ${state.sipHost}:${state.sipPort}...", color = colors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }
                }

                if (state.sipResult != null) {
                    val sip = state.sipResult!!
                    Spacer(modifier = Modifier.height(12.dp))
                    if (!sip.isSuccess) {
                        SlingerErrorBanner(
                            error = SlingerError.NetworkTimeout(
                                code = "ERR_SIP_PROBE",
                                userMessage = "SIP OPTIONS probe to ${sip.serverHost} failed (${sip.statusCode} ${sip.statusText}). Verify PBX reachability and UDP/TCP ${state.sipPort}.",
                                recoveryAction = RecoveryAction.RETRY,
                                technicalCause = "SIP ${sip.statusCode} ${sip.statusText}",
                                protocol = "SIP"
                            ),
                            onRecoveryAction = { action ->
                                if (action == RecoveryAction.RETRY) viewModel.probeSip()
                            }
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    Card(colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(text = "SIP STATUS: ${sip.statusCode} ${sip.statusText}", color = if (sip.statusCode in 200..299) colors.accentEmerald else colors.accentAmber, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                                Spacer(modifier = Modifier.weight(1f))
                                NocStatusBadge(
                                    status = if (sip.isSuccess) NocStatus.HEALTHY else NocStatus.CRITICAL,
                                    label = "${sip.roundTripMs} ms RTT"
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            if (sip.serverHeader != null) Text(text = "PBX Server: ${sip.serverHeader}", color = colors.textSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            if (sip.allowedMethods != null) Text(text = "Allowed Methods: ${sip.allowedMethods}", color = colors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }

            CoreProtocolTab.VOIP_MOS -> {
                Card(colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(text = "COMPUTED MOS SCORE: ${String.format("%.2f", state.computedMos)}", color = colors.accentEmerald, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                            Spacer(modifier = Modifier.weight(1f))
                            NocStatusBadge(
                                status = if (state.computedMos >= 4.0f) NocStatus.HEALTHY else if (state.computedMos >= 3.6f) NocStatus.WARNING else NocStatus.CRITICAL,
                                label = if (state.computedMos >= 4.3f) "EXCELLENT" else if (state.computedMos >= 4.0f) "GOOD" else "DEGRADED"
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))

                        Text("Round-Trip Time: ${state.mosRtt.toInt()} ms", color = colors.textSecondary, fontSize = 11.sp)
                        Slider(
                            value = state.mosRtt,
                            onValueChange = { viewModel.updateMosParameters(it, state.mosJitter, state.mosLoss) },
                            valueRange = 5f..300f,
                            colors = SliderDefaults.colors(thumbColor = colors.accentCyan, activeTrackColor = colors.accentCyan)
                        )

                        Text("Jitter: ${String.format("%.1f", state.mosJitter)} ms", color = colors.textSecondary, fontSize = 11.sp)
                        Slider(
                            value = state.mosJitter,
                            onValueChange = { viewModel.updateMosParameters(state.mosRtt, it, state.mosLoss) },
                            valueRange = 0.5f..50f,
                            colors = SliderDefaults.colors(thumbColor = colors.accentCyan, activeTrackColor = colors.accentCyan)
                        )

                        Text("Packet Loss: ${String.format("%.1f", state.mosLoss)}%", color = colors.textSecondary, fontSize = 11.sp)
                        Slider(
                            value = state.mosLoss,
                            onValueChange = { viewModel.updateMosParameters(state.mosRtt, state.mosJitter, it) },
                            valueRange = 0f..10f,
                            colors = SliderDefaults.colors(thumbColor = colors.accentRed, activeTrackColor = colors.accentRed)
                        )
                    }
                }
            }

            CoreProtocolTab.TR069_ACS -> {
                OutlinedTextField(
                    value = state.tr069Url,
                    onValueChange = { viewModel.updateTr069Url(it) },
                    label = { Text("TR-069 / TR-369 CWMP ACS URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { viewModel.probeTr069() },
                    enabled = !state.isLoading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (state.isLoading) {
                        CircularProgressIndicator(color = onAccentFg, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                    } else {
                        Icon(imageVector = Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                    }
                    Text(if (state.isLoading) "PROBING TR-069 ACS..." else "PROBE TR-069 ACS ENDPOINT", fontWeight = FontWeight.Bold)
                }

                if (state.isLoading) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(color = colors.accentCyan, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Checking CWMP ACS endpoint ${state.tr069Url}...", color = colors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }
                }

                if (state.tr069Result != null) {
                    val acs = state.tr069Result!!
                    Spacer(modifier = Modifier.height(12.dp))
                    if (!acs.isCwmpActive) {
                        SlingerErrorBanner(
                            error = SlingerError.NetworkTimeout(
                                code = "ERR_TR069_ACS",
                                userMessage = "TR-069 ACS endpoint ${acs.acsUrl} did not respond as active (HTTP ${acs.httpStatus}).",
                                recoveryAction = RecoveryAction.RETRY,
                                technicalCause = "HTTP ${acs.httpStatus} server=${acs.serverBanner}",
                                protocol = "TR-069/CWMP"
                            ),
                            onRecoveryAction = { action ->
                                if (action == RecoveryAction.RETRY) viewModel.probeTr069()
                            }
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    Card(colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(text = "HTTP ${acs.httpStatus}", color = colors.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                                Spacer(modifier = Modifier.weight(1f))
                                NocStatusBadge(
                                    status = if (acs.isCwmpActive) NocStatus.HEALTHY else NocStatus.CRITICAL,
                                    label = if (acs.isCwmpActive) "CWMP ACS ACTIVE" else "UNREACHABLE"
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(text = "Server: ${acs.serverBanner ?: "Unknown"}", color = colors.textSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }
        }
    }
}
