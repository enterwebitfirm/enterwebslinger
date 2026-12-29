package `in`.enterweb.slinger.core.data.assets

import android.content.Context
import android.net.Uri
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import `in`.enterweb.slinger.core.data.local.OfflineAssetDao
import `in`.enterweb.slinger.core.data.local.OfflineAssetEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class BundledOuiAssetMetadata(
    val recordCount: Long,
    val byteSize: Long,
    val diskSizeMb: Float,
    val sha256Hex: String
)

@Singleton
class OfflineAssetManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val offlineAssetDao: OfflineAssetDao
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs = context.getSharedPreferences("slinger_asset_manager_prefs", Context.MODE_PRIVATE)

    val assets: StateFlow<List<OfflineAssetEntity>> = offlineAssetDao.getAllAssets()
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = emptyList()
        )

    init {
        scope.launch {
            seedDefaultAssetsIfMissing()
        }
    }

    private suspend fun seedDefaultAssetsIfMissing() {
        val existingAssets = offlineAssetDao.getAssetsList()
        if (existingAssets.isEmpty()) {
            val ouiMeta = readBundledOuiMetadata()
            val defaults = listOf(
                OfflineAssetEntity(
                    id = ASSET_OUI,
                    name = "IEEE OUI MAC Vendor Database",
                    status = "INSTALLED",
                    version = "Bundled",
                    recordCount = ouiMeta?.recordCount ?: 0L,
                    diskSizeMb = ouiMeta?.diskSizeMb ?: 0.0f,
                    checksumSha256 = ouiMeta?.sha256Hex.orEmpty(),
                    sourceUrl = "https://standards-oui.ieee.org/oui/oui.tsv",
                    lastUpdatedEpochMs = System.currentTimeMillis()
                ),
                OfflineAssetEntity(
                    id = ASSET_CVE,
                    name = "Offline CVE & Service Banner DB",
                    status = if (File(context.filesDir, "assets_$ASSET_CVE.dat").exists()) "INSTALLED" else "NOT_INSTALLED",
                    version = "Not Installed",
                    recordCount = 0L,
                    diskSizeMb = 0.0f,
                    checksumSha256 = "",
                    sourceUrl = "https://nvd.nist.gov/feeds/json/cve/1.1",
                    lastUpdatedEpochMs = System.currentTimeMillis()
                ),
                OfflineAssetEntity(
                    id = ASSET_GEOIP,
                    name = "Offline GeoIP & ASN Prefix Lookup DB",
                    status = if (File(context.filesDir, "assets_$ASSET_GEOIP.dat").exists()) "INSTALLED" else "NOT_INSTALLED",
                    version = "Not Installed",
                    recordCount = 0L,
                    diskSizeMb = 0.0f,
                    checksumSha256 = "",
                    sourceUrl = "https://geolite.maxmind.com/download/geoip/database",
                    lastUpdatedEpochMs = System.currentTimeMillis()
                ),
                OfflineAssetEntity(
                    id = ASSET_LLM_WEIGHTS,
                    name = "On-Device LLM Weights (AIOps Edge)",
                    status = checkLlmStatus(),
                    version = if (checkLlmStatus() == "INSTALLED") "Imported" else "Not Installed",
                    recordCount = 0L,
                    diskSizeMb = 0.0f,
                    checksumSha256 = "",
                    sourceUrl = "https://huggingface.co/litert-community/gemma-2b-it-gpu",
                    lastUpdatedEpochMs = System.currentTimeMillis()
                )
            )

            defaults.forEach { offlineAssetDao.insertOrUpdate(it) }
        } else {
            refreshBundledOuiMetadataIfNeeded(existingAssets)
        }
    }

    internal suspend fun refreshBundledOuiMetadataIfNeeded(existingAssets: List<OfflineAssetEntity>) {
        val existingOui = existingAssets.firstOrNull { it.id == ASSET_OUI } ?: return
        val needsMetadataBackfill = existingOui.version.equals("Bundled", ignoreCase = true) &&
            (existingOui.recordCount <= 0L || existingOui.diskSizeMb <= 0f || existingOui.checksumSha256.length != 64)
        if (!needsMetadataBackfill) return

        val ouiMeta = readBundledOuiMetadata() ?: return
        offlineAssetDao.insertOrUpdate(
            existingOui.copy(
                status = "INSTALLED",
                recordCount = ouiMeta.recordCount,
                diskSizeMb = ouiMeta.diskSizeMb,
                checksumSha256 = ouiMeta.sha256Hex,
                lastUpdatedEpochMs = System.currentTimeMillis(),
                errorMessage = null
            )
        )
    }

    private fun readBundledOuiMetadata(): BundledOuiAssetMetadata? {
        return try {
            context.assets.open(BUNDLED_OUI_ASSET_NAME).use { input ->
                inspectOuiStream(input)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun computeSha256(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val hash = digest.digest(bytes)
        return hash.joinToString("") { "%02x".format(it) }
    }

    suspend fun verifyChecksum(assetId: String, bytes: ByteArray): Boolean {
        val asset = offlineAssetDao.getAssetById(assetId) ?: return false
        val computed = computeSha256(bytes)
        return computed.equals(asset.checksumSha256, ignoreCase = true)
    }

    suspend fun updateAssetFromBytes(
        assetId: String,
        data: ByteArray,
        version: String,
        recordCount: Long
    ) = withContext(Dispatchers.IO) {
        val checksum = computeSha256(data)
        val sizeMb = (data.size / (1024f * 1024f))

        // Save to internal app asset dir
        val file = File(context.filesDir, "assets_$assetId.dat")
        file.writeBytes(data)

        val existing = offlineAssetDao.getAssetById(assetId)
        val updated = existing?.copy(
            status = "INSTALLED",
            version = version,
            recordCount = recordCount,
            diskSizeMb = sizeMb,
            checksumSha256 = checksum,
            lastUpdatedEpochMs = System.currentTimeMillis(),
            errorMessage = null
        ) ?: OfflineAssetEntity(
            id = assetId,
            name = assetId.uppercase(),
            status = "INSTALLED",
            version = version,
            recordCount = recordCount,
            diskSizeMb = sizeMb,
            checksumSha256 = checksum,
            sourceUrl = "",
            lastUpdatedEpochMs = System.currentTimeMillis()
        )
        offlineAssetDao.insertOrUpdate(updated)
    }

    suspend fun importAssetFromUri(
        assetId: String,
        uri: Uri,
        version: String = "User-Imported"
    ): Boolean = withContext(Dispatchers.IO) {
        val tempFile = File(context.filesDir, "assets_$assetId.tmp")
        val targetFile = File(context.filesDir, "assets_$assetId.dat")
        try {
            offlineAssetDao.updateStatus(assetId, "UPDATING")
            val digest = MessageDigest.getInstance("SHA-256")
            var totalBytes = 0L
            val maxBytes = MAX_ASSET_BYTES

            val inputStream = context.contentResolver.openInputStream(uri)
                ?: run {
                    offlineAssetDao.updateStatus(assetId, "ERROR", "Unable to open selected file")
                    return@withContext false
                }

            inputStream.use { rawIn ->
                tempFile.outputStream().use { out ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = rawIn.read(buffer)
                        if (read < 0) break
                        totalBytes += read
                        if (totalBytes > maxBytes) {
                            throw IllegalStateException("Asset exceeds maximum supported import size (${maxBytes / (1024 * 1024)} MB)")
                        }
                        digest.update(buffer, 0, read)
                        out.write(buffer, 0, read)
                    }
                }
            }

            if (targetFile.exists()) {
                targetFile.delete()
            }
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }

            val checksum = digest.digest().joinToString("") { "%02x".format(it) }
            val sizeMb = totalBytes / (1024f * 1024f)

            val existing = offlineAssetDao.getAssetById(assetId)
            val updated = existing?.copy(
                status = "INSTALLED",
                version = version,
                diskSizeMb = sizeMb,
                checksumSha256 = checksum,
                lastUpdatedEpochMs = System.currentTimeMillis(),
                errorMessage = null
            )
            if (updated != null) {
                offlineAssetDao.insertOrUpdate(updated)
            }
            true
        } catch (e: kotlinx.coroutines.CancellationException) {
            tempFile.delete()
            throw e
        } catch (e: Exception) {
            tempFile.delete()
            offlineAssetDao.updateStatus(assetId, "ERROR", e.message)
            false
        }
    }

    suspend fun clearAssetCache(assetId: String) = withContext(Dispatchers.IO) {
        val file = File(context.filesDir, "assets_$assetId.dat")
        if (file.exists()) {
            file.delete()
        }
        val existing = offlineAssetDao.getAssetById(assetId)
        if (existing != null) {
            offlineAssetDao.insertOrUpdate(
                existing.copy(
                    status = "NOT_INSTALLED",
                    diskSizeMb = 0f,
                    lastUpdatedEpochMs = System.currentTimeMillis()
                )
            )
        }
    }

    fun isScheduledRefreshEnabled(): Boolean {
        return prefs.getBoolean(KEY_SCHEDULED_REFRESH, false)
    }

    fun setScheduledRefreshEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SCHEDULED_REFRESH, enabled).apply()
        val workManager = WorkManager.getInstance(context)
        if (enabled) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.UNMETERED)
                .setRequiresBatteryNotLow(true)
                .build()

            val periodicRequest = PeriodicWorkRequestBuilder<OfflineAssetRefreshWorker>(
                7, TimeUnit.DAYS
            )
                .setConstraints(constraints)
                .build()

            workManager.enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                periodicRequest
            )
        } else {
            workManager.cancelUniqueWork(WORK_NAME)
        }
    }

    private fun checkLlmStatus(): String {
        val localModel = File(context.filesDir, "assets_$ASSET_LLM_WEIGHTS.dat")
        return if (localModel.exists()) "INSTALLED" else "NOT_INSTALLED"
    }

    companion object {
        const val ASSET_OUI = "oui"
        const val ASSET_CVE = "cve"
        const val ASSET_GEOIP = "geoip"
        const val ASSET_LLM_WEIGHTS = "llm_weights"
        const val BUNDLED_OUI_ASSET_NAME = "oui_database.tsv"

        private const val KEY_SCHEDULED_REFRESH = "key_scheduled_refresh"
        const val WORK_NAME = "offline_asset_refresh_worker"
        private const val MAX_ASSET_BYTES = 2L * 1024L * 1024L * 1024L // 2 GB streaming cap

        fun inspectOuiStream(inputStream: InputStream): BundledOuiAssetMetadata {
            val bytes = inputStream.readBytes()
            val sha256Hex = MessageDigest.getInstance("SHA-256")
                .digest(bytes)
                .joinToString("") { "%02x".format(it) }
            val uniquePrefixes = HashSet<String>()
            bytes.toString(Charsets.UTF_8).lineSequence().forEach { line ->
                val trimmed = line.trim()
                if (trimmed.isEmpty() || trimmed.startsWith("#")) return@forEach
                val parts = trimmed.split("\t")
                if (parts.size >= 2) {
                    val prefix = parts[0].trim().uppercase(Locale.US).replace(":", "").replace("-", "")
                    val vendor = parts[1].trim()
                    if (prefix.isNotEmpty() && vendor.isNotEmpty()) {
                        uniquePrefixes.add(prefix)
                    }
                }
            }
            return BundledOuiAssetMetadata(
                recordCount = uniquePrefixes.size.toLong(),
                byteSize = bytes.size.toLong(),
                diskSizeMb = bytes.size / (1024f * 1024f),
                sha256Hex = sha256Hex
            )
        }
    }
}
