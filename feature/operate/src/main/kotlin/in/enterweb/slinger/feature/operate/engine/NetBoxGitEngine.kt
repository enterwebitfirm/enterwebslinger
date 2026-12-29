package `in`.enterweb.slinger.feature.operate.engine

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import `in`.enterweb.slinger.core.data.repository.AuditLogRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.eclipse.jgit.api.Git
import org.eclipse.jgit.transport.UsernamePasswordCredentialsProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class NetBoxDevice(
    val id: Long,
    val name: String,
    val primaryIp: String,
    val rackName: String,
    val tenantName: String,
    val deviceType: String = "",
    val siteName: String = "",
    val status: String = "active"
)

data class NetBoxIpAddress(
    val id: Long,
    val address: String,
    val status: String,
    val assignedDevice: String?,
    val description: String?
)

data class NetBoxPrefix(
    val id: Long,
    val prefix: String,
    val status: String,
    val siteName: String?,
    val description: String?
)

data class NetBoxRack(
    val id: Long,
    val name: String,
    val siteName: String,
    val facility: String?,
    val uHeight: Int
)

data class GitStatusSummary(
    val isClean: Boolean,
    val untracked: Set<String>,
    val modified: Set<String>,
    val added: Set<String>,
    val currentBranch: String
)

@Singleton
class NetBoxGitEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val batchAutomationEngine: BatchAutomationEngine,
    private val auditLogRepository: AuditLogRepository
) {

    // =========================================================================
    // OPR-16: NetBox / Nautobot REST IPAM & DCIM
    // =========================================================================

    suspend fun getNetBoxDevices(
        netBoxUrl: String,
        apiToken: String,
        searchQuery: String = ""
    ): List<NetBoxDevice> = withContext(Dispatchers.IO) {
        val queryParam = if (searchQuery.isNotEmpty()) "&q=$searchQuery" else ""
        val url = "${netBoxUrl.trimEnd('/')}/api/dcim/devices/?limit=50$queryParam"
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Token $apiToken")
            .build()

        try {
            val resp = okHttpClient.newCall(req).execute()
            val body = resp.body?.string() ?: ""
            val json = JSONObject(body)
            val results = json.optJSONArray("results") ?: JSONArray()
            val list = mutableListOf<NetBoxDevice>()
            for (i in 0 until results.length()) {
                val dev = results.getJSONObject(i)
                val primaryIpObj = dev.optJSONObject("primary_ip")
                val rackObj = dev.optJSONObject("rack")
                val tenantObj = dev.optJSONObject("tenant")
                val deviceTypeObj = dev.optJSONObject("device_type")
                val siteObj = dev.optJSONObject("site")
                val statusObj = dev.optJSONObject("status")

                list.add(
                    NetBoxDevice(
                        id = dev.optLong("id", 0L),
                        name = dev.optString("name", "Device #${dev.optLong("id")}"),
                        primaryIp = primaryIpObj?.optString("address", "N/A") ?: "N/A",
                        rackName = rackObj?.optString("name", "Unassigned") ?: "Unassigned",
                        tenantName = tenantObj?.optString("name", "Default") ?: "Default",
                        deviceType = deviceTypeObj?.optString("model", "Hardware") ?: "Hardware",
                        siteName = siteObj?.optString("name", "Main") ?: "Main",
                        status = statusObj?.optString("value", "active") ?: "active"
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun getNetBoxIpAddresses(
        netBoxUrl: String,
        apiToken: String,
        searchQuery: String = ""
    ): List<NetBoxIpAddress> = withContext(Dispatchers.IO) {
        val queryParam = if (searchQuery.isNotEmpty()) "&q=$searchQuery" else ""
        val url = "${netBoxUrl.trimEnd('/')}/api/ipam/ip-addresses/?limit=50$queryParam"
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Token $apiToken")
            .build()

        try {
            val resp = okHttpClient.newCall(req).execute()
            val body = resp.body?.string() ?: ""
            val json = JSONObject(body)
            val results = json.optJSONArray("results") ?: JSONArray()
            val list = mutableListOf<NetBoxIpAddress>()
            for (i in 0 until results.length()) {
                val ip = results.getJSONObject(i)
                val assignedObj = ip.optJSONObject("assigned_object")
                val devObj = assignedObj?.optJSONObject("device")
                list.add(
                    NetBoxIpAddress(
                        id = ip.optLong("id", 0L),
                        address = ip.optString("address", "0.0.0.0/0"),
                        status = ip.optJSONObject("status")?.optString("value", "active") ?: "active",
                        assignedDevice = devObj?.optString("name"),
                        description = ip.optString("description").ifEmpty { null }
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun getNetBoxPrefixes(
        netBoxUrl: String,
        apiToken: String
    ): List<NetBoxPrefix> = withContext(Dispatchers.IO) {
        val url = "${netBoxUrl.trimEnd('/')}/api/ipam/prefixes/?limit=50"
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Token $apiToken")
            .build()

        try {
            val resp = okHttpClient.newCall(req).execute()
            val body = resp.body?.string() ?: ""
            val json = JSONObject(body)
            val results = json.optJSONArray("results") ?: JSONArray()
            val list = mutableListOf<NetBoxPrefix>()
            for (i in 0 until results.length()) {
                val p = results.getJSONObject(i)
                list.add(
                    NetBoxPrefix(
                        id = p.optLong("id", 0L),
                        prefix = p.optString("prefix", "0.0.0.0/0"),
                        status = p.optJSONObject("status")?.optString("value", "active") ?: "active",
                        siteName = p.optJSONObject("site")?.optString("name"),
                        description = p.optString("description").ifEmpty { null }
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun getNetBoxRacks(
        netBoxUrl: String,
        apiToken: String
    ): List<NetBoxRack> = withContext(Dispatchers.IO) {
        val url = "${netBoxUrl.trimEnd('/')}/api/dcim/racks/?limit=50"
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Token $apiToken")
            .build()

        try {
            val resp = okHttpClient.newCall(req).execute()
            val body = resp.body?.string() ?: ""
            val json = JSONObject(body)
            val results = json.optJSONArray("results") ?: JSONArray()
            val list = mutableListOf<NetBoxRack>()
            for (i in 0 until results.length()) {
                val r = results.getJSONObject(i)
                list.add(
                    NetBoxRack(
                        id = r.optLong("id", 0L),
                        name = r.optString("name", "Rack"),
                        siteName = r.optJSONObject("site")?.optString("name", "Main") ?: "Main",
                        facility = r.optString("facility").ifEmpty { null },
                        uHeight = r.optInt("u_height", 42)
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    // =========================================================================
    // JGit Config Vault
    // =========================================================================

    private fun getRepoDir(repoName: String = "network_configs"): File {
        val base = File(context.filesDir, "git_vault")
        if (!base.exists()) base.mkdirs()
        return File(base, repoName)
    }

    suspend fun cloneOrInitRepo(
        remoteUrl: String,
        usernameOrToken: String,
        token: String,
        repoName: String = "network_configs"
    ): Boolean = withContext(Dispatchers.IO) {
        val targetDir = getRepoDir(repoName)
        try {
            if (File(targetDir, ".git").exists()) {
                // Already cloned/initialized, do a pull
                val git = Git.open(targetDir)
                if (remoteUrl.isNotBlank()) {
                    git.pull()
                        .setCredentialsProvider(UsernamePasswordCredentialsProvider(usernameOrToken, token))
                        .call()
                }
                git.close()
                true
            } else {
                targetDir.mkdirs()
                if (remoteUrl.isNotBlank()) {
                    Git.cloneRepository()
                        .setURI(remoteUrl)
                        .setDirectory(targetDir)
                        .setCredentialsProvider(UsernamePasswordCredentialsProvider(usernameOrToken, token))
                        .call()
                        .close()
                } else {
                    Git.init().setDirectory(targetDir).call().close()
                }
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun getGitStatus(repoName: String = "network_configs"): GitStatusSummary = withContext(Dispatchers.IO) {
        val targetDir = getRepoDir(repoName)
        if (!File(targetDir, ".git").exists()) {
            return@withContext GitStatusSummary(true, emptySet(), emptySet(), emptySet(), "uninitialized")
        }

        try {
            val git = Git.open(targetDir)
            val status = git.status().call()
            val branch = git.repository.branch ?: "main"
            val summary = GitStatusSummary(
                isClean = status.isClean,
                untracked = status.untracked,
                modified = status.modified,
                added = status.added,
                currentBranch = branch
            )
            git.close()
            summary
        } catch (_: Exception) {
            GitStatusSummary(true, emptySet(), emptySet(), emptySet(), "error")
        }
    }

    suspend fun commitAndPushConfig(
        fileName: String,
        fileContent: String,
        commitMessage: String,
        authorName: String = "Enterweb Slinger",
        authorEmail: String = "slinger@enterweb.in",
        usernameOrToken: String = "",
        token: String = "",
        remoteUrl: String = "",
        repoName: String = "network_configs"
    ): Boolean = withContext(Dispatchers.IO) {
        val targetDir = getRepoDir(repoName)
        try {
            if (!File(targetDir, ".git").exists()) {
                Git.init().setDirectory(targetDir).call().close()
            }

            val file = File(targetDir, fileName)
            file.writeText(fileContent, Charsets.UTF_8)

            val git = Git.open(targetDir)
            git.add().addFilepattern(fileName).call()
            git.commit()
                .setMessage(commitMessage)
                .setAuthor(authorName, authorEmail)
                .call()

            var pushed = true
            if (remoteUrl.isNotBlank() && token.isNotBlank()) {
                val pushResult = git.push()
                    .setCredentialsProvider(UsernamePasswordCredentialsProvider(usernameOrToken, token))
                    .call()
                pushed = pushResult.any { it.messages.contains("rejected", ignoreCase = true).not() }
            }
            git.close()

            auditLogRepository.recordEvent(
                category = "GIT_CONFIG_VAULT",
                target = "$repoName/$fileName",
                actionSummary = "Git Commit: $commitMessage",
                diffOrPayload = fileContent.take(120),
                outcome = if (pushed) "SUCCESS" else "COMMITTED_LOCAL"
            )

            true
        } catch (_: Exception) {
            false
        }
    }

    fun computeConfigDiff(orig: String, modified: String): ConfigDiffResult {
        return batchAutomationEngine.computeMyersDiff(orig, modified)
    }
}
