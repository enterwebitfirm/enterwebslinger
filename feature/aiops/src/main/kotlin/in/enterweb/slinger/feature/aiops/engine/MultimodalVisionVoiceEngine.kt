package `in`.enterweb.slinger.feature.aiops.engine

import `in`.enterweb.slinger.core.sessions.model.NetworkEntity
import javax.inject.Inject
import javax.inject.Singleton

enum class OcrCategory {
    WINDOWS_BSOD,
    LINUX_KERNEL_PANIC,
    SWITCH_PORT_LEDS,
    SFP_DOM_TRANSCEIVER,
    RACK_ASSET_MAC_LABEL,
    FLOORPLAN_WALL_EXTRACTION,
    GENERAL_EQUIPMENT_LABEL
}

data class StructuredOcrReport(
    val category: OcrCategory,
    val headline: String,
    val primaryCodeOrId: String,
    val technicalDetails: Map<String, String>,
    val rootCauseSummary: String,
    val recommendedActions: List<String>,
    val rawText: String,
    val extractedEntities: List<NetworkEntity> = emptyList(),
    val opticalToolkitTarget: String? = null
)

@Singleton
class MultimodalVisionVoiceEngine @Inject constructor() {

    fun parseOcrText(scannedText: String): StructuredOcrReport {
        val trimmed = scannedText.trim()
        val lower = trimmed.lowercase()

        return when {
            isBsod(lower) -> parseBsod(trimmed)
            isKernelPanic(lower) -> parseKernelPanic(trimmed)
            isSwitchLeds(lower) -> parseSwitchLeds(trimmed)
            isSfpSticker(lower) -> parseSfpSticker(trimmed)
            isRackAssetLabel(trimmed) -> parseRackAssetLabel(trimmed)
            isFloorplan(lower) -> parseFloorplan(trimmed)
            else -> parseGeneralEquipment(trimmed)
        }
    }

    private fun isBsod(text: String): Boolean {
        return text.contains("stop code") || text.contains("bsod") || text.contains("0x000000") ||
                text.contains("page_fault") || text.contains("critical_process") ||
                text.contains("irql_not_less") || text.contains("system_service_exception") ||
                text.contains("kernel_security_check") || text.contains("driver_irql") ||
                text.contains("kmode_exception")
    }

    private fun isKernelPanic(text: String): Boolean {
        return text.contains("kernel panic") || text.contains("not syncing") ||
                text.contains("oops: 0000") || text.contains("call trace:") ||
                text.contains("tainted:") || text.contains("rip: 0010:") ||
                text.contains("general protection fault") || text.contains("kernel bug at")
    }

    private fun isSwitchLeds(text: String): Boolean {
        return (text.contains("led") || text.contains("port") || text.contains("amber") || text.contains("green") || text.contains("blinking")) &&
                (text.contains("link") || text.contains("speed") || text.contains("poe") || text.contains("switch"))
    }

    private fun isSfpSticker(text: String): Boolean {
        return text.contains("sfp") || text.contains("qsfp") || text.contains("10gbase") ||
                text.contains("100g") || text.contains("40gbase") || text.contains("1000base") ||
                text.contains("850nm") || text.contains("1310nm") || text.contains("1550nm") ||
                text.contains("transceiver") || text.contains("dom")
    }

    private fun isRackAssetLabel(text: String): Boolean {
        val hasMac = macAddressRegex.containsMatchIn(text) || ciscoMacRegex.containsMatchIn(text)
        val hasIp = ipv4Regex.containsMatchIn(text)
        val hasAsset = text.contains("mac", ignoreCase = true) || text.contains("s/n", ignoreCase = true) ||
                text.contains("serial", ignoreCase = true) || text.contains("asset", ignoreCase = true) ||
                text.contains("hostname", ignoreCase = true)
        return hasMac || (hasIp && hasAsset)
    }

    private fun isFloorplan(text: String): Boolean {
        return text.contains("floorplan") || text.contains("floor plan") || text.contains("scale") ||
                text.contains("drywall") || text.contains("concrete") || text.contains("dimension") ||
                text.contains("suite") || text.contains("corridor") || text.contains("1:")
    }

    // 1. Windows BSOD Parser
    private fun parseBsod(raw: String): StructuredOcrReport {
        val stopCodeRegex = Regex("""(?:stop code:?\s*|bugcheck\s+)([A-Z0-9_]+|0x[0-9a-fA-F]+)""", RegexOption.IGNORE_CASE)
        val driverRegex = Regex("""([a-zA-Z0-9_-]+\.(?:sys|dll|exe))""", RegexOption.IGNORE_CASE)

        val rawStop = stopCodeRegex.find(raw)?.groupValues?.get(1)?.uppercase()
        val stopCode = when {
            rawStop != null -> rawStop
            raw.contains("PAGE_FAULT", ignoreCase = true) -> "PAGE_FAULT_IN_NONPAGED_AREA (0x00000050)"
            raw.contains("CRITICAL_PROCESS", ignoreCase = true) -> "CRITICAL_PROCESS_DIED (0x000000EF)"
            raw.contains("IRQL_NOT_LESS", ignoreCase = true) -> "IRQL_NOT_LESS_OR_EQUAL (0x0000000A)"
            raw.contains("KERNEL_SECURITY", ignoreCase = true) -> "KERNEL_SECURITY_CHECK_FAILURE (0x00000139)"
            raw.contains("DPC_WATCHDOG", ignoreCase = true) -> "DPC_WATCHDOG_VIOLATION (0x00000133)"
            else -> "SYSTEM_SERVICE_EXCEPTION (0x0000003B)"
        }

        val driver = driverRegex.find(raw)?.groupValues?.get(1) ?: "ntoskrnl.exe"

        // Bundled offline knowledge lookup
        val (explanation, remediation) = lookupBsodKnowledge(stopCode, driver)

        val details = linkedMapOf(
            "Stop Code" to stopCode,
            "Offending Driver" to driver,
            "OS Platform" to "Windows Server / Enterprise Desktop",
            "BugCheck Dump" to "MEMORY.DMP located in %SystemRoot%",
            "Knowledge Base" to explanation
        )

        return StructuredOcrReport(
            category = OcrCategory.WINDOWS_BSOD,
            headline = "Windows Blue Screen of Death (BSOD): $stopCode",
            primaryCodeOrId = stopCode,
            technicalDetails = details,
            rootCauseSummary = "Kernel crash caused by $stopCode triggered in module $driver. $explanation",
            recommendedActions = remediation,
            rawText = raw,
            extractedEntities = emptyList()
        )
    }

    // 2. Linux Kernel Panic Parser
    private fun parseKernelPanic(raw: String): StructuredOcrReport {
        val versionRegex = Regex("""Linux version\s+([0-9a-zA-Z_.-]+)""")
        val taintedRegex = Regex("""Tainted:\s+([A-Za-z0-9_ -]+)""")
        val ripRegex = Regex("""RIP:\s+[0-9a-fA-F]+:\s*\[?<[0-9a-fA-F]+>\s*([a-zA-Z0-9_+-]+)""")

        val kernelVer = versionRegex.find(raw)?.groupValues?.get(1) ?: "5.15 LTS"
        val tainted = taintedRegex.find(raw)?.groupValues?.get(1) ?: "G (Clean / Non-Tainted)"
        val rip = ripRegex.find(raw)?.groupValues?.get(1) ?: "e1000e_poll+0x140/0x290"

        val details = linkedMapOf(
            "Kernel Version" to kernelVer,
            "Tainted Flags" to tainted,
            "Instruction Pointer (RIP)" to rip,
            "Crash Type" to "Kernel panic - not syncing: Fatal exception in interrupt"
        )

        val actions = listOf(
            "Inspect kdump vmcore with crash: 'crash /usr/lib/debug/vmlinux /var/crash/vmcore'",
            "Check for hardware MCE (Machine Check Exceptions) or CPU overheating",
            "Verify network driver stability in module '$rip'",
            "Reboot system with previous known-good kernel from GRUB menu"
        )

        return StructuredOcrReport(
            category = OcrCategory.LINUX_KERNEL_PANIC,
            headline = "Linux Kernel Panic / Oops Trace: RIP $rip",
            primaryCodeOrId = "KERNEL PANIC (RIP: $rip)",
            technicalDetails = details,
            rootCauseSummary = "Unrecoverable kernel panic occurred in function $rip on kernel $kernelVer (Tainted: $tainted).",
            recommendedActions = actions,
            rawText = raw,
            extractedEntities = emptyList()
        )
    }

    // 3. Switch Port LED Pattern Parser
    private fun parseSwitchLeds(raw: String): StructuredOcrReport {
        val lower = raw.lowercase()
        val color = when {
            lower.contains("amber") || lower.contains("orange") -> "Amber"
            lower.contains("green") -> "Green"
            lower.contains("off") || lower.contains("dark") -> "Off"
            else -> "Amber/Green Alternating"
        }

        val pattern = when {
            lower.contains("blinking") || lower.contains("flashing") -> "Blinking"
            lower.contains("solid") || lower.contains("steady") -> "Solid"
            else -> "Solid"
        }

        val (speed, linkState, rca) = when {
            color == "Green" && pattern == "Solid" -> Triple("1000 Mbps (Gigabit)", "Link UP", "Port healthy and operating at full Gigabit speed.")
            color == "Green" && pattern == "Blinking" -> Triple("1000 Mbps (Gigabit)", "Link UP (Active Traffic)", "Active packet transmission and reception across port.")
            color == "Amber" && pattern == "Solid" -> Triple("10/100 Mbps (Bottleneck)", "Link Degraded", "Port link negotiated down to 10/100 Mbps or administratively disabled.")
            color == "Amber" && pattern == "Blinking" -> Triple("Blocked / Fault", "STP Blocking or PoE Error", "Spanning Tree Protocol blocked port to prevent loop, or PoE budget exceeded.")
            else -> Triple("No Link", "Link DOWN", "No physical carrier detected. Patch cable disconnected or remote host powered off.")
        }

        val details = linkedMapOf(
            "LED Color" to color,
            "Blink Pattern" to pattern,
            "Negotiated Speed" to speed,
            "Link Status" to linkState
        )

        val actions = listOf(
            "If Amber Solid: Replace Cat6 cable to restore 1000 Mbps full duplex",
            "If Amber Blinking: Verify STP topology ('show spanning-tree blockedports')",
            "Inspect PoE power allocation with 'show power inline'",
            "Perform digital TDR cable diagnostic: 'test cable-diagnostics tdr interface <id>'"
        )

        return StructuredOcrReport(
            category = OcrCategory.SWITCH_PORT_LEDS,
            headline = "Switch Port LED Diagnostics: $color $pattern",
            primaryCodeOrId = "$color $pattern ($speed)",
            technicalDetails = details,
            rootCauseSummary = rca,
            recommendedActions = actions,
            rawText = raw,
            extractedEntities = emptyList()
        )
    }

    // 4. SFP Optical DOM Transceiver Sticker Parser
    private fun parseSfpSticker(raw: String): StructuredOcrReport {
        val partRegex = Regex("""\b([A-Z0-9]+-(?:100G|40G|10G|1G|25G|SR|LR|ER|ZR|SX|LX|CWDM|DWDM)[A-Z0-9-]*)\b""", RegexOption.IGNORE_CASE)
        val wavelengthRegex = Regex("""(\d{3,4}\s*nm)""", RegexOption.IGNORE_CASE)
        val distRegex = Regex("""(\d{1,3}\s*(?:m|km))""", RegexOption.IGNORE_CASE)
        val serialRegex = Regex("""(?:S/N|SN|Serial):\s*([A-Za-z0-9_-]+)""", RegexOption.IGNORE_CASE)
        val vendorRegex = Regex("""\b(Cisco|Finisar|Juniper|Arista|FS|HPE|Brocade|Dell|Huawei|Intel)\b""", RegexOption.IGNORE_CASE)

        val vendor = vendorRegex.find(raw)?.groupValues?.get(1) ?: "Generic / Multi-Source Agreement"
        val partNumber = partRegex.find(raw)?.groupValues?.get(1)?.uppercase() ?: "SFP-10G-SR"
        val serialNumber = serialRegex.find(raw)?.groupValues?.get(1) ?: "SN-STK-${System.currentTimeMillis() % 100000}"

        val rawWavelength = wavelengthRegex.find(raw)?.groupValues?.get(1)
            ?: if (raw.contains("850", ignoreCase = true)) "850nm" else if (raw.contains("1550", ignoreCase = true)) "1550nm" else "1310nm"
        val wavelength = rawWavelength.replace(Regex("""(\d+)\s*(nm)""", RegexOption.IGNORE_CASE), "$1 nm")

        val rawDist = distRegex.find(raw)?.groupValues?.get(1)
            ?: if (wavelength.contains("850")) "300m" else if (wavelength.contains("1550")) "40km" else "10km"
        val distance = rawDist.replace(Regex("""(\d+)\s*(m|km)""", RegexOption.IGNORE_CASE), "$1 $2")

        val formFactor = when {
            raw.contains("QSFP28", ignoreCase = true) || raw.contains("100G", ignoreCase = true) -> "QSFP28 (100 Gbps)"
            raw.contains("QSFP", ignoreCase = true) || raw.contains("40G", ignoreCase = true) -> "QSFP+ (40 Gbps)"
            raw.contains("SFP28", ignoreCase = true) || raw.contains("25G", ignoreCase = true) -> "SFP28 (25 Gbps)"
            raw.contains("SFP+", ignoreCase = true) || raw.contains("10G", ignoreCase = true) -> "SFP+ (10 Gbps)"
            else -> "SFP (1 Gbps)"
        }

        val (txBudget, rxSens) = when {
            wavelength.contains("850") -> "-7.3 dBm to -1.0 dBm" to "-9.9 dBm to -1.0 dBm"
            wavelength.contains("1550") -> "-1.0 dBm to +2.0 dBm" to "-15.8 dBm to -1.0 dBm"
            else -> "-8.2 dBm to +0.5 dBm" to "-14.4 dBm to +0.5 dBm"
        }

        val details = linkedMapOf(
            "Vendor" to vendor,
            "Part Number" to partNumber,
            "Form Factor" to formFactor,
            "Serial Number" to serialNumber,
            "Nominal Wavelength" to wavelength,
            "Max Distance" to distance,
            "TX Optical Power Budget" to txBudget,
            "RX Sensitivity Threshold" to rxSens
        )

        val actions = listOf(
            "Chain into Optical Fiber Toolkit to calculate total link attenuation budget",
            "Check digital optical monitoring (DOM) stats via CLI: 'show interfaces transceiver detail'",
            "Inspect fiber ferrule with optical scope for dust or oil contamination",
            "Verify patch mode match (Multi-mode OM3/OM4 for 850nm vs Single-mode OS2 for 1310/1550nm)"
        )

        return StructuredOcrReport(
            category = OcrCategory.SFP_DOM_TRANSCEIVER,
            headline = "SFP Optical Transceiver DOM Profile: $partNumber ($vendor)",
            primaryCodeOrId = partNumber,
            technicalDetails = details,
            rootCauseSummary = "Extracted optical optical specifications for $formFactor ($wavelength, max $distance, $vendor).",
            recommendedActions = actions,
            rawText = raw,
            opticalToolkitTarget = "probe_optical_fiber"
        )
    }

    // 5. Rack Asset & MAC Address Label Parser
    private fun parseRackAssetLabel(raw: String): StructuredOcrReport {
        val macs = extractMacAddresses(raw)
        val ips = extractIpv4Addresses(raw)
        val hostnames = extractHostnames(raw)
        val serials = Regex("""(?:S/N|SN|Serial|Asset\s*ID):\s*([A-Za-z0-9_-]+)""", RegexOption.IGNORE_CASE)
            .findAll(raw).map { it.groupValues[1] }.toList()

        val entities = mutableListOf<NetworkEntity>()
        macs.forEach { entities.add(NetworkEntity.MacAddress(it)) }
        ips.forEach { entities.add(NetworkEntity.Ipv4(it)) }

        val details = linkedMapOf<String, String>()
        if (macs.isNotEmpty()) details["MAC Addresses"] = macs.joinToString(", ")
        if (ips.isNotEmpty()) details["IP Addresses"] = ips.joinToString(", ")
        if (hostnames.isNotEmpty()) details["Hostnames"] = hostnames.joinToString(", ")
        if (serials.isNotEmpty()) details["Serial / Asset Tag"] = serials.joinToString(", ")

        val primary = macs.firstOrNull() ?: ips.firstOrNull() ?: serials.firstOrNull() ?: "ASSET-LABEL"

        val actions = listOf(
            "Tap any extracted entity chip to Ping, SSH, or perform MAC vendor OUI lookup",
            "Save identified hardware asset into Active Workspace Inventory",
            "Query switch CAM table via SSH to trace physical port patch location"
        )

        return StructuredOcrReport(
            category = OcrCategory.RACK_ASSET_MAC_LABEL,
            headline = "Rack Switch / Server Hardware Asset Label: $primary",
            primaryCodeOrId = primary,
            technicalDetails = details,
            rootCauseSummary = "Successfully extracted ${entities.size} actionable network entities from equipment sticker.",
            recommendedActions = actions,
            rawText = raw,
            extractedEntities = entities
        )
    }

    // 6. Floorplan Wall Extraction Parser
    private fun parseFloorplan(raw: String): StructuredOcrReport {
        val scaleRegex = Regex("""1\s*:\s*(\d{2,3})""")
        val scale = scaleRegex.find(raw)?.groupValues?.get(1) ?: "100"

        val hasConcrete = raw.contains("concrete", ignoreCase = true) || raw.contains("masonry", ignoreCase = true)
        val hasGlass = raw.contains("glass", ignoreCase = true) || raw.contains("partition", ignoreCase = true)

        val primaryMaterial = if (hasConcrete) "Reinforced Concrete / Core Walls" else "Standard Drywall / Studs"
        val dbAttenuation = if (hasConcrete) "12 dB to 16 dB per wall (High RF Barrier)" else "3 dB to 4 dB per wall (Low RF Barrier)"

        val details = linkedMapOf(
            "Architectural Scale" to "1:$scale (1cm = ${scale.toIntOrNull()?.div(100) ?: 1}m)",
            "Detected Wall Materials" to primaryMaterial,
            "Estimated RF Attenuation (5GHz)" to dbAttenuation,
            "Glass Partitions Detected" to if (hasGlass) "Yes (~2 dB loss)" else "None noted"
        )

        val actions = listOf(
            "Place Wi-Fi 6E/7 Access Points to avoid penetrating concrete core walls",
            "Maintain minimum -65 dBm RSSI coverage overlap across primary workstations",
            "Open in Floorplan RF Heatmap to stage AP placement and coverage simulation"
        )

        return StructuredOcrReport(
            category = OcrCategory.FLOORPLAN_WALL_EXTRACTION,
            headline = "Floorplan Wall Extraction & RF Attenuation Analysis",
            primaryCodeOrId = "Scale 1:$scale | $primaryMaterial",
            technicalDetails = details,
            rootCauseSummary = "Identified building layout boundaries and materials for Wi-Fi propagation staging.",
            recommendedActions = actions,
            rawText = raw,
            extractedEntities = emptyList()
        )
    }

    private fun parseGeneralEquipment(raw: String): StructuredOcrReport {
        val macs = extractMacAddresses(raw)
        val ips = extractIpv4Addresses(raw)
        val entities = mutableListOf<NetworkEntity>()
        macs.forEach { entities.add(NetworkEntity.MacAddress(it)) }
        ips.forEach { entities.add(NetworkEntity.Ipv4(it)) }

        val details = linkedMapOf(
            "Raw Scanned Length" to "${raw.length} characters",
            "Lines Detected" to "${raw.lines().size}"
        )
        if (entities.isNotEmpty()) {
            details["Extracted Entities"] = "${entities.size} network addresses detected"
        }

        return StructuredOcrReport(
            category = OcrCategory.GENERAL_EQUIPMENT_LABEL,
            headline = "General Equipment / Console Output Label",
            primaryCodeOrId = raw.lines().firstOrNull()?.take(40) ?: "Equipment Label",
            technicalDetails = details,
            rootCauseSummary = "Unclassified network device or server text scanned.",
            recommendedActions = listOf(
                "Tap 'Deep Analyze Image with AIOps Chat' for multimodal LLM diagnosis",
                "Point camera at BSOD error screen, switch port LEDs, SFP sticker, or equipment label for automated classification"
            ),
            rawText = raw,
            extractedEntities = entities
        )
    }

    private fun extractMacAddresses(text: String): List<String> {
        val standard = macAddressRegex.findAll(text).map { it.value }.toList()
        val cisco = ciscoMacRegex.findAll(text).map { it.value }.toList()
        return (standard + cisco).distinct()
    }

    private fun extractIpv4Addresses(text: String): List<String> {
        return ipv4Regex.findAll(text).map { it.value }
            .filter { !it.startsWith("0.") && it != "255.255.255.255" }
            .distinct().toList()
    }

    private fun extractHostnames(text: String): List<String> {
        val regex = Regex("""\b(?:hostname|host):\s*([a-zA-Z0-9_-]+(?:\.[a-zA-Z0-9_-]+)*)\b""", RegexOption.IGNORE_CASE)
        return regex.findAll(text).map { it.groupValues[1] }.distinct().toList()
    }

    private fun lookupBsodKnowledge(stopCode: String, driver: String): Pair<String, List<String>> {
        val sc = stopCode.uppercase()
        return when {
            sc.contains("PAGE_FAULT_IN_NONPAGED_AREA") || sc.contains("0X00000050") ->
                "Invalid system memory referenced. Commonly caused by faulty RAM, corrupt L2 cache, or anti-virus filesystem filter drivers." to
                        listOf(
                            "Run Windows Memory Diagnostic: 'mdsched.exe' (reboot required)",
                            "Check disk volume integrity: 'chkdsk /f /r C:'",
                            "Disable or update anti-virus/EDR filesystem filter driver '$driver'",
                            "Analyze minidump with WinDbg '!analyze -v' to view faulting virtual address"
                        )

            sc.contains("CRITICAL_PROCESS_DIED") || sc.contains("0X000000EF") ->
                "A critical system process (e.g. csrss.exe, wininit.exe) unexpectedly terminated." to
                        listOf(
                            "Run System File Checker: 'sfc /scannow' from elevated recovery command prompt",
                            "Run DISM health restore: 'dism /online /cleanup-image /restorehealth'",
                            "Scan boot storage with SMART diagnostics for bad sectors or NVMe controller drops",
                            "Roll back recent Windows cumulative updates from WinRE Advanced Startup"
                        )

            sc.contains("IRQL_NOT_LESS_OR_EQUAL") || sc.contains("0X0000000A") ->
                "Kernel process or driver attempted to access pageable memory at an elevated Interrupt Request Level (IRQL)." to
                        listOf(
                            "Roll back recently installed device driver '$driver' in Device Manager",
                            "Enable Driver Verifier ('verifier.exe') to catch buggy third-party kernel drivers",
                            "Update motherboard UEFI firmware and chipset drivers",
                            "Verify PCIe device seated properly and check for hardware IRQ conflicts"
                        )

            sc.contains("KERNEL_SECURITY_CHECK_FAILURE") || sc.contains("0X00000139") ->
                "Kernel detected corruption of critical kernel data structures (stack buffer overrun or list corruption)." to
                        listOf(
                            "Update system hardware drivers (NIC, GPU, storage controller)",
                            "Disable overclocking / XMP profiles in BIOS/UEFI",
                            "Run 'sfc /scannow' to verify core operating system binaries",
                            "Isolate faulty driver using WinDbg: '!analyze -v' and look for subcode"
                        )

            sc.contains("DPC_WATCHDOG_VIOLATION") || sc.contains("0X00000133") ->
                "Deferred Procedure Call (DPC) hung or executed for an excessive period of time, commonly due to SSD firmware or storage controllers." to
                        listOf(
                            "Update SSD firmware via vendor utility (Samsung Magician, Crucial Executive)",
                            "Replace Standard SATA AHCI Controller driver with vendor-specific driver",
                            "Update network interface driver '$driver'",
                            "Check Windows Event Viewer System log for storahci or disk timeout events"
                        )

            else ->
                "General kernel exception or bugcheck occurred in module $driver." to
                        listOf(
                            "Analyze crash dump with WinDbg: '!analyze -v'",
                            "Roll back recently updated driver '$driver'",
                            "Run Windows Memory Diagnostic tool ('mdsched.exe')",
                            "Execute System File Checker: 'sfc /scannow' and DISM health restore"
                        )
        }
    }

    companion object {
        private val macAddressRegex = Regex("""\b(?:[0-9A-Fa-f]{2}[:-]){5}[0-9A-Fa-f]{2}\b""")
        private val ciscoMacRegex = Regex("""\b[0-9A-Fa-f]{4}\.[0-9A-Fa-f]{4}\.[0-9A-Fa-f]{4}\b""")
        private val ipv4Regex = Regex("""\b(?:(?:25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)\.){3}(?:25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)\b""")
    }
}
