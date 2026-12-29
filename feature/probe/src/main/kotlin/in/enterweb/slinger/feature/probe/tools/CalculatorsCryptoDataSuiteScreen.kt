package `in`.enterweb.slinger.feature.probe.tools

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Key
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.components.SecureScreenEffect
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors

@Composable
fun CalculatorsCryptoDataSuiteScreen(
    modifier: Modifier = Modifier,
    viewModel: CalculatorsCryptoViewModel = hiltViewModel()
) {
    val colors = LocalSlingerGlassColors.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    SecureScreenEffect()

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .padding(16.dp)
    ) {
        Text(
            text = "CALCULATORS, OPTICAL SOR & CRYPTO SUITE",
            color = colors.accentCyan,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "IPv4/v6 subnetting, tunnel MSS clamp, OTDR .sor parser, BouncyCastle PKI & TOTP/JWT",
            color = colors.textSecondary,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(10.dp))

        TabRow(
            selectedTabIndex = state.selectedTab.ordinal,
            containerColor = colors.surfaceGlassElevated,
            contentColor = colors.accentCyan
        ) {
            Tab(selected = state.selectedTab == CalculatorSuiteTab.SUBNETS_TUNNELS, onClick = { viewModel.setTab(CalculatorSuiteTab.SUBNETS_TUNNELS) }, text = { Text("SUBNET/TUNNEL", fontFamily = FontFamily.Monospace, fontSize = 11.sp) })
            Tab(selected = state.selectedTab == CalculatorSuiteTab.OPTICAL_OTDR, onClick = { viewModel.setTab(CalculatorSuiteTab.OPTICAL_OTDR) }, text = { Text("OPTICAL .SOR", fontFamily = FontFamily.Monospace, fontSize = 11.sp) })
            Tab(selected = state.selectedTab == CalculatorSuiteTab.PKI_CRYPTO, onClick = { viewModel.setTab(CalculatorSuiteTab.PKI_CRYPTO) }, text = { Text("PKI & CRYPTO", fontFamily = FontFamily.Monospace, fontSize = 11.sp) })
        }

        Spacer(modifier = Modifier.height(12.dp))

        when (state.selectedTab) {
            CalculatorSuiteTab.SUBNETS_TUNNELS -> {
                Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    Text("IPv4 CIDR / VLSM SUBNET CALCULATOR", color = colors.accentCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = state.ipInput,
                            onValueChange = { viewModel.updateIpInput(it) },
                            label = { Text("IPv4 Address") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "/${state.prefixLength}",
                            color = colors.accentCyan,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    Slider(
                        value = state.prefixLength.toFloat(),
                        onValueChange = { viewModel.updatePrefixLength(it.toInt()) },
                        valueRange = 0f..32f,
                        steps = 31,
                        colors = SliderDefaults.colors(thumbColor = colors.accentCyan, activeTrackColor = colors.accentCyan)
                    )

                    if (state.subnetResult != null) {
                        val sub = state.subnetResult!!
                        Card(colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(text = "CIDR: ${sub.cidr}", color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                                    Spacer(modifier = Modifier.weight(1f))
                                    NocStatusBadge(status = NocStatus.HEALTHY, label = "${sub.totalUsableHosts} USABLE HOSTS")
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                SubnetRow("Network Address", sub.networkAddress)
                                SubnetRow("Broadcast Address", sub.broadcastAddress)
                                SubnetRow("Subnet Mask", sub.netmask)
                                SubnetRow("Wildcard Mask", sub.wildcard)
                                SubnetRow("Usable Range", "${sub.firstUsableHost} - ${sub.lastUsableHost}")
                                SubnetRow("Classification", "${sub.ipClass} | ${if (sub.isPrivate) "RFC 1918 Private" else "Public Internet"}")
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    Text("TUNNEL & VPN TCP MSS CLAMPING", color = colors.accentCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("WireGuard", "GRE", "VXLAN", "IPSEC_TUNNEL", "PPPoE").forEach { type ->
                            Box(
                                modifier = Modifier
                                    .background(
                                        if (state.selectedTunnelType == type) colors.accentCyan.copy(alpha = 0.2f) else colors.surfaceGlassElevated,
                                        RoundedCornerShape(4.dp)
                                    )
                                    .border(
                                        1.dp,
                                        if (state.selectedTunnelType == type) colors.accentCyan else colors.borderHairline,
                                        RoundedCornerShape(4.dp)
                                    )
                                    .clickable { viewModel.setTunnelType(type) }
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = type,
                                    color = if (state.selectedTunnelType == type) colors.accentCyan else colors.textSecondary,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    if (state.tunnelMssResult != null) {
                        val t = state.tunnelMssResult!!
                        Spacer(modifier = Modifier.height(8.dp))
                        Card(colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(text = "Tunnel MTU: ${t.mtu} bytes (Overhead: ${t.overheadBytes} bytes)", color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(text = "Recommended IPv4 TCP MSS Clamp: ${t.tcpMssIpv4} bytes", color = colors.accentEmerald, fontSize = 12.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                                Text(text = "Recommended IPv6 TCP MSS Clamp: ${t.tcpMssIpv6} bytes", color = colors.accentCyan, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    Text("MAC ADDRESS OUI & RANDOMIZATION ANALYZER", color = colors.accentCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = state.macInput,
                        onValueChange = { viewModel.updateMacInput(it) },
                        label = { Text("MAC Address (e.g. 00:50:56:12:34:56)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (state.macResult != null) {
                        val m = state.macResult!!
                        Spacer(modifier = Modifier.height(6.dp))
                        Card(colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(text = "Vendor OUI: ${m.vendorOui}", color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(text = "U/L Bit: ${if (m.isLocallyAdministered) "Locally Administered (Randomized MAC)" else "Universally Administered (Hardware Burned-In)"}", color = if (m.isLocallyAdministered) colors.accentAmber else colors.accentEmerald, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                Text(text = "I/G Bit: ${if (m.isMulticast) "Group (Multicast)" else "Individual (Unicast)"}", color = colors.textSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                }
            }

            CalculatorSuiteTab.OPTICAL_OTDR -> {
                Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    Text("OPTICAL FIBER LINK BUDGET & dBm / mW", color = colors.accentCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = state.fiberLengthKm.toString(),
                        onValueChange = { viewModel.updateFiberLength(it.toDoubleOrNull() ?: 10.0) },
                        label = { Text("Fiber Span Length (km)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (state.opticalBudgetResult != null) {
                        val o = state.opticalBudgetResult!!
                        Spacer(modifier = Modifier.height(10.dp))
                        Card(colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(text = "TOTAL LINK LOSS: ${String.format("%.2f", o.totalLossDb)} dB", color = colors.accentAmber, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                                    Spacer(modifier = Modifier.weight(1f))
                                    NocStatusBadge(status = NocStatus.HEALTHY, label = "MARGIN ${o.safetyMarginDb} dB")
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                SubnetRow("Fiber Attenuation (1310nm)", "${String.format("%.2f", o.fiberAttenuationDb)} dB")
                                SubnetRow("Splice Loss (4 splices)", "${String.format("%.2f", o.totalSpliceLossDb)} dB")
                                SubnetRow("Connector Loss (2 pairs)", "${String.format("%.2f", o.totalConnectorLossDb)} dB")
                                SubnetRow("Expected Rx Power", "${String.format("%.2f", o.rxPowerDbm)} dBm (${String.format("%.4f", o.rxPowerMw)} mW)")
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    Text("BELLCORE SR-4731 OTDR .SOR TRACE VIEWER", color = colors.accentCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    Spacer(modifier = Modifier.height(6.dp))

                    if (state.sorTraceResult != null) {
                        val sor = state.sorTraceResult!!
                        Card(colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(text = "Wavelength: ${sor.wavelengthNm}nm | Pulse: ${sor.pulseWidthNs}ns", color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Spacer(modifier = Modifier.weight(1f))
                                    NocStatusBadge(status = NocStatus.HEALTHY, label = "${sor.fiberLengthKm} km")
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text("Key Events Identified (${sor.events.size}):", color = colors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                sor.events.forEach { ev ->
                                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(text = "#${ev.eventNumber} @ ${String.format("%.2f", ev.distanceKm)}km: ", color = colors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                        Text(text = "${ev.eventType} (${ev.eventLossDb}dB, Refl ${ev.reflectanceDb}dB)", color = colors.accentEmerald, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            CalculatorSuiteTab.PKI_CRYPTO -> {
                Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    Text("BOUNCYCASTLE PKI CERTIFICATE & CSR GENERATOR", color = colors.accentCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    Spacer(modifier = Modifier.height(6.dp))

                    OutlinedTextField(
                        value = state.certCommonName,
                        onValueChange = { viewModel.updateCertCommonName(it) },
                        label = { Text("Common Name (CN / FQDN)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { viewModel.generateSelfSignedCert() },
                            enabled = !state.isLoading,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("GENERATE X.509", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                        Button(
                            onClick = { viewModel.generateCsr() },
                            enabled = !state.isLoading,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("GENERATE CSR", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                    }

                    if (state.generatedCert != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Card(colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text("Generated Self-Signed X.509 Certificate (PEM):", color = colors.accentEmerald, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Text(text = state.generatedCert!!.certPem, color = colors.textSecondary, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }

                    if (state.generatedCsr != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Card(colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text("Generated PKCS#10 CSR (PEM):", color = colors.accentCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Text(text = state.generatedCsr!!.csrPem, color = colors.textSecondary, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    Text("RFC 6238 TOTP ONE-TIME PASSWORD GENERATOR", color = colors.accentCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = state.totpSecret,
                            onValueChange = { viewModel.updateTotpSecret(it) },
                            label = { Text("Base32 TOTP Secret") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { viewModel.refreshTotp() }) {
                            Icon(imageVector = Icons.Default.Refresh, contentDescription = "Refresh TOTP", tint = colors.accentCyan)
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Card(colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated), modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Current 6-Digit OTP:", color = colors.textSecondary, fontSize = 12.sp)
                            Spacer(modifier = Modifier.weight(1f))
                            Text(text = state.generatedTotp, color = colors.accentEmerald, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    Text("OFFLINE JWT DECODER", color = colors.accentCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = state.jwtInput,
                        onValueChange = { viewModel.updateJwtInput(it) },
                        label = { Text("Paste JSON Web Token (header.payload.signature)") },
                        modifier = Modifier.fillMaxWidth().height(80.dp)
                    )

                    if (state.decodedJwt != null) {
                        val j = state.decodedJwt!!
                        Spacer(modifier = Modifier.height(6.dp))
                        Card(colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text("Payload Claims:", color = colors.accentCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Text(text = j.payloadJson, color = colors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                if (j.expiration != null) {
                                    Text(text = "Expiry: ${j.expiration} (${if (j.isExpired) "EXPIRED" else "VALID"})", color = if (j.isExpired) colors.accentRed else colors.accentEmerald, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SubnetRow(label: String, value: String) {
    val colors = LocalSlingerGlassColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = "$label:", color = colors.textSecondary, fontSize = 11.sp, modifier = Modifier.weight(0.4f))
        Text(text = value, color = colors.accentEmerald, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(0.6f))
    }
}
