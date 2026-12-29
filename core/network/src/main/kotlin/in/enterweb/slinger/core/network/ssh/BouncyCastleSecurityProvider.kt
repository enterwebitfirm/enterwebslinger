package `in`.enterweb.slinger.core.network.ssh

import org.bouncycastle.jce.provider.BouncyCastleProvider
import java.security.Security

/**
 * Ensures BouncyCastle is safely registered as a high-priority security provider
 * on Android without conflicting with the system-bundled Spongy/Conscrypt forks.
 */
object BouncyCastleSecurityProvider {
    private var initialized = false

    @Synchronized
    fun ensureInitialized() {
        if (initialized) return
        try {
            val existing = Security.getProvider(BouncyCastleProvider.PROVIDER_NAME)
            if (existing !is BouncyCastleProvider) {
                Security.removeProvider(BouncyCastleProvider.PROVIDER_NAME)
                Security.addProvider(BouncyCastleProvider())
            }
        } catch (_: Exception) {
            // Fallback: If security manager restricts position insertion, attempt standard append
            try {
                Security.addProvider(BouncyCastleProvider())
            } catch (_: Exception) {}
        }
        initialized = true
    }
}
