package `in`.enterweb.slinger.core.network

import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

sealed interface CompanionTask {
    data class Dhcp67Stage(val interfaceName: String = "eth0", val subnetCidr: String = "10.0.10.0/24") : CompanionTask
    data class Tftp69Stage(val rootPath: String = "/var/tftp") : CompanionTask
    data class PromiscuousTcpdump(val filter: String = "tcp or udp") : CompanionTask
    data class RawNmapScan(val target: String = "10.0.10.1", val flags: String = "-sS -O") : CompanionTask
    data class Arping(val targetIp: String = "10.0.10.1", val count: Int = 4) : CompanionTask
    data class PassiveCdpLldp(val interfaceName: String = "eth0") : CompanionTask
    data class AnsiblePlaybook(val playbookPath: String = "network_audit.yml", val inventoryPath: String = "inventory.ini") : CompanionTask
}

@Serializable
data class CompanionTaskOutput(
    val taskId: String,
    val line: String,
    val isError: Boolean = false,
    val isFinished: Boolean = false
)

interface CompanionAgentClient {
    fun isConnected(): Boolean
    fun configureEndpoint(host: String, port: Int, pinnedFingerprintSha256: String? = null)
    fun getTargetEndpoint(): Pair<String, Int>
    fun getPinnedFingerprint(): String?
    suspend fun executeTask(task: CompanionTask): Flow<CompanionTaskOutput>
}
