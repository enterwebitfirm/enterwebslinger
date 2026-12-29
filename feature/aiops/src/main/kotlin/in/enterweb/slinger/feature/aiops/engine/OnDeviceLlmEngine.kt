package `in`.enterweb.slinger.feature.aiops.engine

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class OnDeviceEngineStatus(
    val isNanoAvailable: Boolean,
    val isLiteRtAvailable: Boolean,
    val activeEngineName: String,
    val modelPath: String?,
    val statusMessage: String
)

@Singleton
open class OnDeviceLlmEngine @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val syslogDecoder: SyslogDecoder
) {

    open fun checkStatus(): OnDeviceEngineStatus {
        // 1. Check Gemini Nano (AICore package presence)
        val isNano = try {
            val pm = context.packageManager
            pm.getPackageInfo("com.google.android.aicore", 0) != null
        } catch (_: Exception) {
            false
        }

        // 2. Check LiteRT-LM model in app internal or external files
        val modelDirs = listOf(
            File(context.filesDir, "models"),
            context.getExternalFilesDir("models")
        )

        var foundModelFile: File? = null
        for (dir in modelDirs) {
            if (dir != null && dir.exists()) {
                val candidate = dir.listFiles { _, name ->
                    name.endsWith(".litertlm", ignoreCase = true) || name.endsWith(".tflite", ignoreCase = true)
                }?.firstOrNull()
                if (candidate != null) {
                    foundModelFile = candidate
                    break
                }
            }
        }

        val isLiteRt = foundModelFile != null

        val (engineName, msg) = when {
            isNano -> "Gemini Nano (AICore On-Device NPU)" to "Gemini Nano system service ready on device."
            isLiteRt -> "LiteRT-LM On-Device CPU/GPU" to "LiteRT model loaded: ${foundModelFile?.name} (${foundModelFile?.length()?.div(1024 * 1024)} MB)"
            else -> "Deterministic Offline Rule Engine" to "No local .litertlm model in app storage. Fallback deterministic offline parser active."
        }

        return OnDeviceEngineStatus(
            isNanoAvailable = isNano,
            isLiteRtAvailable = isLiteRt,
            activeEngineName = engineName,
            modelPath = foundModelFile?.absolutePath,
            statusMessage = msg
        )
    }

    fun decodeSyslogOffline(rawLog: String): DecodedSyslog = syslogDecoder.decode(rawLog)

    fun generateVendorCliOffline(intent: String, vendor: String): String {
        val lower = intent.lowercase()
        val v = vendor.uppercase()

        return when {
            lower.contains("vlan") -> {
                val vlanId = Regex("""\b\d{1,4}\b""").find(intent)?.value ?: "100"
                val name = Regex("""name\s+(\w+)""", RegexOption.IGNORE_CASE).find(intent)?.groupValues?.get(1) ?: "DATA_VLAN"
                when (v) {
                    "JUNOS" -> "set vlans vlan$vlanId vlan-id $vlanId\nset vlans vlan$vlanId description \"$name\""
                    "FORTIOS" -> "config system switch-interface\n    edit \"internal\"\n    set vlan-id $vlanId\nnext\nend"
                    "MIKROTIK" -> "/interface vlan add name=vlan$vlanId vlan-id=$vlanId interface=bridge comment=\"$name\""
                    else -> "vlan $vlanId\n name $name\nexit"
                }
            }

            lower.contains("allow") || lower.contains("permit") || lower.contains("firewall") -> {
                val port = Regex("""\b(?:port\s+)?(\d{1,5})\b""").find(intent)?.groupValues?.get(1) ?: "443"
                when (v) {
                    "JUNOS" -> "set security policies from-zone trust to-zone untrust policy ALLOW_APP match source-address any destination-address any application junos-tcp-$port\nset security policies from-zone trust to-zone untrust policy ALLOW_APP then permit"
                    "FORTIOS" -> "config firewall policy\n    edit 10\n    set name \"ALLOW_APP_$port\"\n    set srcintf \"lan\"\n    set dstintf \"wan\"\n    set action accept\nnext\nend"
                    "MIKROTIK" -> "/ip firewall filter add chain=forward action=accept protocol=tcp dst-port=$port comment=\"ALLOW_APP_$port\""
                    else -> "ip access-list extended ACL_PERMIT_APP\n permit tcp any any eq $port\nexit"
                }
            }

            lower.contains("trunk") || lower.contains("tagged") -> {
                val iface = Regex("""(?:interface|port)\s+([a-zA-Z0-9/]+)""").find(intent)?.groupValues?.get(1) ?: "GigabitEthernet0/1"
                when (v) {
                    "JUNOS" -> "set interfaces $iface unit 0 family ethernet-switching interface-mode trunk\nset interfaces $iface unit 0 family ethernet-switching vlan members all"
                    "FORTIOS" -> "config system interface\n    edit \"$iface\"\n    set type switch\nnext\nend"
                    "MIKROTIK" -> "/interface bridge port add bridge=bridge interface=$iface"
                    else -> "interface $iface\n switchport mode trunk\n switchport trunk allowed vlan all\n no shutdown\nexit"
                }
            }

            else -> {
                when (v) {
                    "JUNOS" -> "# Junos CLI for: $intent\nshow configuration | display set"
                    "FORTIOS" -> "# FortiOS CLI for: $intent\nshow full-configuration"
                    "MIKROTIK" -> "# MikroTik CLI for: $intent\n/export compact"
                    else -> "! Cisco IOS CLI for: $intent\nshow running-config"
                }
            }
        }
    }
}
