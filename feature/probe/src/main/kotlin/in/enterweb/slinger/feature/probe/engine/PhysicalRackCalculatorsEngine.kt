package `in`.enterweb.slinger.feature.probe.engine

import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.ceil
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

data class Rj45PinSpec(
    val pinNumber: Int,
    val wireColor: String,
    val hexColor: Long, // Color ARGB
    val signalName: String,
    val pairNumber: Int
)

data class CablePinoutSpec(
    val cableName: String,
    val description: String,
    val pinsEndA: List<Rj45PinSpec>,
    val pinsEndB: List<Rj45PinSpec>
)

data class PoeDeviceItem(
    val id: String,
    val name: String,
    val poeClass: String, // "Class 0 (15.4W)", "Class 1 (4.0W)", "Class 2 (6.5W)", "Class 3 (15.4W)", "Class 4 / PoE+ (30W)", "Class 5 / 802.3bt (45W)", "Class 6 / 802.3bt (60W)", "Class 7 / 802.3bt (75W)", "Class 8 / 802.3bt (90W)", "Custom"
    val watts: Double,
    val count: Int,
    val cableLengthMeters: Double = 30.0,
    val isCat6: Boolean = true
)

data class PoeBudgetSummary(
    val switchCapacityWatts: Double,
    val totalDeviceWatts: Double,
    val totalCableLossWatts: Double,
    val totalPseLoadWatts: Double,
    val remainingHeadroomWatts: Double,
    val headroomPercent: Double,
    val isOverloaded: Boolean
)

data class RackDeviceItem(
    val id: String,
    val name: String,
    val uHeight: Int,
    val watts: Double,
    val powerFactor: Double = 0.9,
    val count: Int = 1
)

data class RackCalculationResult(
    val totalRackUnits: Int,
    val totalWatts: Double,
    val totalVa: Double,
    val amps120V: Double,
    val amps208V: Double,
    val amps230V: Double,
    val heatBtuPerHour: Double,
    val coolingTons: Double,
    val upsRuntimeMinutes: Double
)

data class TcpBdpResult(
    val bandwidthMbps: Double,
    val rttMs: Double,
    val bdpBytes: Long,
    val bdpKb: Double,
    val bdpMb: Double,
    val requiredTcpWindowBytes: Long,
    val rfc7323WindowScaleFactor: Int,
    val maxThroughputStandard64kMbps: Double,
    val sysctlCommands: String
)

@Singleton
class PhysicalRackCalculatorsEngine @Inject constructor() {

    fun getPinout(cableType: String): CablePinoutSpec {
        return when (cableType) {
            "T568A" -> CablePinoutSpec(
                cableName = "T568A Standard Straight-Through",
                description = "Standard pinout preferred in government and legacy residential installs.",
                pinsEndA = createT568APins(),
                pinsEndB = createT568APins()
            )
            "T568B" -> CablePinoutSpec(
                cableName = "T568B Standard Straight-Through",
                description = "Most common commercial Ethernet wiring standard globally.",
                pinsEndA = createT568BPins(),
                pinsEndB = createT568BPins()
            )
            "Crossover" -> CablePinoutSpec(
                cableName = "100M/1G Ethernet Crossover Cable",
                description = "T568A on End A and T568B on End B for direct switch-to-switch / PC-to-PC connections.",
                pinsEndA = createT568APins(),
                pinsEndB = createT568BPins()
            )
            "CiscoConsole" -> CablePinoutSpec(
                cableName = "Cisco RJ45-to-DB9 Rollover Console Cable",
                description = "Pin 1 connects to Pin 8 (reversed rollover) for serial console management.",
                pinsEndA = createT568BPins(),
                pinsEndB = createT568BPins().reversed().mapIndexed { idx, p -> p.copy(pinNumber = idx + 1) }
            )
            else -> createDefaultT568BPinout()
        }
    }

    fun calculatePoeBudget(switchWatts: Double, devices: List<PoeDeviceItem>): PoeBudgetSummary {
        var devWatts = 0.0
        var lossWatts = 0.0

        devices.forEach { dev ->
            val pWatts = dev.watts * dev.count
            devWatts += pWatts
            // Resistance loss: Cat5e ~0.188 Ohm/m, Cat6 ~0.147 Ohm/m loop
            val ohmPerM = if (dev.isCat6) 0.147 else 0.188
            val currentAmps = (pWatts / 48.0).coerceAtLeast(0.05)
            val cLoss = (currentAmps.pow(2) * ohmPerM * dev.cableLengthMeters) * dev.count
            lossWatts += cLoss
        }

        val totalPse = devWatts + lossWatts
        val headroom = switchWatts - totalPse
        val headroomPct = if (switchWatts > 0) (headroom / switchWatts * 100.0).coerceIn(-100.0, 100.0) else 0.0

        return PoeBudgetSummary(
            switchCapacityWatts = switchWatts,
            totalDeviceWatts = devWatts,
            totalCableLossWatts = lossWatts,
            totalPseLoadWatts = totalPse,
            remainingHeadroomWatts = headroom,
            headroomPercent = headroomPct,
            isOverloaded = totalPse > switchWatts
        )
    }

    fun calculateRackParameters(
        devices: List<RackDeviceItem>,
        upsVaRating: Double = 1500.0,
        batteryAh: Double = 9.0,
        batteryVolts: Double = 24.0,
        inverterEfficiencyPct: Double = 85.0
    ): RackCalculationResult {
        var uSum = 0
        var wSum = 0.0
        var vaSum = 0.0

        devices.forEach { dev ->
            uSum += dev.uHeight * dev.count
            val itemW = dev.watts * dev.count
            wSum += itemW
            val pf = if (dev.powerFactor in 0.1..1.0) dev.powerFactor else 0.9
            vaSum += itemW / pf
        }

        val amps120 = if (wSum > 0) wSum / (120.0 * 0.9) else 0.0
        val amps208 = if (wSum > 0) wSum / (208.0 * 0.9) else 0.0
        val amps230 = if (wSum > 0) wSum / (230.0 * 0.9) else 0.0

        // 1 Watt = 3.412142 BTU/hr; 1 Cooling Ton = 12,000 BTU/hr
        val btu = wSum * 3.412142
        val tons = btu / 12000.0

        // UPS Runtime calculation: Battery Energy Wh = (V * Ah) * Efficiency
        val battWh = (batteryVolts * batteryAh) * (inverterEfficiencyPct / 100.0)
        val runtimeMin = if (wSum > 0) (battWh / wSum) * 60.0 else 0.0

        return RackCalculationResult(
            totalRackUnits = uSum,
            totalWatts = wSum,
            totalVa = vaSum,
            amps120V = amps120,
            amps208V = amps208,
            amps230V = amps230,
            heatBtuPerHour = btu,
            coolingTons = tons,
            upsRuntimeMinutes = runtimeMin
        )
    }

    fun calculateTcpBdp(bandwidthMbps: Double, rttMs: Double): TcpBdpResult {
        val bwBps = bandwidthMbps * 1_000_000.0
        val rttSec = rttMs / 1000.0

        val bdpBits = bwBps * rttSec
        val bdpBytes = (bdpBits / 8.0).toLong()
        val bdpKb = bdpBytes / 1024.0
        val bdpMb = bdpKb / 1024.0

        // Required TCP Window = BDP in Bytes
        val windowBytes = max(bdpBytes, 65536L)

        // RFC 7323 Window Scale Factor
        val scaleFactor = if (windowBytes > 65535) {
            val bitsNeeded = log2(windowBytes.toDouble() / 65535.0)
            min(14, ceil(bitsNeeded).toInt())
        } else {
            0
        }

        // Max single-stream throughput with standard 64KB window (65535 Bytes)
        val max64kMbps = if (rttMs > 0) (65535.0 * 8.0 / (rttMs / 1000.0)) / 1_000_000.0 else 0.0

        val sysctl = buildString {
            appendLine("# Linux Kernel Network Buffer Tuning for BDP ${String.format(java.util.Locale.US, "%.2f", bdpMb)} MB ($bandwidthMbps Mbps @ ${rttMs}ms RTT)")
            appendLine("sysctl -w net.core.rmem_max=$windowBytes")
            appendLine("sysctl -w net.core.wmem_max=$windowBytes")
            appendLine("sysctl -w net.ipv4.tcp_rmem=\"4096 87380 $windowBytes\"")
            appendLine("sysctl -w net.ipv4.tcp_wmem=\"4096 65536 $windowBytes\"")
            appendLine("sysctl -w net.ipv4.tcp_window_scaling=1")
        }

        return TcpBdpResult(
            bandwidthMbps = bandwidthMbps,
            rttMs = rttMs,
            bdpBytes = bdpBytes,
            bdpKb = bdpKb,
            bdpMb = bdpMb,
            requiredTcpWindowBytes = windowBytes,
            rfc7323WindowScaleFactor = scaleFactor,
            maxThroughputStandard64kMbps = max64kMbps,
            sysctlCommands = sysctl
        )
    }

    private fun createT568APins(): List<Rj45PinSpec> = listOf(
        Rj45PinSpec(1, "White/Green", 0xFFE0F2FE, "TX+", 3),
        Rj45PinSpec(2, "Green", 0xFF16A34A, "TX-", 3),
        Rj45PinSpec(3, "White/Orange", 0xFFFED7AA, "RX+", 2),
        Rj45PinSpec(4, "Blue", 0xFF2563EB, "PoE DC+", 1),
        Rj45PinSpec(5, "White/Blue", 0xFFDBEAFE, "PoE DC+", 1),
        Rj45PinSpec(6, "Orange", 0xFFEA580C, "RX-", 2),
        Rj45PinSpec(7, "White/Brown", 0xFFFEF3C7, "PoE DC-", 4),
        Rj45PinSpec(8, "Brown", 0xFF78350F, "PoE DC-", 4)
    )

    private fun createT568BPins(): List<Rj45PinSpec> = listOf(
        Rj45PinSpec(1, "White/Orange", 0xFFFED7AA, "TX+", 2),
        Rj45PinSpec(2, "Orange", 0xFFEA580C, "TX-", 2),
        Rj45PinSpec(3, "White/Green", 0xFFE0F2FE, "RX+", 3),
        Rj45PinSpec(4, "Blue", 0xFF2563EB, "PoE DC+", 1),
        Rj45PinSpec(5, "White/Blue", 0xFFDBEAFE, "PoE DC+", 1),
        Rj45PinSpec(6, "Green", 0xFF16A34A, "RX-", 3),
        Rj45PinSpec(7, "White/Brown", 0xFFFEF3C7, "PoE DC-", 4),
        Rj45PinSpec(8, "Brown", 0xFF78350F, "PoE DC-", 4)
    )

    private fun createDefaultT568BPinout(): CablePinoutSpec {
        return CablePinoutSpec("T568B", "Default T568B Pinout", createT568BPins(), createT568BPins())
    }
}
