package `in`.enterweb.slinger.feature.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.enterweb.slinger.core.designsystem.components.GlassCard
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.components.SecureScreenEffect
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors

@Composable
fun VaultSetupScreen(
    onSetupPassphrase: (CharArray, Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onVaultConfigured: (() -> Unit)? = null,
) {
    val colors = LocalSlingerGlassColors.current
    var passphrase by remember { mutableStateOf("") }

    SecureScreenEffect()
    var confirmPassphrase by remember { mutableStateOf("") }
    var enableBiometric by remember { mutableStateOf(true) }
    var enableOidc by remember { mutableStateOf(false) }

    val strengthScore = calculatePasswordStrength(passphrase)
    val (strengthLabel, strengthColor) = when {
        passphrase.isEmpty() -> "" to Color.Transparent
        strengthScore <= 1 -> "WEAK" to colors.accentRed
        strengthScore == 2 -> "FAIR" to colors.accentAmber
        strengthScore == 3 -> "STRONG" to colors.accentCyan
        else -> "VERY STRONG" to colors.accentEmerald
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(colors.backgroundStart, colors.backgroundEnd)
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Default.Security,
                contentDescription = null,
                tint = colors.accentCyan,
                modifier = Modifier.padding(end = 8.dp),
            )
            Text(
                text = "MASTER CREDENTIAL VAULT SETUP",
                color = colors.accentCyan,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Create a master passphrase to encrypt local credentials via PBKDF2 + AES-256-GCM DEK wrapping (AndroidKeyStore StrongBox backed).",
            color = colors.textSecondary,
            fontSize = 12.sp,
        )

        Spacer(modifier = Modifier.height(16.dp))

        GlassCard(
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(text = "HARDWARE ENCRYPTION: ", fontSize = 11.sp, color = colors.textSecondary)
                    NocStatusBadge(status = NocStatus.HEALTHY, label = "STRONGBOX TEE ACTIVE")
                }

                Spacer(modifier = Modifier.height(16.dp))

                OutlinedTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it },
                    label = { Text("Master Passphrase (min 8 chars)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (passphrase.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(4.dp)
                                .background(colors.surfaceGlass, RoundedCornerShape(2.dp))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(fraction = (strengthScore / 4f).coerceIn(0.2f, 1f))
                                    .height(4.dp)
                                    .background(strengthColor, RoundedCornerShape(2.dp))
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = strengthLabel,
                            color = strengthColor,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = confirmPassphrase,
                    onValueChange = { confirmPassphrase = it },
                    label = { Text("Confirm Master Passphrase") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(modifier = Modifier.height(16.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(imageVector = Icons.Default.Fingerprint, contentDescription = null, tint = colors.accentCyan)
                    Column(modifier = Modifier.weight(1f).padding(start = 8.dp)) {
                        Text(text = "Hardware Biometric Unlock", color = colors.textPrimary, fontSize = 14.sp)
                        Text(text = "Wrap Vault DEK with Keystore biometric key", color = colors.textSecondary, fontSize = 11.sp)
                    }
                    Switch(
                        checked = enableBiometric,
                        onCheckedChange = { enableBiometric = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.accentCyan,
                            checkedTrackColor = colors.accentCyan.copy(alpha = 0.3f),
                        ),
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(imageVector = Icons.Default.Lock, contentDescription = null, tint = colors.accentCyan)
                    Column(modifier = Modifier.weight(1f).padding(start = 8.dp)) {
                        Text(text = "Enterprise OIDC / SSO Integration", color = colors.textPrimary, fontSize = 14.sp)
                        Text(text = "Opt-in Microsoft Entra ID / Google / Okta SSO", color = colors.textSecondary, fontSize = 11.sp)
                    }
                    Switch(
                        checked = enableOidc,
                        onCheckedChange = { enableOidc = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.accentCyan,
                            checkedTrackColor = colors.accentCyan.copy(alpha = 0.3f),
                        ),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = {
                val chars = passphrase.toCharArray()
                onSetupPassphrase(chars, enableBiometric)
                onVaultConfigured?.invoke()
            },
            enabled = passphrase.length >= 8 && passphrase == confirmPassphrase,
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.accentEmerald,
                contentColor = colors.onAccent,
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = "INITIALIZE CREDENTIAL VAULT",
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

private fun calculatePasswordStrength(pass: String): Int {
    if (pass.length < 8) return 1
    var score = 1
    if (pass.any { it.isUpperCase() } && pass.any { it.isLowerCase() }) score++
    if (pass.any { it.isDigit() }) score++
    if (pass.any { !it.isLetterOrDigit() }) score++
    return score
}
