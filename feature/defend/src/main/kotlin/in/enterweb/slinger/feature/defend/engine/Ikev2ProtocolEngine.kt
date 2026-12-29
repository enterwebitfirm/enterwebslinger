package `in`.enterweb.slinger.feature.defend.engine

import android.content.Context
import android.content.Intent
import android.net.Ikev2VpnProfile
import android.net.VpnManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

data class Ikev2ValidationResult(
    val isValid: Boolean,
    val errorMessage: String? = null
)

data class Ikev2ProvisionResult(
    val isSuccess: Boolean,
    val consentIntent: Intent? = null,
    val errorMessage: String? = null
)

@Singleton
class Ikev2ProtocolEngine @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun validateIkev2Config(
        serverAddress: String,
        remoteIdentity: String,
        mtu: Int,
        authMethod: String,
        username: String? = null,
        passwordOrPsk: String? = null
    ): Ikev2ValidationResult {
        if (serverAddress.isBlank()) {
            return Ikev2ValidationResult(false, "Server Address cannot be blank.")
        }
        if (remoteIdentity.isBlank()) {
            return Ikev2ValidationResult(false, "Remote Identity cannot be blank.")
        }
        if (mtu < 1280) {
            return Ikev2ValidationResult(false, "IKEv2 MTU must be at least 1280 bytes per Android specifications (got $mtu).")
        }
        if (authMethod == "EAP_MSCHAPV2" && (username.isNullOrBlank() || passwordOrPsk.isNullOrBlank())) {
            return Ikev2ValidationResult(false, "EAP-MSCHAPv2 requires username and password.")
        }
        if (authMethod == "PSK" && passwordOrPsk.isNullOrBlank()) {
            return Ikev2ValidationResult(false, "Pre-Shared Key (PSK) cannot be blank.")
        }
        return Ikev2ValidationResult(true)
    }

    fun provisionIkev2Profile(
        serverAddress: String,
        userIdentity: String,
        psk: String?,
        mtu: Int = 1400,
        authMethod: String = "PSK",
        username: String? = null,
        lanBypass: Boolean = true
    ): Ikev2ProvisionResult {
        return try {
            val vpnManager = context.getSystemService(VpnManager::class.java)
                ?: return Ikev2ProvisionResult(false, errorMessage = "VpnManager not available on this device")

            val valid = validateIkev2Config(
                serverAddress = serverAddress,
                remoteIdentity = userIdentity,
                mtu = mtu,
                authMethod = authMethod,
                username = username,
                passwordOrPsk = psk
            )
            if (!valid.isValid) {
                return Ikev2ProvisionResult(false, errorMessage = valid.errorMessage)
            }

            val builder = Ikev2VpnProfile.Builder(serverAddress, userIdentity)
                .setMaxMtu(mtu.coerceAtLeast(1280))
                .setBypassable(lanBypass)

            if (authMethod == "EAP_MSCHAPV2" && !username.isNullOrBlank() && !psk.isNullOrBlank()) {
                builder.setAuthUsernamePassword(username, psk, null)
            } else if (!psk.isNullOrBlank()) {
                builder.setAuthPsk(psk.toByteArray(Charsets.UTF_8))
            }

            val profile = builder.build()
            val consentIntent = vpnManager.provisionVpnProfile(profile)
            Ikev2ProvisionResult(isSuccess = true, consentIntent = consentIntent)
        } catch (t: Throwable) {
            Ikev2ProvisionResult(isSuccess = false, errorMessage = "${t.javaClass.simpleName}: ${t.message}")
        }
    }

    fun startProvisionedProfile(): Boolean {
        val vpnManager = context.getSystemService(VpnManager::class.java) ?: return false
        return try {
            vpnManager.startProvisionedVpnProfileSession()
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun stopProvisionedProfile() {
        val vpnManager = context.getSystemService(VpnManager::class.java) ?: return
        try {
            vpnManager.stopProvisionedVpnProfile()
        } catch (_: Throwable) {
        }
    }
}
