package `in`.enterweb.slinger

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import `in`.enterweb.slinger.core.designsystem.theme.SlingerTheme
import `in`.enterweb.slinger.core.designsystem.theme.ThemeMode
import `in`.enterweb.slinger.core.designsystem.theme.ThemePreferencesManager
import `in`.enterweb.slinger.core.security.AuthSessionManager
import `in`.enterweb.slinger.core.security.AuthState
import `in`.enterweb.slinger.feature.auth.LockScreen
import `in`.enterweb.slinger.feature.auth.VaultSetupScreen
import `in`.enterweb.slinger.shell.SlingerAdaptiveShell
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    @Inject
    lateinit var authSessionManager: AuthSessionManager

    @Inject
    lateinit var themePreferencesManager: ThemePreferencesManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Enable edge-to-edge layout for modern gesture navigation
        enableEdgeToEdge()

        // FLAG_SECURE is scoped strictly to sensitive screens via SecureScreenEffect()
        // and dialog windows (BiometricWriteGateModal, ChangePassphraseSheet).

        setContent {
            val themeMode by themePreferencesManager.themeMode.collectAsState()
            val blurIntensity by themePreferencesManager.blurIntensity.collectAsState()
            val systemInDark = isSystemInDarkTheme()

            val isDark = when (themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> systemInDark
            }

            // Dynamically manage status & navigation bar appearance for crisp contrast
            DisposableEffect(isDark) {
                val windowInsetsController = WindowCompat.getInsetsController(window, window.decorView)
                windowInsetsController.isAppearanceLightStatusBars = !isDark
                windowInsetsController.isAppearanceLightNavigationBars = !isDark
                onDispose {}
            }

            SlingerTheme(themeMode = themeMode, blurIntensity = blurIntensity) {
                val authState by authSessionManager.authState.collectAsState()
                var errorMessage by remember { mutableStateOf<String?>(null) }

                when (val state = authState) {
                    is AuthState.Lockout -> {
                        LockScreen(
                            onUnlockBiometric = {},
                            onUnlockPassphrase = {},
                            errorMessage = "LOCKOUT ACTIVE: Try again in ${state.remainingSeconds} seconds.",
                            isLockedOut = true
                        )
                    }
                    is AuthState.Uninitialized -> {
                        VaultSetupScreen(
                            onSetupPassphrase = { passphrase, enableBiometrics ->
                                lifecycleScope.launch {
                                    authSessionManager.setupMasterPassphrase(passphrase, enableBiometrics)
                                }
                            }
                        )
                    }
                    is AuthState.Locked -> {
                        LockScreen(
                            onUnlockBiometric = {
                                showBiometricPrompt(
                                    onError = { msg -> errorMessage = msg },
                                    onSuccess = { errorMessage = null }
                                )
                            },
                            onUnlockPassphrase = { passphrase ->
                                lifecycleScope.launch {
                                    val success = authSessionManager.unlockWithPassphrase(passphrase.toCharArray())
                                    if (!success) {
                                        errorMessage = "Invalid Master Passphrase!"
                                    } else {
                                        errorMessage = null
                                    }
                                }
                            },
                            errorMessage = errorMessage
                        )
                    }
                    is AuthState.Unlocked -> {
                        SlingerAdaptiveShell()
                    }
                }
            }
        }
    }

    private fun showBiometricPrompt(
        onError: (String) -> Unit,
        onSuccess: () -> Unit
    ) {
        val executor = ContextCompat.getMainExecutor(this)
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock Enterweb Slinger Vault")
            .setSubtitle("Authenticate via Biometrics or Device PIN/Passcode")
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
            .build()

        val biometricPrompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    lifecycleScope.launch {
                        authSessionManager.unlockWithBiometrics()
                        onSuccess()
                    }
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    if (errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                        errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                        errorCode != BiometricPrompt.ERROR_CANCELED
                    ) {
                        onError(errString.toString())
                    }
                }

                override fun onAuthenticationFailed() {
                    super.onAuthenticationFailed()
                    onError("Biometric authentication failed. Try again or enter master passphrase.")
                }
            }
        )

        biometricPrompt.authenticate(promptInfo)
    }
}
