package `in`.enterweb.slinger.feature.pulse.tools

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.TelephonyCallback
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import `in`.enterweb.slinger.core.network.LocalNetworkGate
import `in`.enterweb.slinger.core.network.LocalNetworkPermissionStatus
import `in`.enterweb.slinger.feature.pulse.engine.DecodedIotPayload
import `in`.enterweb.slinger.feature.pulse.engine.OnDeviceSensorReading
import `in`.enterweb.slinger.feature.pulse.engine.OuiVendorLookup
import `in`.enterweb.slinger.feature.pulse.engine.RealCellularData
import `in`.enterweb.slinger.feature.pulse.engine.RfTelemetryEngine
import `in`.enterweb.slinger.feature.pulse.engine.ScannedBleBeacon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

data class BleCellularUiState(
    val cells: List<RealCellularData> = emptyList(),
    val beacons: List<ScannedBleBeacon> = emptyList(),
    val hardwareSensors: List<OnDeviceSensorReading> = emptyList(),
    val isBleScanning: Boolean = false,
    val isBluetoothEnabled: Boolean = true,
    val hasNearbyDevicesPermission: Boolean = true,
    val hasPhoneStatePermission: Boolean = true,
    val isLocationEnabled: Boolean = true,
    val isRefreshing: Boolean = false,
    val lastRefreshedAt: Long = 0L,
    val errorMessage: String? = null,
    val selectedTab: BleCellularTab = BleCellularTab.CELLULAR,
    val permissionStatus: LocalNetworkPermissionStatus = LocalNetworkPermissionStatus.NOT_REQUIRED,
    val selectedSimSlot: Int = 0,
    val availableSimSlots: List<Int> = listOf(0)
)

enum class BleCellularTab {
    CELLULAR,
    BLE_BEACONS,
    ON_DEVICE_SENSORS
}

@HiltViewModel
class BleCellularViewModel @Inject constructor(
    application: Application,
    private val rfTelemetryEngine: RfTelemetryEngine,
    private val localNetworkGate: LocalNetworkGate,
    private val ouiVendorLookup: OuiVendorLookup
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(BleCellularUiState())
    val uiState: StateFlow<BleCellularUiState> = _uiState.asStateFlow()

    private var bleJob: Job? = null
    private var cellularPollerJob: Job? = null
    private var telephonyCallback: TelephonyCallback? = null
    private var resumeBleOnForeground: Boolean = false

    private val processLifecycleObserver = LifecycleEventObserver { _, event ->
        when (event) {
            Lifecycle.Event.ON_START -> {
                startCellularUpdates()
                if (resumeBleOnForeground) {
                    resumeBleOnForeground = false
                    startBleScan()
                }
            }
            Lifecycle.Event.ON_STOP -> {
                cellularPollerJob?.cancel()
                cellularPollerJob = null
                if (bleJob?.isActive == true) {
                    resumeBleOnForeground = true
                    stopBleScan()
                }
            }
            else -> Unit
        }
    }

    init {
        ProcessLifecycleOwner.get().lifecycle.addObserver(processLifecycleObserver)
        checkPermissionsAndHardware()
        refreshHardwareSensors()
        startCellularUpdates()
        startBleScan()
    }

    fun setSelectedTab(tab: BleCellularTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun selectSimSlot(slot: Int) {
        _uiState.update { it.copy(selectedSimSlot = slot) }
    }

    fun getRequiredPermissions(): List<String> {
        val perms = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.READ_PHONE_STATE
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            perms.add(Manifest.permission.BLUETOOTH_SCAN)
            perms.add(Manifest.permission.BLUETOOTH_CONNECT)
        }
        return perms
    }

    fun checkPermissionsAndHardware() {
        val permStatus = localNetworkGate.checkPermissionStatus()
        val btEnabled = rfTelemetryEngine.isBluetoothEnabled()
        val locEnabled = rfTelemetryEngine.isLocationEnabled()
        val nearbyPerm = rfTelemetryEngine.hasNearbyDevicesPermission()
        val phonePerm = rfTelemetryEngine.hasPhoneStatePermission()

        _uiState.update {
            it.copy(
                permissionStatus = permStatus,
                isBluetoothEnabled = btEnabled,
                isLocationEnabled = locEnabled,
                hasNearbyDevicesPermission = nearbyPerm,
                hasPhoneStatePermission = phonePerm
            )
        }
    }

    fun refresh() {
        _uiState.update { it.copy(isRefreshing = true, errorMessage = null) }
        checkPermissionsAndHardware()
        refreshHardwareSensors()

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val cellList = rfTelemetryEngine.getCellularTelemetry()
                val slots = cellList.map { it.simSlotIndex }.distinct().sorted()
                val activeSlots = if (slots.isNotEmpty()) slots else listOf(0)
                _uiState.update { it.copy(cells = cellList, availableSimSlots = activeSlots) }
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = "${e.javaClass.simpleName}: ${e.message}") }
            } finally {
                restartBleScan()
                _uiState.update { it.copy(isRefreshing = false, lastRefreshedAt = System.currentTimeMillis()) }
            }
        }
    }

    fun refreshHardwareSensors() {
        val sensors = rfTelemetryEngine.getOnDeviceHardwareSensors()
        _uiState.update { it.copy(hardwareSensors = sensors) }
    }

    private fun startCellularUpdates() {
        if (telephonyCallback == null) {
            telephonyCallback = rfTelemetryEngine.registerTelephonyCallback { updatedCells ->
                val slots = updatedCells.map { it.simSlotIndex }.distinct().sorted()
                val activeSlots = if (slots.isNotEmpty()) slots else listOf(0)
                _uiState.update { it.copy(cells = updatedCells, availableSimSlots = activeSlots) }
            }
        }

        if (cellularPollerJob?.isActive == true) return
        cellularPollerJob = viewModelScope.launch(Dispatchers.IO) {
            while (isActive) {
                try {
                    val cellList = rfTelemetryEngine.getCellularTelemetry()
                    val slots = cellList.map { it.simSlotIndex }.distinct().sorted()
                    val activeSlots = if (slots.isNotEmpty()) slots else listOf(0)
                    _uiState.update { it.copy(cells = cellList, availableSimSlots = activeSlots) }
                } catch (_: Exception) {
                }
                delay(4000L)
            }
        }
    }

    fun startBleScan() {
        if (bleJob?.isActive == true) return
        checkPermissionsAndHardware()

        if (!_uiState.value.isBluetoothEnabled) {
            _uiState.update {
                it.copy(
                    isBleScanning = false,
                    errorMessage = "Bluetooth radio is powered OFF. Enable Bluetooth to scan nearby BLE IoT beacons."
                )
            }
            return
        }

        if (!_uiState.value.hasNearbyDevicesPermission) {
            _uiState.update {
                it.copy(
                    isBleScanning = false,
                    errorMessage = "Nearby Devices permission is required on Android 14–17 to discover BLE beacons."
                )
            }
            return
        }

        _uiState.update { it.copy(isBleScanning = true, errorMessage = null) }

        bleJob = viewModelScope.launch {
            rfTelemetryEngine.scanBleBeaconsFlow()
                .catch { cause ->
                    _uiState.update {
                        it.copy(
                            isBleScanning = false,
                            errorMessage = "${cause.javaClass.simpleName}: ${cause.message}"
                        )
                    }
                }
                .collect { beacon ->
                    val resolvedVendor = beacon.vendor ?: ouiVendorLookup.resolveVendor(beacon.address)
                    val enriched = if (resolvedVendor != null) beacon.copy(vendor = resolvedVendor) else beacon
                    _uiState.update { state ->
                        val updated = (listOf(enriched) + state.beacons.filter { it.address != enriched.address }).take(60)
                        state.copy(beacons = updated)
                    }
                }
        }
    }

    fun stopBleScan() {
        bleJob?.cancel()
        bleJob = null
        _uiState.update { it.copy(isBleScanning = false) }
    }

    fun restartBleScan() {
        stopBleScan()
        startBleScan()
    }

    override fun onCleared() {
        super.onCleared()
        ProcessLifecycleOwner.get().lifecycle.removeObserver(processLifecycleObserver)
        stopBleScan()
        cellularPollerJob?.cancel()
        rfTelemetryEngine.unregisterTelephonyCallback(telephonyCallback)
    }
}
