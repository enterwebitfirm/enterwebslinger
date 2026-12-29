package `in`.enterweb.slinger.feature.auth

import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LockReset
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogWindowProvider
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChangePassphraseSheet(
    onChangePassphrase: suspend (CharArray, CharArray) -> Boolean,
    onDismiss: () -> Unit,
) {
    val colors = LocalSlingerGlassColors.current
    val scope = rememberCoroutineScope()

    var currentPassphrase by remember { mutableStateOf("") }
    var newPassphrase by remember { mutableStateOf("") }
    var confirmNewPassphrase by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var successMessage by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            currentPassphrase = ""
            newPassphrase = ""
            confirmNewPassphrase = ""
        }
    }

    val strengthScore = calculatePasswordStrength(newPassphrase)
    val (strengthLabel, strengthColor) = when {
        newPassphrase.isEmpty() -> "" to Color.Transparent
        strengthScore <= 1 -> "WEAK" to colors.accentRed
        strengthScore == 2 -> "FAIR" to colors.accentAmber
        strengthScore == 3 -> "STRONG" to colors.accentCyan
        else -> "VERY STRONG" to colors.accentEmerald
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceGlassElevated,
    ) {
        val view = LocalView.current
        SideEffect {
            (view.parent as? DialogWindowProvider)?.window?.setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE,
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.LockReset,
                    contentDescription = null,
                    tint = colors.accentCyan,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "CHANGE MASTER PASSPHRASE",
                    color = colors.accentCyan,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                )
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Re-wraps the Vault Master DEK with a new salted PBKDF2 KEK without affecting stored credentials.",
                color = colors.textSecondary,
                fontSize = 11.sp,
            )

            Spacer(modifier = Modifier.height(16.dp))

            if (errorMessage != null) {
                Text(
                    text = errorMessage ?: "",
                    color = colors.accentRed,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }

            if (successMessage != null) {
                Text(
                    text = successMessage ?: "",
                    color = colors.accentEmerald,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }

            val pwKeyboard = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false)

            OutlinedTextField(
                value = currentPassphrase,
                onValueChange = { currentPassphrase = it; errorMessage = null },
                label = { Text("Current Master Passphrase") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = pwKeyboard,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = newPassphrase,
                onValueChange = { newPassphrase = it; errorMessage = null },
                label = { Text("New Master Passphrase (min 8 chars)") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = pwKeyboard,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            if (newPassphrase.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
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

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = confirmNewPassphrase,
                onValueChange = { confirmNewPassphrase = it; errorMessage = null },
                label = { Text("Confirm New Passphrase") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = pwKeyboard,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(20.dp))

            Button(
                onClick = {
                    if (newPassphrase == currentPassphrase) {
                        errorMessage = "New passphrase must differ from current passphrase."
                        return@Button
                    }
                    isLoading = true
                    errorMessage = null
                    val curChars = currentPassphrase.toCharArray()
                    val newChars = newPassphrase.toCharArray()
                    scope.launch {
                        val success = onChangePassphrase(curChars, newChars)
                        isLoading = false
                        currentPassphrase = ""
                        newPassphrase = ""
                        confirmNewPassphrase = ""
                        if (success) {
                            successMessage = "Master Passphrase changed successfully! Vault DEK re-wrapped."
                        } else {
                            errorMessage = "Failed to change passphrase. Verify your current passphrase."
                        }
                    }
                },
                enabled = !isLoading && currentPassphrase.isNotBlank() &&
                        newPassphrase.length >= 8 && newPassphrase == confirmNewPassphrase,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accentEmerald,
                    contentColor = colors.onAccent,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        color = colors.onAccent,
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("RE-WRAPPING VAULT DEK...", fontWeight = FontWeight.Bold)
                } else {
                    Icon(
                        imageVector = Icons.Default.Key,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "UPDATE & RE-WRAP VAULT DEK",
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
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
