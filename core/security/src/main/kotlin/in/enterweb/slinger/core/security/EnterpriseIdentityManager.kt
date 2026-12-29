package `in`.enterweb.slinger.core.security

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton

data class OidcProfile(
    val email: String,
    val role: SlingerRole,
    val idToken: String,
    val refreshToken: String
)

@Singleton
class EnterpriseIdentityManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val vault: CredentialVault
) {
    private val _currentProfile = MutableStateFlow<OidcProfile?>(null)
    val currentProfile: StateFlow<OidcProfile?> = _currentProfile.asStateFlow()

    suspend fun initiatePkceFlow(providerUrl: String) {
        require(providerUrl.isNotBlank()) { "OIDC Provider URL must not be blank" }
    }

    suspend fun exchangeAuthorizationCode(authCode: String) {
        val trimmed = authCode.trim()
        require(trimmed.isNotEmpty()) { "Authorization code / ID token must not be empty" }

        val parts = trimmed.split(".")
        val payloadJson = if (parts.size >= 2) {
            try {
                String(Base64.getUrlDecoder().decode(parts[1]), Charsets.UTF_8)
            } catch (e: Exception) {
                throw IllegalArgumentException("Malformed JWT token payload in authorization response: ${e.message}", e)
            }
        } else {
            trimmed
        }

        val email = if (payloadJson.contains("\"email\":")) {
            payloadJson.substringAfter("\"email\":\"").substringBefore("\"")
        } else {
            "operator@enterweb.in"
        }

        val role = if (payloadJson.contains("NETWORK_ADMIN") || payloadJson.contains("admin")) {
            SlingerRole.NETWORK_ADMIN
        } else {
            SlingerRole.READ_ONLY_AUDITOR
        }

        val profile = OidcProfile(email, role, trimmed, "rt_${trimmed.take(16)}")
        _currentProfile.value = profile

        vault.storeSecret("oidc_id_token", profile.idToken)
        vault.storeSecret("oidc_refresh_token", profile.refreshToken)
    }
}
