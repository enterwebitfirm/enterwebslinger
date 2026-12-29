package `in`.enterweb.slinger.feature.pulse.tools

import android.widget.Toast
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Route
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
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
fun MacVendorLookupScreen(
    onEntityClick: ((NetworkEntity) -> Unit)? = null,
    modifier: Modifier = Modifier,
    viewModel: MacVendorViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current
    val colors = LocalSlingerGlassColors.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceGlass.copy(alpha = 0.3f))
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        // Title Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Fingerprint,
                contentDescription = null,
                tint = colors.accentCyan,
                modifier = Modifier.size(24.dp)
            )
            Column(modifier = Modifier.padding(start = 8.dp).weight(1f)) {
                Text(
                    text = "ADVANCED MAC & OUI INTELLIGENCE",
                    color = colors.accentCyan,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "IEEE OUI Registry, Bit Analysis, EUI-64 & Multicast Layer-2 Engine",
                    color = colors.textSecondary,
                    fontSize = 11.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Input Card
        Card(
            colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated),
            modifier = Modifier.fillMaxWidth().border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "ENTER HARDWARE / MAC ADDRESS",
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = state.inputMac,
                    onValueChange = { viewModel.onInputChanged(it) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("AA:BB:CC:DD:EE:FF or AABB.CCDD.EEFF", color = colors.textSecondary.copy(alpha = 0.5f)) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        focusedBorderColor = colors.accentCyan,
                        unfocusedBorderColor = colors.borderHairline,
                        focusedContainerColor = colors.surfaceGlass,
                        unfocusedContainerColor = colors.surfaceGlass
                    ),
                    textStyle = androidx.compose.ui.text.TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Presets
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val presets = listOf(
                        "Cisco" to "00:00:0C:4A:12:34",
                        "Apple Private" to "DA:A1:19:8C:3F:2B",
                        "VRRP IPv4" to "00:00:5E:00:01:0A",
                        "STP Multicast" to "01:80:C2:00:00:00",
                        "VMware" to "00:50:56:AB:CD:EF"
                    )
                    presets.forEach { (label, mac) ->
                        SuggestionChip(
                            onClick = { viewModel.onInputChanged(mac) },
                            label = { Text(label, fontSize = 9.sp, fontFamily = FontFamily.Monospace) },
                            colors = SuggestionChipDefaults.suggestionChipColors(
                                containerColor = colors.surfaceGlassElevated,
                                labelColor = colors.textSecondary
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Online fallback checkbox
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = state.allowOnlineFallback,
                        onCheckedChange = { viewModel.setAllowOnlineFallback(it) },
                        colors = CheckboxDefaults.colors(
                            checkedColor = colors.accentCyan,
                            uncheckedColor = colors.textSecondary
                        )
                    )
                    Text(
                        text = "Enable Online API Fallback (when WAN connected)",
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Results Section
        val info = state.vendorInfo
        if (info != null) {
            // 1. Primary Organization & Classification Card
            Card(
                colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated),
                modifier = Modifier.fillMaxWidth().border(1.dp, colors.accentCyan.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ORGANIZATION / VENDOR",
                                color = colors.textSecondary,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = info.vendorName,
                                color = if (info.isLocallyAdministered) colors.accentAmber else colors.accentEmerald,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }

                        IconButton(
                            onClick = {
                                clipboardManager.setText(AnnotatedString(info.vendorName))
                                Toast.makeText(context, "Copied vendor to clipboard", Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Icon(imageVector = Icons.Default.ContentCopy, contentDescription = "Copy", tint = colors.accentCyan)
                        }
                    }

                    val specialDesc = info.specialPurposeDescription
                    if (specialDesc != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.accentCyan.copy(alpha = 0.12f), RoundedCornerShape(6.dp))
                                .border(1.dp, colors.accentCyan.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                                .padding(8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(imageVector = Icons.Default.Route, contentDescription = null, tint = colors.accentCyan, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = specialDesc,
                                    color = colors.accentCyan,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Badges Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        NocStatusBadge(
                            status = if (info.isLocallyAdministered) NocStatus.WARNING else NocStatus.HEALTHY,
                            label = if (info.isLocallyAdministered) "LOCALLY ADMINISTERED" else "GLOBALLY UNIQUE"
                        )
                        NocStatusBadge(
                            status = if (info.isMulticast) NocStatus.WARNING else NocStatus.ACTIVE,
                            label = if (info.isMulticast) "MULTICAST" else "UNICAST"
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    MacDetailRow("IEEE Block Type:", info.ieeeBlockType) {
                        clipboardManager.setText(AnnotatedString(info.ieeeBlockType))
                        Toast.makeText(context, "Copied Block Type", Toast.LENGTH_SHORT).show()
                    }
                    MacDetailRow("OUI Prefix:", info.ouiPrefix) {
                        clipboardManager.setText(AnnotatedString(info.ouiPrefix))
                        Toast.makeText(context, "Copied OUI", Toast.LENGTH_SHORT).show()
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 2. Binary & Bit-Level Breakdown Card
            Card(
                colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated),
                modifier = Modifier.fillMaxWidth().border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "OCTET 0 BIT-LEVEL DECOMPOSITION (b7..b0)",
                        color = colors.accentCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "First Octet (Binary):",
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = info.firstOctetBinary.chunked(4).joinToString(" "),
                            color = colors.accentCyan,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    MacDetailRow("Bit 0 (I/G):", info.bit0IgText) {}
                    MacDetailRow("Bit 1 (U/L):", info.bit1UlText) {}

                    val randDetail = info.randomizationDetail
                    if (randDetail != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.accentAmber.copy(alpha = 0.12f), RoundedCornerShape(6.dp))
                                .border(1.dp, colors.accentAmber.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                                .padding(8.dp)
                        ) {
                            Text(
                                text = randDetail,
                                color = colors.accentAmber,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 3. Protocol & Canonical Format Conversions Card
            Card(
                colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated),
                modifier = Modifier.fillMaxWidth().border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "CANONICAL ADDRESS FORMATS",
                        color = colors.accentCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    MacDetailRow("Colon Format:", info.colonFormat) {
                        clipboardManager.setText(AnnotatedString(info.colonFormat))
                        Toast.makeText(context, "Copied Colon MAC", Toast.LENGTH_SHORT).show()
                    }
                    MacDetailRow("Hyphen Format:", info.hyphenFormat) {
                        clipboardManager.setText(AnnotatedString(info.hyphenFormat))
                        Toast.makeText(context, "Copied Hyphen MAC", Toast.LENGTH_SHORT).show()
                    }
                    MacDetailRow("Cisco Dot-Notation:", info.ciscoFormat) {
                        clipboardManager.setText(AnnotatedString(info.ciscoFormat))
                        Toast.makeText(context, "Copied Cisco MAC", Toast.LENGTH_SHORT).show()
                    }
                    MacDetailRow("Bare Uppercase:", info.bareUpperFormat) {
                        clipboardManager.setText(AnnotatedString(info.bareUpperFormat))
                        Toast.makeText(context, "Copied Bare Upper", Toast.LENGTH_SHORT).show()
                    }
                    MacDetailRow("Bare Lowercase:", info.bareLowerFormat) {
                        clipboardManager.setText(AnnotatedString(info.bareLowerFormat))
                        Toast.makeText(context, "Copied Bare Lower", Toast.LENGTH_SHORT).show()
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 4. IPv6 EUI-64 & Multicast Layer-2 Mappings
            Card(
                colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated),
                modifier = Modifier.fillMaxWidth().border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "IPV6 EUI-64 & MULTICAST ADDRESSING",
                        color = colors.accentCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    MacDetailRow("IPv6 Link-Local:", info.derivedEui64Ipv6) {
                        clipboardManager.setText(AnnotatedString(info.derivedEui64Ipv6))
                        Toast.makeText(context, "Copied Link-Local IPv6", Toast.LENGTH_SHORT).show()
                    }
                    MacDetailRow("EUI-64 Interface ID:", info.eui64InterfaceId) {
                        clipboardManager.setText(AnnotatedString(info.eui64InterfaceId))
                        Toast.makeText(context, "Copied Interface ID", Toast.LENGTH_SHORT).show()
                    }
                    Text(
                        text = "Step: ${info.eui64BitFlipStep}",
                        color = colors.textSecondary,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(vertical = 2.dp)
                    )

                    Spacer(modifier = Modifier.height(6.dp))
                    MacDetailRow("Solicited-Node Multicast:", info.solicitedNodeMulticast) {
                        clipboardManager.setText(AnnotatedString(info.solicitedNodeMulticast))
                        Toast.makeText(context, "Copied Solicited-Node IPv6", Toast.LENGTH_SHORT).show()
                    }
                    MacDetailRow("Ethernet Multicast MAC:", info.ethernetMulticastMapping) {
                        clipboardManager.setText(AnnotatedString(info.ethernetMulticastMapping))
                        Toast.makeText(context, "Copied Ethernet Multicast MAC", Toast.LENGTH_SHORT).show()
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Entity Chaining Chip
                    if (onEntityClick != null) {
                        EntityChip(
                            entity = NetworkEntity.MacAddress(info.normalizedMac, info.vendorName),
                            onClick = onEntityClick
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MacDetailRow(label: String, value: String, onCopy: () -> Unit) {
    val colors = LocalSlingerGlassColors.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = colors.textSecondary,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.weight(0.42f)
        )
        Text(
            text = value,
            color = colors.textPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.weight(0.58f)
        )
        IconButton(onClick = onCopy, modifier = Modifier.size(24.dp)) {
            Icon(imageVector = Icons.Default.ContentCopy, contentDescription = "Copy", tint = colors.accentCyan, modifier = Modifier.size(13.dp))
        }
    }
}
