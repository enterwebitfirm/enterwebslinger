package `in`.enterweb.slinger.core.network.ssh

import com.hierynomus.sshj.transport.cipher.BlockCiphers
import com.hierynomus.sshj.transport.cipher.ChachaPolyCiphers
import com.hierynomus.sshj.transport.cipher.GcmCiphers
import com.hierynomus.sshj.transport.kex.DHGroups
import `in`.enterweb.slinger.core.data.local.HostKeyFingerprintDao
import `in`.enterweb.slinger.core.data.local.HostKeyFingerprintEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import net.schmizz.sshj.DefaultConfig
import net.schmizz.sshj.SSHClient
import net.schmizz.sshj.common.Factory
import net.schmizz.sshj.common.SecurityUtils
import net.schmizz.sshj.connection.channel.direct.LocalPortForwarder
import net.schmizz.sshj.connection.channel.direct.Parameters
import net.schmizz.sshj.connection.channel.forwarded.RemotePortForwarder
import net.schmizz.sshj.transport.cipher.Cipher
import net.schmizz.sshj.transport.kex.Curve25519SHA256
import net.schmizz.sshj.transport.kex.DHGexSHA1
import net.schmizz.sshj.transport.kex.DHGexSHA256
import net.schmizz.sshj.transport.kex.ECDHNistP
import net.schmizz.sshj.transport.kex.KeyExchange
import net.schmizz.sshj.transport.verification.HostKeyVerifier
import net.schmizz.sshj.userauth.method.AuthKeyboardInteractive
import net.schmizz.sshj.userauth.method.ChallengeResponseProvider
import net.schmizz.sshj.userauth.password.Resource
import java.io.Closeable
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.security.PublicKey

sealed interface HostKeyVerificationResult {
    data object Trusted : HostKeyVerificationResult
    data class NewKeyAccepted(val fingerprint: String) : HostKeyVerificationResult
    data class MismatchWarning(val expectedFingerprint: String, val actualFingerprint: String) : HostKeyVerificationResult
}

data class PortForwardSession(
    val tunnelId: String,
    val type: String,
    val bindPort: Int,
    val targetHost: String,
    val targetPort: Int,
    val serverSocket: ServerSocket?,
    val forwarder: LocalPortForwarder?,
    val job: Job,
    val socksServer: Socks5ProxyServer? = null
) : Closeable {
    override fun close() {
        try { serverSocket?.close() } catch (_: Exception) {}
        try { forwarder?.close() } catch (_: Exception) {}
        try { socksServer?.close() } catch (_: Exception) {}
        job.cancel()
    }
}

object SshConfigurationBuilder {

    /**
     * Instantiates an SSHClient with BouncyCastle initialization and modern/legacy cipher suites.
     */
    fun createClient(legacyCompatibility: Boolean = false): SSHClient {
        BouncyCastleSecurityProvider.ensureInitialized()
        val config = DefaultConfig()

        if (legacyCompatibility) {
            // Prioritize legacy KEX and ciphers for Cisco 12.x/15.x, ASA 8.x/9.x, and older HP/Aruba switches
            val legacyKex = listOf<Factory.Named<KeyExchange>>(
                DHGroups.Group14SHA1(),
                DHGroups.Group1SHA1(),
                DHGexSHA1.Factory(),
                Curve25519SHA256.Factory(),
                DHGexSHA256.Factory(),
                DHGroups.Group14SHA256(),
                ECDHNistP.Factory256()
            )
            config.setKeyExchangeFactories(legacyKex)

            val legacyCiphers = listOf<Factory.Named<Cipher>>(
                BlockCiphers.AES128CBC(),
                BlockCiphers.AES256CBC(),
                BlockCiphers.TripleDESCBC(),
                BlockCiphers.AES128CTR(),
                BlockCiphers.AES256CTR(),
                GcmCiphers.AES128GCM(),
                GcmCiphers.AES256GCM()
            )
            config.setCipherFactories(legacyCiphers)
        } else {
            // Modern Enterprise Profile: Curve25519, ChaCha20, AES-GCM
            val modernKex = listOf<Factory.Named<KeyExchange>>(
                Curve25519SHA256.Factory(),
                Curve25519SHA256.FactoryLibSsh(),
                DHGexSHA256.Factory(),
                ECDHNistP.Factory256(),
                ECDHNistP.Factory384(),
                ECDHNistP.Factory521(),
                DHGroups.Group16SHA512(),
                DHGroups.Group14SHA256()
            )
            config.setKeyExchangeFactories(modernKex)

            val modernCiphers = listOf<Factory.Named<Cipher>>(
                ChachaPolyCiphers.CHACHA_POLY_OPENSSH(),
                GcmCiphers.AES256GCM(),
                GcmCiphers.AES128GCM(),
                BlockCiphers.AES256CTR(),
                BlockCiphers.AES128CTR()
            )
            config.setCipherFactories(modernCiphers)
        }

        val client = SSHClient(config)
        client.connection.keepAlive.keepAliveInterval = 15
        client.timeout = 10_000
        client.connectTimeout = 10_000
        return client
    }

    /**
     * Builds a Room-persisted Trust-On-First-Use (TOFU) HostKeyVerifier.
     */
    fun createTofuVerifier(
        hostKeyFingerprintDao: HostKeyFingerprintDao?,
        onMitmWarning: ((expected: String, actual: String) -> Boolean)? = null
    ): HostKeyVerifier {
        return object : HostKeyVerifier {
            override fun verify(hostname: String, portNumber: Int, key: PublicKey): Boolean {
                val hostPort = "$hostname:$portNumber"
                val actualFp = SecurityUtils.getFingerprint(key)
                val algo = key.algorithm ?: "UNKNOWN"

                if (hostKeyFingerprintDao == null) {
                    return false
                }

                return runBlocking(Dispatchers.IO) {
                    val existing = hostKeyFingerprintDao.getByHostPort(hostPort)
                    if (existing == null) {
                        // Trust on first use
                        hostKeyFingerprintDao.insertOrUpdate(
                            HostKeyFingerprintEntity(
                                hostPort = hostPort,
                                fingerprint = actualFp,
                                keyAlgorithm = algo,
                                firstSeenEpochMs = System.currentTimeMillis(),
                                lastSeenEpochMs = System.currentTimeMillis(),
                                isTrusted = true
                            )
                        )
                        `in`.enterweb.slinger.core.security.logging.SlingerLogger.i(
                            "OPERATE", "SSH_TOFU", "Trusted new host key for $hostPort ($algo)", "SSH"
                        )
                        true
                    } else if (existing.fingerprint == actualFp) {
                        hostKeyFingerprintDao.insertOrUpdate(
                            existing.copy(lastSeenEpochMs = System.currentTimeMillis())
                        )
                        true
                    } else {
                        // Potential MITM Attack! Host key mismatch
                        `in`.enterweb.slinger.core.security.logging.SlingerLogger.e(
                            "OPERATE", "SSH_TOFU",
                            "Host key MISMATCH for $hostPort (expected=${existing.fingerprint.take(24)}..., actual=${actualFp.take(24)}...)",
                            "SSH", errorCode = "ERR_SSH_HOST_KEY_MISMATCH"
                        )
                        val allowOverride = onMitmWarning?.invoke(existing.fingerprint, actualFp) ?: false
                        if (allowOverride) {
                            `in`.enterweb.slinger.core.security.logging.SlingerLogger.w(
                                "OPERATE", "SSH_TOFU", "Operator approved host key update for $hostPort", "SSH"
                            )
                            hostKeyFingerprintDao.insertOrUpdate(
                                existing.copy(
                                    fingerprint = actualFp,
                                    keyAlgorithm = algo,
                                    lastSeenEpochMs = System.currentTimeMillis()
                                )
                            )
                            true
                        } else {
                            false
                        }
                    }
                }
            }

            override fun findExistingAlgorithms(hostname: String, portNumber: Int): List<String> = emptyList()
        }
    }

    /**
     * Creates an AuthKeyboardInteractive handler for PAM, Cisco enable, and MFA OTP prompts.
     */
    fun createKeyboardInteractiveAuth(
        passwordProvider: (prompt: String) -> CharArray
    ): AuthKeyboardInteractive {
        return AuthKeyboardInteractive(object : ChallengeResponseProvider {
            override fun getSubmethods(): List<String> = emptyList()

            override fun init(resource: Resource<*>?, name: String?, instruction: String?) {}

            override fun getResponse(prompt: String, echo: Boolean): CharArray {
                return passwordProvider(prompt)
            }

            override fun shouldRetry(): Boolean = false
        })
    }

    /**
     * Sets up local port forwarding (-L localBindPort:targetHost:targetPort).
     */
    fun startLocalPortForwarding(
        client: SSHClient,
        localBindPort: Int,
        targetHost: String,
        targetPort: Int,
        scope: CoroutineScope
    ): PortForwardSession {
        val serverSocket = ServerSocket(localBindPort, 50, java.net.InetAddress.getByName("127.0.0.1"))
        val tunnelId = "fwd-local-$localBindPort-$targetHost:$targetPort"
        val params = Parameters("127.0.0.1", localBindPort, targetHost, targetPort)
        val forwarder = client.newLocalPortForwarder(params, serverSocket)

        val job = scope.launch(Dispatchers.IO) {
            try {
                forwarder.listen()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                `in`.enterweb.slinger.core.security.logging.SlingerLogger.w(
                    "OPERATE", "SshPortForward", "Local forward $tunnelId closed: ${e.message}", "SSH"
                )
            }
        }

        return PortForwardSession(
            tunnelId = tunnelId,
            type = "LOCAL",
            bindPort = localBindPort,
            targetHost = targetHost,
            targetPort = targetPort,
            serverSocket = serverSocket,
            forwarder = forwarder,
            job = job
        )
    }

    /**
     * Sets up remote port forwarding (-R remotePort:localHost:localPort).
     */
    fun startRemotePortForwarding(
        client: SSHClient,
        remotePort: Int,
        localHost: String,
        localPort: Int,
        scope: CoroutineScope
    ): PortForwardSession {
        val tunnelId = "fwd-remote-$remotePort-$localHost:$localPort"
        val params = RemotePortForwarder.Forward(remotePort)

        val job = scope.launch(Dispatchers.IO) {
            try {
                client.remotePortForwarder.bind(
                    params,
                    net.schmizz.sshj.connection.channel.forwarded.SocketForwardingConnectListener(
                        InetSocketAddress(localHost, localPort)
                    )
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                `in`.enterweb.slinger.core.security.logging.SlingerLogger.w(
                    "OPERATE", "SshPortForward", "Remote forward $tunnelId failed: ${e.message}", "SSH"
                )
            }
        }

        return PortForwardSession(
            tunnelId = tunnelId,
            type = "REMOTE",
            bindPort = remotePort,
            targetHost = localHost,
            targetPort = localPort,
            serverSocket = null,
            forwarder = null,
            job = job
        )
    }

    /**
     * Sets up Dynamic SOCKS5 Proxy (-D 127.0.0.1:localPort).
     */
    fun startSocks5Proxy(
        client: SSHClient,
        localPort: Int,
        scope: CoroutineScope
    ): PortForwardSession {
        val tunnelId = "fwd-socks5-$localPort"
        val socksServer = Socks5ProxyServer(localPort, client, scope)
        socksServer.start()

        val job = Job()

        return PortForwardSession(
            tunnelId = tunnelId,
            type = "DYNAMIC_SOCKS5",
            bindPort = localPort,
            targetHost = "SOCKS5",
            targetPort = localPort,
            serverSocket = null,
            forwarder = null,
            job = job,
            socksServer = socksServer
        )
    }
}
