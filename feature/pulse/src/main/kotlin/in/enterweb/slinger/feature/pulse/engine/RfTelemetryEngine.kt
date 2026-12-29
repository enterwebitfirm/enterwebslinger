package `in`.enterweb.slinger.feature.pulse.engine

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorManager
import android.location.LocationManager
import android.os.Build
import android.telephony.CellIdentityLte
import android.telephony.CellIdentityNr
import android.telephony.CellInfo
import android.telephony.CellInfoGsm
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.CellInfoWcdma
import android.telephony.CellSignalStrengthLte
import android.telephony.CellSignalStrengthNr
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import android.telephony.TelephonyCallback
import android.telephony.TelephonyDisplayInfo
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

data class RealCellularData(
    val tech: String,
    val pci: Int?,
    val arfcn: Int?,
    val rsrpDbm: Int?,
    val rsrqDb: Int?,
    val sinrDb: Float?,
    val isRegistered: Boolean,
    val operatorAlpha: String? = null,
    val cellId: Long? = null,
    val nodeBId: Long? = null,
    val sectorId: Int? = null,
    val tac: Int? = null,
    val band: String = "",
    val dlFrequencyMhz: Double? = null,
    val cqi: Int? = null,
    val timingAdvance: Int? = null,
    val overrideNetworkType: String? = null,
    val simSlotIndex: Int = 0,
    val simCarrierName: String? = null,
    val isNsaAnchor: Boolean = false
)

object CellularBandCalculator {
    data class BandInfo(val bandName: String, val dlFrequencyMhz: Double?)

    fun calculateLteBand(earfcn: Int): BandInfo {
        if (earfcn <= 0 || earfcn == Integer.MAX_VALUE) return BandInfo("LTE", null)
        return when (earfcn) {
            in 0..599 -> BandInfo("B1 (2100 FDD)", 2110.0 + (earfcn - 0) * 0.1)
            in 600..1199 -> BandInfo("B2 (1900 FDD)", 1930.0 + (earfcn - 600) * 0.1)
            in 1200..1949 -> BandInfo("B3 (1800 FDD)", 1805.0 + (earfcn - 1200) * 0.1)
            in 1950..2399 -> BandInfo("B4 (AWS-1)", 2110.0 + (earfcn - 1950) * 0.1)
            in 2400..2649 -> BandInfo("B5 (850 FDD)", 869.0 + (earfcn - 2400) * 0.1)
            in 2750..3449 -> BandInfo("B7 (2600 FDD)", 2620.0 + (earfcn - 2750) * 0.1)
            in 3450..3799 -> BandInfo("B8 (900 FDD)", 925.0 + (earfcn - 3450) * 0.1)
            in 6150..6599 -> BandInfo("B20 (800 DD)", 791.0 + (earfcn - 6150) * 0.1)
            in 9210..9659 -> BandInfo("B28 (700 APT)", 758.0 + (earfcn - 9210) * 0.1)
            in 38650..39649 -> BandInfo("B40 (2300 TDD)", 2300.0 + (earfcn - 38650) * 0.1)
            in 39650..41589 -> BandInfo("B41 (2500 TDD)", 2496.0 + (earfcn - 39650) * 0.1)
            else -> BandInfo("LTE EARFCN $earfcn", null)
        }
    }

    fun calculateNrBand(nrarfcn: Int): BandInfo {
        if (nrarfcn <= 0 || nrarfcn == Integer.MAX_VALUE) return BandInfo("5G NR", null)
        return when (nrarfcn) {
            in 422000..434000 -> BandInfo("n1 (2100)", 2110.0 + (nrarfcn - 422000) * 0.005)
            in 361000..376000 -> BandInfo("n3 (1800)", 1805.0 + (nrarfcn - 361000) * 0.005)
            in 151600..160600 -> BandInfo("n28 (700 APT)", 758.0 + (nrarfcn - 151600) * 0.005)
            in 460000..480000 -> BandInfo("n40 (2300 TDD)", 2300.0 + (nrarfcn - 460000) * 0.005)
            in 499200..537999 -> BandInfo("n41 (2500 TDD)", 2496.0 + (nrarfcn - 499200) * 0.015)
            in 620000..653333 -> BandInfo("n78 (3.5 GHz)", 3300.0 + (nrarfcn - 620000) * 0.015)
            in 620000..680000 -> BandInfo("n77 (3.7 GHz)", 3300.0 + (nrarfcn - 620000) * 0.015)
            else -> {
                val freq = if (nrarfcn in 0..599999) nrarfcn * 0.005 else if (nrarfcn in 600000..2016666) 3000.0 + (nrarfcn - 600000) * 0.015 else null
                BandInfo("NRARFCN $nrarfcn", freq)
            }
        }
    }

    fun sanitizeRsrp(value: Int): Int? =
        if (value != Integer.MAX_VALUE && value in -140..-43) value else null

    fun sanitizeRsrq(value: Int): Int? =
        if (value != Integer.MAX_VALUE && value in -34..3) value else null

    fun sanitizeSinr(value: Float): Float? =
        if (value.toInt() != Integer.MAX_VALUE && value in -23.0f..40.0f) value else null

    fun sanitizeCqi(value: Int): Int? =
        if (value != Integer.MAX_VALUE && value in 1..15) value else null

    fun sanitizeTimingAdvance(value: Int): Int? =
        if (value != Integer.MAX_VALUE && value in 0..1282) value else null

    fun sanitizePci(value: Int): Int? =
        if (value != Integer.MAX_VALUE && value in 0..1007) value else null

    fun sanitizeCellId(value: Long): Long? =
        if (value != Long.MAX_VALUE && value > 0 && value != 0x7FFFFFFF_FFFFFFFFL && value != 0xFFFFFFFFL && value != 2147483647L) value else null

    fun sanitizeTac(value: Int): Int? =
        if (value != Integer.MAX_VALUE && value in 1..65535) value else null
}

data class ScannedBleBeacon(
    val address: String,
    val name: String?,
    val rssiDbm: Int,
    val txPowerDbm: Int?,
    val serviceUuids: List<String> = emptyList(),
    val timestampMs: Long = System.currentTimeMillis(),
    val vendor: String? = null,
    val isConnectable: Boolean = true,
    val manufacturerId: Int? = null,
    val iotPayload: DecodedIotPayload? = null
)

data class OnDeviceSensorReading(
    val name: String,
    val typeName: String,
    val value: String,
    val isAvailable: Boolean
)

class BluetoothDisabledException(message: String = "Bluetooth adapter is disabled. Please enable Bluetooth in settings.") : Exception(message)
class BleScanThrottleException(message: String = "BLE scan throttled: maximum 4 scans per 30 seconds allowed by Android.") : Exception(message)
class BleScanException(val errorCode: Int, message: String) : Exception(message)

fun mapBleScanErrorCode(errorCode: Int): String = when (errorCode) {
    ScanCallback.SCAN_FAILED_ALREADY_STARTED -> "Scan already started (error 1)"
    ScanCallback.SCAN_FAILED_APPLICATION_REGISTRATION_FAILED -> "BLE app registration failed (error 2)"
    ScanCallback.SCAN_FAILED_INTERNAL_ERROR -> "Internal Bluetooth controller error (error 3)"
    ScanCallback.SCAN_FAILED_FEATURE_UNSUPPORTED -> "BLE scanning unsupported on this hardware (error 4)"
    ScanCallback.SCAN_FAILED_OUT_OF_HARDWARE_RESOURCES -> "Out of hardware scan filter resources (error 5)"
    ScanCallback.SCAN_FAILED_SCANNING_TOO_FREQUENTLY -> "Scan dropped: scanning too frequently (error 6)"
    else -> "Scan failed with unknown error code: $errorCode"
}

@Singleton
@SuppressLint("MissingPermission")
class RfTelemetryEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val ouiVendorLookup: OuiVendorLookup
) {

    private val telephonyManager = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    private val scanTimestamps = ArrayDeque<Long>()
    private val scanThrottleLock = Any()

    private var currentOverrideType: String? = null

    fun isBluetoothEnabled(): Boolean = bluetoothManager?.adapter?.isEnabled == true
    fun isLocationEnabled(): Boolean = locationManager.isLocationEnabled

    fun hasNearbyDevicesPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun hasPhoneStatePermission(): Boolean {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
    }

    private fun checkScanThrottle(): Boolean = synchronized(scanThrottleLock) {
        val now = System.currentTimeMillis()
        while (scanTimestamps.isNotEmpty() && now - scanTimestamps.first() > 30_000L) {
            scanTimestamps.removeFirst()
        }
        if (scanTimestamps.size >= 4) {
            false
        } else {
            scanTimestamps.addLast(now)
            true
        }
    }

    private suspend fun fetchCellInfo(targetTelephony: TelephonyManager): List<CellInfo>? {
        return try {
            withTimeoutOrNull(2500L) {
                suspendCancellableCoroutine<List<CellInfo>?> { cont ->
                    try {
                        targetTelephony.requestCellInfoUpdate(
                            Dispatchers.IO.asExecutor(),
                            object : TelephonyManager.CellInfoCallback() {
                                override fun onCellInfo(cellInfo: MutableList<CellInfo>) {
                                    if (cont.isActive) cont.resume(cellInfo)
                                }

                                override fun onError(errorCode: Int, detail: Throwable?) {
                                    if (cont.isActive) cont.resume(targetTelephony.allCellInfo)
                                }
                            }
                        )
                    } catch (_: Exception) {
                        if (cont.isActive) cont.resume(targetTelephony.allCellInfo)
                    }
                }
            } ?: targetTelephony.allCellInfo
        } catch (_: SecurityException) {
            emptyList()
        }
    }

    // Samsung One UI Cellular Fix: requestCellInfoUpdate combined with fallback + Dual-SIM
    suspend fun getCellularTelemetry(): List<RealCellularData> = withContext(Dispatchers.IO) {
        val subscriptionManager = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
        val activeSubs = try {
            if (hasPhoneStatePermission()) subscriptionManager?.activeSubscriptionInfoList else null
        } catch (_: SecurityException) {
            null
        }

        if (!activeSubs.isNullOrEmpty()) {
            val combined = mutableListOf<RealCellularData>()
            for (sub in activeSubs) {
                val subTelephony = telephonyManager.createForSubscriptionId(sub.subscriptionId)
                val subCellInfo = fetchCellInfo(subTelephony)
                val defaultOp = sub.carrierName?.toString() ?: subTelephony.networkOperatorName.ifBlank { null }
                combined.addAll(parseCellInfoList(subCellInfo, simSlot = sub.simSlotIndex, carrierName = defaultOp))
            }
            combined.sortedWith(
                compareByDescending<RealCellularData> { it.isRegistered }
                    .thenBy { it.simSlotIndex }
                    .thenByDescending { it.rsrpDbm ?: -150 }
            )
        } else {
            val cellInfoList = fetchCellInfo(telephonyManager)
            parseCellInfoList(cellInfoList, simSlot = 0, carrierName = telephonyManager.networkOperatorName.ifBlank { null })
        }
    }

    fun parseCellInfoList(
        cellInfoList: List<CellInfo>?,
        simSlot: Int = 0,
        carrierName: String? = null
    ): List<RealCellularData> {
        val results = mutableListOf<RealCellularData>()
        val defaultOperator = carrierName ?: telephonyManager.networkOperatorName.ifBlank { null }

        cellInfoList?.forEach { info ->
            when (info) {
                is CellInfoNr -> {
                    val identity = info.cellIdentity as? CellIdentityNr
                    val strength = info.cellSignalStrength as? CellSignalStrengthNr
                    val pci = identity?.pci?.let { CellularBandCalculator.sanitizePci(it) }
                    val nrarfcn = if (identity?.nrarfcn != null && identity.nrarfcn != Integer.MAX_VALUE && identity.nrarfcn > 0) identity.nrarfcn else null
                    val nci = identity?.nci?.let { CellularBandCalculator.sanitizeCellId(it) }
                    val rsrp = strength?.ssRsrp?.let { CellularBandCalculator.sanitizeRsrp(it) }
                    val rsrq = strength?.ssRsrq?.let { CellularBandCalculator.sanitizeRsrq(it) }
                    val sinr = strength?.ssSinr?.let { CellularBandCalculator.sanitizeSinr(it.toFloat()) }
                    val operator = identity?.operatorAlphaLong?.toString() ?: defaultOperator

                    val bandInfo = nrarfcn?.let { CellularBandCalculator.calculateNrBand(it) }
                        ?: CellularBandCalculator.BandInfo("5G NR", null)

                    val gNodeBId = nci?.let { it shr 14 }
                    val sectorId = nci?.let { (it and 0x3FFF).toInt() }

                    results.add(
                        RealCellularData(
                            tech = "5G NR",
                            pci = pci,
                            arfcn = nrarfcn,
                            rsrpDbm = rsrp,
                            rsrqDb = rsrq,
                            sinrDb = sinr,
                            isRegistered = info.isRegistered,
                            operatorAlpha = operator,
                            cellId = nci,
                            nodeBId = gNodeBId,
                            sectorId = sectorId,
                            band = bandInfo.bandName,
                            dlFrequencyMhz = bandInfo.dlFrequencyMhz,
                            overrideNetworkType = currentOverrideType,
                            simSlotIndex = simSlot,
                            simCarrierName = carrierName
                        )
                    )
                }

                is CellInfoLte -> {
                    val identity = info.cellIdentity
                    val strength = info.cellSignalStrength
                    val pci = CellularBandCalculator.sanitizePci(identity.pci)
                    val earfcn = if (identity.earfcn != Integer.MAX_VALUE && identity.earfcn > 0) identity.earfcn else null
                    val ci = CellularBandCalculator.sanitizeCellId(identity.ci.toLong())
                    val tac = CellularBandCalculator.sanitizeTac(identity.tac)
                    val rsrp = CellularBandCalculator.sanitizeRsrp(strength.rsrp)
                    val rsrq = CellularBandCalculator.sanitizeRsrq(strength.rsrq)
                    val sinr = CellularBandCalculator.sanitizeSinr(strength.rssnr.toFloat())
                    val cqi = CellularBandCalculator.sanitizeCqi(strength.cqi)
                    val ta = CellularBandCalculator.sanitizeTimingAdvance(strength.timingAdvance)
                    val operator = identity.operatorAlphaLong?.toString() ?: defaultOperator

                    val bandInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && identity.bands.isNotEmpty()) {
                        val dlFreq = earfcn?.let { CellularBandCalculator.calculateLteBand(it).dlFrequencyMhz }
                        CellularBandCalculator.BandInfo("B${identity.bands.joinToString("/")}", dlFreq)
                    } else {
                        earfcn?.let { CellularBandCalculator.calculateLteBand(it) } ?: CellularBandCalculator.BandInfo("LTE", null)
                    }

                    val eNodeBId = ci?.let { it shr 8 }
                    val sectorId = ci?.let { (it and 0xFF).toInt() }
                    val isNsa = (currentOverrideType?.contains("5G") == true && info.isRegistered)

                    results.add(
                        RealCellularData(
                            tech = "4G LTE",
                            pci = pci,
                            arfcn = earfcn,
                            rsrpDbm = rsrp,
                            rsrqDb = rsrq,
                            sinrDb = sinr,
                            isRegistered = info.isRegistered,
                            operatorAlpha = operator,
                            cellId = ci,
                            nodeBId = eNodeBId,
                            sectorId = sectorId,
                            tac = tac,
                            band = bandInfo.bandName,
                            dlFrequencyMhz = bandInfo.dlFrequencyMhz,
                            cqi = cqi,
                            timingAdvance = ta,
                            overrideNetworkType = currentOverrideType,
                            simSlotIndex = simSlot,
                            simCarrierName = carrierName,
                            isNsaAnchor = isNsa
                        )
                    )
                }

                is CellInfoWcdma -> {
                    val psc = CellularBandCalculator.sanitizePci(info.cellIdentity.psc)
                    val uarfcn = if (info.cellIdentity.uarfcn != Integer.MAX_VALUE && info.cellIdentity.uarfcn > 0) info.cellIdentity.uarfcn else null
                    val cid = CellularBandCalculator.sanitizeCellId(info.cellIdentity.cid.toLong())
                    val dbm = CellularBandCalculator.sanitizeRsrp(info.cellSignalStrength.dbm)
                    results.add(
                        RealCellularData(
                            tech = "3G WCDMA",
                            pci = psc,
                            arfcn = uarfcn,
                            rsrpDbm = dbm,
                            rsrqDb = null,
                            sinrDb = null,
                            isRegistered = info.isRegistered,
                            operatorAlpha = defaultOperator,
                            cellId = cid,
                            band = "UMTS",
                            simSlotIndex = simSlot,
                            simCarrierName = carrierName
                        )
                    )
                }

                is CellInfoGsm -> {
                    val cid = CellularBandCalculator.sanitizeCellId(info.cellIdentity.cid.toLong())
                    val arfcn = if (info.cellIdentity.arfcn != Integer.MAX_VALUE && info.cellIdentity.arfcn > 0) info.cellIdentity.arfcn else null
                    val dbm = CellularBandCalculator.sanitizeRsrp(info.cellSignalStrength.dbm)
                    results.add(
                        RealCellularData(
                            tech = "2G GSM",
                            pci = if (info.cellIdentity.bsic != Integer.MAX_VALUE) info.cellIdentity.bsic else null,
                            arfcn = arfcn,
                            rsrpDbm = dbm,
                            rsrqDb = null,
                            sinrDb = null,
                            isRegistered = info.isRegistered,
                            operatorAlpha = defaultOperator,
                            cellId = cid,
                            band = "GSM",
                            simSlotIndex = simSlot,
                            simCarrierName = carrierName
                        )
                    )
                }
            }
        }

        return results.sortedWith(
            compareByDescending<RealCellularData> { it.isRegistered }
                .thenBy { it.simSlotIndex }
                .thenByDescending { it.rsrpDbm ?: -150 }
        )
    }

    // TelephonyCallback registration for continuous cellular updates
    fun registerTelephonyCallback(
        onCellInfoUpdated: (List<RealCellularData>) -> Unit
    ): TelephonyCallback? {
        val callback = object : TelephonyCallback(),
            TelephonyCallback.CellInfoListener,
            TelephonyCallback.DisplayInfoListener {

            override fun onCellInfoChanged(cellInfo: MutableList<CellInfo>) {
                onCellInfoUpdated(parseCellInfoList(cellInfo))
            }

            override fun onDisplayInfoChanged(telephonyDisplayInfo: TelephonyDisplayInfo) {
                currentOverrideType = when (telephonyDisplayInfo.overrideNetworkType) {
                    TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_ADVANCED -> "5G Ultra Capacity (NR-Advanced)"
                    TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_NSA -> "5G NSA (Non-Standalone)"
                    TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_LTE_ADVANCED_PRO -> "4G LTE Advanced Pro"
                    TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_LTE_CA -> "4G LTE-CA (Carrier Aggregation)"
                    else -> null
                }
            }
        }

        try {
            telephonyManager.registerTelephonyCallback(context.mainExecutor, callback)
            return callback
        } catch (_: SecurityException) {
            return null
        }
    }

    fun unregisterTelephonyCallback(callback: TelephonyCallback?) {
        if (callback != null) {
            try {
                telephonyManager.unregisterTelephonyCallback(callback)
            } catch (_: Exception) {
            }
        }
    }

    fun scanBleBeaconsFlow(): Flow<ScannedBleBeacon> = callbackFlow {
        val adapter = bluetoothManager?.adapter
        if (adapter == null || !adapter.isEnabled) {
            close(BluetoothDisabledException("Bluetooth is disabled or unavailable on this device."))
            return@callbackFlow
        }

        if (!checkScanThrottle()) {
            close(BleScanThrottleException("Bluetooth scan throttled: maximum 4 scans per 30 seconds allowed by Android."))
            return@callbackFlow
        }

        val scanner = adapter.bluetoothLeScanner
        if (scanner == null) {
            close(BluetoothDisabledException("BluetoothLeScanner is unavailable."))
            return@callbackFlow
        }

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult?) {
                if (result == null) return
                val beacon = processScanResult(result)
                trySend(beacon)
            }

            override fun onBatchScanResults(results: MutableList<ScanResult>?) {
                results?.forEach { result ->
                    val beacon = processScanResult(result)
                    trySend(beacon)
                }
            }

            override fun onScanFailed(errorCode: Int) {
                close(BleScanException(errorCode, mapBleScanErrorCode(errorCode)))
            }
        }

        try {
            scanner.startScan(null, settings, callback)
        } catch (se: SecurityException) {
            close(se)
        } catch (e: Exception) {
            close(e)
        }

        awaitClose {
            try {
                scanner.stopScan(callback)
            } catch (_: Exception) {
            }
        }
    }.flowOn(Dispatchers.IO)

    private fun processScanResult(result: ScanResult): ScannedBleBeacon {
        val dev = result.device
        val record = result.scanRecord
        val address = dev.address ?: "00:00:00:00:00:00"
        val vendor = ouiVendorLookup.resolveVendor(address)
        val rssi = result.rssi
        val isConnectable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) result.isConnectable else true

        val mfgId = record?.manufacturerSpecificData?.let {
            if (it.size() > 0) it.keyAt(0) else null
        }

        val iotPayload = BleIotDecoder.decodeScanRecord(record, rssi)

        return ScannedBleBeacon(
            address = address,
            name = dev.name ?: record?.deviceName,
            rssiDbm = rssi,
            txPowerDbm = record?.txPowerLevel,
            serviceUuids = record?.serviceUuids?.map { it.uuid.toString() } ?: emptyList(),
            timestampMs = System.currentTimeMillis(),
            vendor = vendor,
            isConnectable = isConnectable,
            manufacturerId = mfgId,
            iotPayload = iotPayload
        )
    }

    // Read on-device environmental and motion hardware sensors
    fun getOnDeviceHardwareSensors(): List<OnDeviceSensorReading> {
        val sensorsToQuery = listOf(
            Pair("Ambient Temperature", Sensor.TYPE_AMBIENT_TEMPERATURE),
            Pair("Barometric Pressure", Sensor.TYPE_PRESSURE),
            Pair("Relative Humidity", Sensor.TYPE_RELATIVE_HUMIDITY),
            Pair("Ambient Light", Sensor.TYPE_LIGHT),
            Pair("Magnetic Field (Compass)", Sensor.TYPE_MAGNETIC_FIELD),
            Pair("Accelerometer", Sensor.TYPE_ACCELEROMETER)
        )

        return sensorsToQuery.map { (name, type) ->
            val sensor = sensorManager.getDefaultSensor(type)
            if (sensor != null) {
                OnDeviceSensorReading(
                    name = name,
                    typeName = sensor.name,
                    value = "Hardware Sensor Ready (${sensor.vendor})",
                    isAvailable = true
                )
            } else {
                OnDeviceSensorReading(
                    name = name,
                    typeName = "N/A",
                    value = "Sensor not present on device",
                    isAvailable = false
                )
            }
        }
    }
}
