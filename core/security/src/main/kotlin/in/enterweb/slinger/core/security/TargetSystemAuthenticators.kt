package `in`.enterweb.slinger.core.security

import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SshAuthenticator @Inject constructor(private val vault: CredentialVault) {
    suspend fun getEd25519PrivateKey(host: String): String? {
        return vault.getSecret("ssh_key_$host")
    }
}

@Singleton
class ActiveDirectoryAuthenticator @Inject constructor(private val vault: CredentialVault) {
    suspend fun getLdapCredentials(): Pair<String, String>? {
        val user = vault.getSecret("ad_user") ?: return null
        val pass = vault.getSecret("ad_pass") ?: return null
        return Pair(user, pass)
    }
}

@Singleton
class OkHttpApiAuthenticator @Inject constructor(private val vault: CredentialVault) {
    // OkHttp Interceptor implementation injected into DI
    suspend fun injectBearerToken(serviceName: String): String {
        return "Bearer ${vault.getSecret("api_token_$serviceName") ?: "unauthorized"}"
    }
}

@Singleton
class MTlsCertificateManager @Inject constructor(private val vault: CredentialVault) {
    suspend fun getClientCertificate(): ByteArray? {
        val b64 = vault.getSecret("mtls_client_cert") ?: return null
        return java.util.Base64.getDecoder().decode(b64)
    }
}
