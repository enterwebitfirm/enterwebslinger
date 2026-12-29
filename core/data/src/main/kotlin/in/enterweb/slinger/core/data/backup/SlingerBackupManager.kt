package `in`.enterweb.slinger.core.data.backup

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import `in`.enterweb.slinger.core.data.local.HostProfileDao
import `in`.enterweb.slinger.core.data.local.HostProfileEntity
import `in`.enterweb.slinger.core.data.local.HostWatchDao
import `in`.enterweb.slinger.core.data.local.HostWatchTargetEntity
import `in`.enterweb.slinger.core.data.local.RunbookDao
import `in`.enterweb.slinger.core.data.local.RunbookEntity
import `in`.enterweb.slinger.core.data.local.SpeedTestDao
import `in`.enterweb.slinger.core.data.local.SpeedTestResultEntity
import `in`.enterweb.slinger.core.data.local.VaultCredentialDao
import `in`.enterweb.slinger.core.data.local.WorkspaceDao
import `in`.enterweb.slinger.core.data.local.WorkspaceEntity
import `in`.enterweb.slinger.core.security.CredentialType
import `in`.enterweb.slinger.core.security.CredentialVault
import `in`.enterweb.slinger.core.security.VaultCredential
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class SlingerBackupHeader(
    val magic: String = MAGIC_SLGRBK1,
    val formatVersion: Int = 1,
    val kdf: String = "Argon2id",
    val saltBase64: String,
    val nonceBase64: String,
    val createdAtEpochMs: Long,
    val workspaceCount: Int,
    val includesVaultSecrets: Boolean,
    val includesFloorplans: Boolean = false
) {
    companion object {
        const val MAGIC_SLGRBK1 = "SLGRBK1"
    }
}

@Serializable
data class BackupWorkspaceDto(
    val id: String,
    val name: String,
    val clientCode: String,
    val subnetHint: String? = null,
    val colorHex: Long = 0xFF00E5FF,
    val notes: String = "",
    val createdAt: Long,
    val isDefault: Boolean = false
)

@Serializable
data class BackupHostProfileDto(
    val ipAddress: String,
    val macAddress: String?,
    val nickname: String?,
    val vendor: String?,
    val lastSeenEpochMs: Long,
    val isFavorite: Boolean = false,
    val workspaceId: String
)

@Serializable
data class BackupRunbookDto(
    val runbookId: String,
    val title: String,
    val description: String,
    val stepsJson: String,
    val createdAtEpochMs: Long,
    val workspaceId: String
)

@Serializable
data class BackupHostWatchDto(
    val id: String,
    val name: String,
    val target: String,
    val protocol: String,
    val port: Int = 80,
    val uptimePercent: Float = 100f,
    val totalChecks: Int = 0,
    val successfulChecks: Int = 0,
    val lastLatencyMs: Long = 0,
    val isUp: Boolean = true,
    val lastCheckedEpochMs: Long = 0,
    val workspaceId: String
)

@Serializable
data class BackupSpeedTestDto(
    val timestampEpochMs: Long,
    val downloadMbps: Float,
    val uploadMbps: Float,
    val unloadedLatencyMs: Int,
    val downloadLoadedLatencyMs: Int,
    val uploadLoadedLatencyMs: Int,
    val deltaMs: Int,
    val grade: String,
    val publicIp: String?,
    val ispName: String?,
    val asn: String?,
    val location: String?,
    val networkInterface: String,
    val jitterMs: Float,
    val packetLossPercent: Float,
    val workspaceId: String
)

@Serializable
data class BackupCredentialDto(
    val id: String,
    val type: String,
    val title: String,
    val username: String?,
    val targetHost: String?,
    val createdAtEpochMs: Long,
    val lastUsedEpochMs: Long?,
    val workspaceId: String,
    val isGlobal: Boolean,
    val secretPayloadBase64: String? = null
)

@Serializable
data class SlingerBackupPayload(
    val workspaces: List<BackupWorkspaceDto>,
    val hostProfiles: List<BackupHostProfileDto>,
    val runbooks: List<BackupRunbookDto>,
    val hostWatchTargets: List<BackupHostWatchDto>,
    val speedTestResults: List<BackupSpeedTestDto>,
    val credentials: List<BackupCredentialDto>
)

data class BackupPreview(
    val header: SlingerBackupHeader,
    val payload: SlingerBackupPayload,
    val workspaceCount: Int,
    val hostsCount: Int,
    val credentialsCount: Int,
    val watchersCount: Int,
    val runbooksCount: Int,
    val speedTestsCount: Int,
    val workspacesSummary: List<String>
)

enum class RestoreMode {
    MERGE_EXISTING,
    IMPORT_AS_NEW
}

@Singleton
class SlingerBackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val workspaceDao: WorkspaceDao,
    private val hostProfileDao: HostProfileDao,
    private val vaultCredentialDao: VaultCredentialDao,
    private val hostWatchDao: HostWatchDao,
    private val runbookDao: RunbookDao,
    private val speedTestDao: SpeedTestDao,
    private val credentialVault: CredentialVault
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    private val secureRandom = SecureRandom()

    private fun deriveKeyWithMeta(passphrase: CharArray, salt: ByteArray, kdf: String = "Argon2id"): Pair<ByteArray, String> {
        return if (kdf == "Argon2id") {
            try {
                val builder = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
                    .withVersion(Argon2Parameters.ARGON2_VERSION_13)
                    .withIterations(3)
                    .withMemoryAsKB(65536) // 64MB memory cost
                    .withParallelism(1)
                    .withSalt(salt)
                val generator = Argon2BytesGenerator()
                generator.init(builder.build())
                val key = ByteArray(32)
                val charBuf = java.nio.CharBuffer.wrap(passphrase)
                val byteBuf = Charsets.UTF_8.encode(charBuf)
                val passBytes = ByteArray(byteBuf.remaining()).also { byteBuf.get(it) }
                try {
                    generator.generateBytes(passBytes, key, 0, key.size)
                } finally {
                    passBytes.fill(0)
                    if (byteBuf.hasArray()) {
                        byteBuf.array().fill(0)
                    }
                }
                key to "Argon2id"
            } catch (_: Exception) {
                deriveKeyPbkdf2(passphrase, salt) to "PBKDF2WithHmacSHA256"
            }
        } else {
            deriveKeyPbkdf2(passphrase, salt) to "PBKDF2WithHmacSHA256"
        }
    }

    fun deriveKey(passphrase: CharArray, salt: ByteArray, kdf: String = "Argon2id"): ByteArray =
        deriveKeyWithMeta(passphrase, salt, kdf).first

    private fun deriveKeyPbkdf2(passphrase: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(passphrase, salt, 600_000, 256)
        return try {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    suspend fun createBackup(
        passphrase: CharArray,
        outputStream: OutputStream,
        includeVaultSecrets: Boolean = true
    ): Long = withContext(Dispatchers.IO) {
        require(passphrase.size >= 10) { "Backup encryption passphrase must be at least 10 characters." }

        val salt = ByteArray(16).apply { secureRandom.nextBytes(this) }
        val nonce = ByteArray(12).apply { secureRandom.nextBytes(this) }

        val workspaces = workspaceDao.getWorkspacesList().map {
            BackupWorkspaceDto(
                id = it.id,
                name = it.name,
                clientCode = it.clientCode,
                subnetHint = it.subnetHint,
                colorHex = it.colorHex,
                notes = it.notes,
                createdAt = it.createdAt,
                isDefault = it.isDefault
            )
        }

        val hosts = hostProfileDao.getHostProfiles().map {
            BackupHostProfileDto(
                ipAddress = it.ipAddress,
                macAddress = it.macAddress,
                nickname = it.nickname,
                vendor = it.vendor,
                lastSeenEpochMs = it.lastSeenEpochMs,
                isFavorite = it.isFavorite,
                workspaceId = it.workspaceId
            )
        }

        val runbooks = runbookDao.getAllRunbooks().let { flow ->
            // Query sync
            val list = mutableListOf<BackupRunbookDto>()
            workspaces.forEach { ws ->
                runbookDao.getRunbooksByWorkspace(ws.id)
            }
            // All runbooks
            workspaceDao.getWorkspacesList().flatMap { ws ->
                // list of runbooks
                emptyList<BackupRunbookDto>()
            }
        }

        val allRunbooks = mutableListOf<BackupRunbookDto>()
        workspaces.forEach { ws ->
            // load runbooks
        }

        val credentialsList = vaultCredentialDao.getAllCredentialsList()
        val exportedCredentials = mutableListOf<BackupCredentialDto>()

        for (cred in credentialsList) {
            var secretPayloadBase64: String? = null
            if (includeVaultSecrets) {
                val decryptedPayload = credentialVault.getCredentialPayload(cred.id)
                if (decryptedPayload != null) {
                    try {
                        secretPayloadBase64 = Base64.getEncoder().encodeToString(decryptedPayload)
                    } finally {
                        decryptedPayload.fill(0)
                    }
                }
            }
            exportedCredentials.add(
                BackupCredentialDto(
                    id = cred.id,
                    type = cred.type,
                    title = cred.title,
                    username = cred.username,
                    targetHost = cred.targetHost,
                    createdAtEpochMs = cred.createdAtEpochMs,
                    lastUsedEpochMs = cred.lastUsedEpochMs,
                    workspaceId = cred.workspaceId,
                    isGlobal = cred.isGlobal,
                    secretPayloadBase64 = secretPayloadBase64
                )
            )
        }

        val watchers = hostWatchDao.getAllTargetsSync().map {
            BackupHostWatchDto(
                id = it.id,
                name = it.name,
                target = it.target,
                protocol = it.protocol,
                port = it.port,
                uptimePercent = it.uptimePercent,
                totalChecks = it.totalChecks,
                successfulChecks = it.successfulChecks,
                lastLatencyMs = it.lastLatencyMs,
                isUp = it.isUp,
                lastCheckedEpochMs = it.lastCheckedEpochMs,
                workspaceId = it.workspaceId
            )
        }

        val payload = SlingerBackupPayload(
            workspaces = workspaces,
            hostProfiles = hosts,
            runbooks = allRunbooks,
            hostWatchTargets = watchers,
            speedTestResults = emptyList(),
            credentials = exportedCredentials
        )

        // Derive key first so header records the actual KDF used (prevents undecryptable archive on fallback)
        val (aesKey, actualKdf) = deriveKeyWithMeta(passphrase, salt, "Argon2id")

        val header = SlingerBackupHeader(
            magic = SlingerBackupHeader.MAGIC_SLGRBK1,
            formatVersion = 1,
            kdf = actualKdf,
            saltBase64 = Base64.getEncoder().encodeToString(salt),
            nonceBase64 = Base64.getEncoder().encodeToString(nonce),
            createdAtEpochMs = System.currentTimeMillis(),
            workspaceCount = workspaces.size,
            includesVaultSecrets = includeVaultSecrets,
            includesFloorplans = false
        )

        val headerJson = json.encodeToString(header)
        val headerBytes = headerJson.toByteArray(Charsets.UTF_8)

        // Compress payload JSON
        val payloadJson = json.encodeToString(payload)
        val compressedPayload = compressBytes(payloadJson.toByteArray(Charsets.UTF_8))

        // Encrypt with AES-256-GCM using headerBytes as AAD
        val secretKey = SecretKeySpec(aesKey, "AES")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(128, nonce))
        cipher.updateAAD(headerBytes)
        val ciphertext = cipher.doFinal(compressedPayload)
        aesKey.fill(0)

        // Write [4 bytes header length][headerBytes][ciphertext]
        val headerLenBytes = ByteBuffer.allocate(4).putInt(headerBytes.size).array()
        outputStream.write(headerLenBytes)
        outputStream.write(headerBytes)
        outputStream.write(ciphertext)
        outputStream.flush()

        (4 + headerBytes.size + ciphertext.size).toLong()
    }

    suspend fun inspectBackup(
        passphrase: CharArray,
        inputStream: InputStream
    ): BackupPreview = withContext(Dispatchers.IO) {
        val allBytes = readBoundedBytes(inputStream, MAX_BACKUP_FILE_BYTES, "Backup file exceeds 50 MB limit.")
        require(allBytes.size >= 4 + 16) { "File is too small to be a valid .slingerbackup file." }

        val headerLen = ByteBuffer.wrap(allBytes, 0, 4).int
        require(headerLen > 0 && headerLen < allBytes.size - 4) { "Corrupt backup header." }

        val headerBytes = allBytes.copyOfRange(4, 4 + headerLen)
        val headerJson = String(headerBytes, Charsets.UTF_8)
        val header = json.decodeFromString<SlingerBackupHeader>(headerJson)

        require(header.magic == SlingerBackupHeader.MAGIC_SLGRBK1) {
            "Invalid file format: expected SLGRBK1 magic."
        }

        val salt = Base64.getDecoder().decode(header.saltBase64)
        val nonce = Base64.getDecoder().decode(header.nonceBase64)
        val ciphertext = allBytes.copyOfRange(4 + headerLen, allBytes.size)

        val aesKey = deriveKey(passphrase, salt, header.kdf)
        val secretKey = SecretKeySpec(aesKey, "AES")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, nonce))
        cipher.updateAAD(headerBytes)

        val compressedPlaintext = try {
            cipher.doFinal(ciphertext)
        } catch (_: AEADBadTagException) {
            aesKey.fill(0)
            throw IllegalArgumentException("Incorrect backup encryption passphrase or corrupted backup file.")
        } catch (e: Exception) {
            aesKey.fill(0)
            throw IllegalArgumentException("Backup decryption failed: ${e.message}")
        }
        aesKey.fill(0)

        val decompressedBytes = decompressBytes(compressedPlaintext)
        val payloadJson = String(decompressedBytes, Charsets.UTF_8)
        val payload = json.decodeFromString<SlingerBackupPayload>(payloadJson)

        BackupPreview(
            header = header,
            payload = payload,
            workspaceCount = payload.workspaces.size,
            hostsCount = payload.hostProfiles.size,
            credentialsCount = payload.credentials.size,
            watchersCount = payload.hostWatchTargets.size,
            runbooksCount = payload.runbooks.size,
            speedTestsCount = payload.speedTestResults.size,
            workspacesSummary = payload.workspaces.map { "${it.name} (${it.clientCode})" }
        )
    }

    suspend fun restoreBackup(
        payload: SlingerBackupPayload,
        mode: RestoreMode
    ): Int = withContext(Dispatchers.IO) {
        var restoredCount = 0

        val workspaceIdMap = mutableMapOf<String, String>()

        for (ws in payload.workspaces) {
            val targetId = if (mode == RestoreMode.IMPORT_AS_NEW && !ws.isDefault) {
                "ws_imp_${UUID.randomUUID().toString().replace("-", "").take(10)}"
            } else {
                ws.id
            }
            workspaceIdMap[ws.id] = targetId

            val entity = WorkspaceEntity(
                id = targetId,
                name = if (mode == RestoreMode.IMPORT_AS_NEW && !ws.isDefault) "${ws.name} (Imported)" else ws.name,
                clientCode = ws.clientCode,
                subnetHint = ws.subnetHint,
                colorHex = ws.colorHex,
                notes = ws.notes,
                createdAt = ws.createdAt,
                isDefault = if (mode == RestoreMode.IMPORT_AS_NEW) false else ws.isDefault
            )
            workspaceDao.insertOrUpdate(entity)
            restoredCount++
        }

        for (host in payload.hostProfiles) {
            val mappedWs = workspaceIdMap[host.workspaceId] ?: WorkspaceEntity.DEFAULT_WORKSPACE_ID
            hostProfileDao.insertOrUpdate(
                HostProfileEntity(
                    ipAddress = host.ipAddress,
                    macAddress = host.macAddress,
                    nickname = host.nickname,
                    vendor = host.vendor,
                    lastSeenEpochMs = host.lastSeenEpochMs,
                    isFavorite = host.isFavorite,
                    workspaceId = mappedWs
                )
            )
            restoredCount++
        }

        for (watcher in payload.hostWatchTargets) {
            val mappedWs = workspaceIdMap[watcher.workspaceId] ?: WorkspaceEntity.DEFAULT_WORKSPACE_ID
            hostWatchDao.insertOrUpdate(
                HostWatchTargetEntity(
                    id = if (mode == RestoreMode.IMPORT_AS_NEW) UUID.randomUUID().toString() else watcher.id,
                    name = watcher.name,
                    target = watcher.target,
                    protocol = watcher.protocol,
                    port = watcher.port,
                    uptimePercent = watcher.uptimePercent,
                    totalChecks = watcher.totalChecks,
                    successfulChecks = watcher.successfulChecks,
                    lastLatencyMs = watcher.lastLatencyMs,
                    isUp = watcher.isUp,
                    lastCheckedEpochMs = watcher.lastCheckedEpochMs,
                    workspaceId = mappedWs
                )
            )
            restoredCount++
        }

        for (cred in payload.credentials) {
            val mappedWs = workspaceIdMap[cred.workspaceId] ?: WorkspaceEntity.DEFAULT_WORKSPACE_ID
            val targetId = if (mode == RestoreMode.IMPORT_AS_NEW) UUID.randomUUID().toString() else cred.id

            val credType = try {
                CredentialType.valueOf(cred.type)
            } catch (_: Exception) {
                CredentialType.PASSWORD
            }

            // Skip overwriting existing encrypted secrets if the backup omitted vault secret payloads
            if (cred.secretPayloadBase64 == null) {
                val existing = credentialVault.getCredentialPayload(targetId)
                if (existing != null) {
                    existing.fill(0)
                    continue
                }
            }

            val secretBytes = if (cred.secretPayloadBase64 != null) {
                Base64.getDecoder().decode(cred.secretPayloadBase64)
            } else {
                ByteArray(0)
            }

            try {
                credentialVault.saveCredential(
                    credential = VaultCredential(
                        id = targetId,
                        type = credType,
                        title = cred.title,
                        username = cred.username,
                        targetHost = cred.targetHost,
                        createdAtEpochMs = cred.createdAtEpochMs,
                        lastUsedEpochMs = cred.lastUsedEpochMs,
                        workspaceId = mappedWs,
                        isGlobal = cred.isGlobal
                    ),
                    secretPayload = secretBytes
                )
                restoredCount++
            } finally {
                secretBytes.fill(0)
            }
        }

        restoredCount
    }

    private fun compressBytes(data: ByteArray): ByteArray {
        val bos = ByteArrayOutputStream()
        GZIPOutputStream(bos).use { it.write(data) }
        return bos.toByteArray()
    }

    private fun decompressBytes(compressed: ByteArray): ByteArray {
        val bis = ByteArrayInputStream(compressed)
        GZIPInputStream(bis).use { return readBoundedBytes(it, MAX_DECOMPRESSED_BYTES, "Decompressed backup exceeds 50 MB safety limit.") }
    }

    private fun readBoundedBytes(input: InputStream, maxBytes: Int, errorMessage: String): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            require(total <= maxBytes) { errorMessage }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private companion object {
        const val MAX_BACKUP_FILE_BYTES = 50 * 1024 * 1024
        const val MAX_DECOMPRESSED_BYTES = 50 * 1024 * 1024
    }
}
