package `in`.enterweb.slinger.core.network.readiness

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.usb.UsbManager
import android.location.LocationManager
import android.net.Uri
import android.net.VpnService
import android.nfc.NfcAdapter
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

enum class ReadinessStatus {
    READY,              // Emerald (#10B981)
    DEGRADED_OPTIONAL,  // Amber (#F59E0B)
    BLOCKED             // Red (#EF4444)
}

enum class ReadinessActionType {
    RUNTIME_PERMISSION,
    INTENT,
    VPN_PREPARE,
    NONE
}

data class ReadinessCheckItem(
    val id: String,
    val title: String,
    val status: ReadinessStatus,
    val explanation: String,
    val actionLabel: String?,
    val actionType: ReadinessActionType,
    val permissions: List<String> = emptyList(),
    val settingsIntentAction: String? = null,
    val settingsIntentData: Uri? = null,
    val instructions: String? = null
)

data class OverallReadinessScore(
    val readyCount: Int,
    val degradedCount: Int,
    val blockedCount: Int,
    val totalCount: Int,
    val scoreRatio: Float,
    val status: ReadinessStatus
)

@Singleton
class PermissionReadinessRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val _items = MutableStateFlow<List<ReadinessCheckItem>>(emptyList())
    val items: StateFlow<List<ReadinessCheckItem>> = _items.asStateFlow()

    private val _score = MutableStateFlow(
        OverallReadinessScore(0, 0, 0, 9, 0f, ReadinessStatus.DEGRADED_OPTIONAL)
    )
    val score: StateFlow<OverallReadinessScore> = _score.asStateFlow()

    init {
        refreshAll()
    }

    fun refreshAll() {
        val checkList = mutableListOf<ReadinessCheckItem>()

        // 1. Android 17 Local Network (ACCESS_LOCAL_NETWORK / NEARBY_WIFI_DEVICES)
        checkList.add(checkLocalNetwork())

        // 2. Location Permission & System GPS Toggle
        checkList.add(checkLocationAndGps())

        // 3. Bluetooth (BLUETOOTH_SCAN, BLUETOOTH_CONNECT & Radio State)
        checkList.add(checkBluetooth())

        // 4. Phone State (READ_PHONE_STATE)
        checkList.add(checkPhoneState())

        // 5. Camera & Activity Recognition
        checkList.add(checkCameraAndActivity())

        // 6. NFC Hardware & Radio
        checkList.add(checkNfc())

        // 7. Notifications (POST_NOTIFICATIONS)
        checkList.add(checkNotifications())

        // 8. Battery Optimization / Doze Exemption (Play-Store-Safe)
        checkList.add(checkBatteryOptimization())

        // 9. VPN & USB-OTG Host Status
        checkList.add(checkVpnAndUsb())

        _items.value = checkList

        val ready = checkList.count { it.status == ReadinessStatus.READY }
        val degraded = checkList.count { it.status == ReadinessStatus.DEGRADED_OPTIONAL }
        val blocked = checkList.count { it.status == ReadinessStatus.BLOCKED }
        val total = checkList.size
        val ratio = if (total > 0) ready.toFloat() / total else 0f
        val overallStatus = when {
            blocked > 0 -> ReadinessStatus.BLOCKED
            degraded > 0 -> ReadinessStatus.DEGRADED_OPTIONAL
            else -> ReadinessStatus.READY
        }

        _score.value = OverallReadinessScore(
            readyCount = ready,
            degradedCount = degraded,
            blockedCount = blocked,
            totalCount = total,
            scoreRatio = ratio,
            status = overallStatus
        )
    }

    private fun checkLocalNetwork(): ReadinessCheckItem {
        val hasLocalNetwork = if (Build.VERSION.SDK_INT >= 37) {
            ContextCompat.checkSelfPermission(context, "android.permission.ACCESS_LOCAL_NETWORK") == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.NEARBY_WIFI_DEVICES) == PackageManager.PERMISSION_GRANTED
        }

        val localNetworkTitle = localNetworkTitleForSdk(Build.VERSION.SDK_INT)

        return if (hasLocalNetwork) {
            ReadinessCheckItem(
                id = "local_network",
                title = localNetworkTitle,
                status = ReadinessStatus.READY,
                explanation = "Direct L2/L3 subnet socket binding and unicast device probing authorized.",
                actionLabel = null,
                actionType = ReadinessActionType.NONE
            )
        } else {
            val perms = localNetworkPermissionsForSdk(Build.VERSION.SDK_INT)
            ReadinessCheckItem(
                id = "local_network",
                title = localNetworkTitle,
                status = ReadinessStatus.BLOCKED,
                explanation = "Required to probe local IP addresses and detect subnet gateways.",
                actionLabel = "Grant Permission",
                actionType = ReadinessActionType.RUNTIME_PERMISSION,
                permissions = perms,
                settingsIntentAction = Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                settingsIntentData = Uri.fromParts("package", context.packageName, null)
            )
        }
    }

    private fun checkLocationAndGps(): ReadinessCheckItem {
        val hasFine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        val isGpsEnabled = locationManager?.isLocationEnabled == true

        return when {
            hasFine && isGpsEnabled -> {
                ReadinessCheckItem(
                    id = "location_gps",
                    title = "Location & System GPS Radio",
                    status = ReadinessStatus.READY,
                    explanation = "Fine location granted and system GPS toggle enabled for Wi-Fi channel survey & cellular cell ID.",
                    actionLabel = null,
                    actionType = ReadinessActionType.NONE
                )
            }
            !hasFine -> {
                ReadinessCheckItem(
                    id = "location_gps",
                    title = "Location Permission Missing",
                    status = ReadinessStatus.BLOCKED,
                    explanation = "Android requires Fine Location to read Wi-Fi BSSID/SSID and cellular tower cell IDs.",
                    actionLabel = "Grant Location",
                    actionType = ReadinessActionType.RUNTIME_PERMISSION,
                    permissions = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                )
            }
            else -> {
                ReadinessCheckItem(
                    id = "location_gps",
                    title = "System GPS Toggle Disabled",
                    status = ReadinessStatus.DEGRADED_OPTIONAL,
                    explanation = "Location permission is granted, but system GPS toggle is switched off in Quick Settings.",
                    actionLabel = "Enable GPS",
                    actionType = ReadinessActionType.INTENT,
                    settingsIntentAction = Settings.ACTION_LOCATION_SOURCE_SETTINGS
                )
            }
        }
    }

    private fun checkBluetooth(): ReadinessCheckItem {
        val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = btManager?.adapter

        val hasScan = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.BLUETOOTH_SCAN
        ) == PackageManager.PERMISSION_GRANTED
        val hasConnect = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.BLUETOOTH_CONNECT
        ) == PackageManager.PERMISSION_GRANTED

        val isEnabled = adapter?.isEnabled == true

        return when {
            hasScan && hasConnect && isEnabled -> {
                ReadinessCheckItem(
                    id = "bluetooth",
                    title = "Bluetooth & BLE Telemetry Radio",
                    status = ReadinessStatus.READY,
                    explanation = "Bluetooth permissions active and radio enabled for BLE beacon discovery & voice headset.",
                    actionLabel = null,
                    actionType = ReadinessActionType.NONE
                )
            }
            !hasScan || !hasConnect -> {
                ReadinessCheckItem(
                    id = "bluetooth",
                    title = "Bluetooth Permissions Missing",
                    status = ReadinessStatus.DEGRADED_OPTIONAL,
                    explanation = "Required for BLE beacon asset tracking and hands-free voice headset in AIOps mode.",
                    actionLabel = "Grant Bluetooth",
                    actionType = ReadinessActionType.RUNTIME_PERMISSION,
                    permissions = listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
                )
            }
            else -> {
                ReadinessCheckItem(
                    id = "bluetooth",
                    title = "Bluetooth Radio Disabled",
                    status = ReadinessStatus.DEGRADED_OPTIONAL,
                    explanation = "Bluetooth hardware is powered off. Turn on Bluetooth to scan nearby BLE beacons.",
                    actionLabel = "Enable Bluetooth",
                    actionType = ReadinessActionType.INTENT,
                    settingsIntentAction = Settings.ACTION_BLUETOOTH_SETTINGS
                )
            }
        }
    }

    private fun checkPhoneState(): ReadinessCheckItem {
        val hasPhone = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED

        return if (hasPhone) {
            ReadinessCheckItem(
                id = "phone_state",
                title = "Cellular RF Telemetry (SIM/Radio)",
                status = ReadinessStatus.READY,
                explanation = "Direct access to 5G/LTE RSRP, RSRQ, SINR, and carrier cell bandwidth info.",
                actionLabel = null,
                actionType = ReadinessActionType.NONE
            )
        } else {
            ReadinessCheckItem(
                id = "phone_state",
                title = "Cellular RF Telemetry (Optional)",
                status = ReadinessStatus.DEGRADED_OPTIONAL,
                explanation = "Grants 5G/LTE tower signal telemetry and carrier bandwidth diagnostics in Pulse.",
                actionLabel = "Grant Telemetry",
                actionType = ReadinessActionType.RUNTIME_PERMISSION,
                permissions = listOf(Manifest.permission.READ_PHONE_STATE)
            )
        }
    }

    private fun checkCameraAndActivity(): ReadinessCheckItem {
        val hasCamera = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        val hasActivity = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACTIVITY_RECOGNITION
        ) == PackageManager.PERMISSION_GRANTED

        return when {
            hasCamera && hasActivity -> {
                ReadinessCheckItem(
                    id = "camera_motion",
                    title = "Vision OCR & Motion Step-Walk",
                    status = ReadinessStatus.READY,
                    explanation = "CameraX OCR available for server LEDs/BSOD and step counter active for floorplan heatmaps.",
                    actionLabel = null,
                    actionType = ReadinessActionType.NONE
                )
            }
            !hasCamera -> {
                ReadinessCheckItem(
                    id = "camera_motion",
                    title = "Camera Permission (Vision OCR)",
                    status = ReadinessStatus.DEGRADED_OPTIONAL,
                    explanation = "Required to scan rack patch panels, BSOD error screens, and DCIM asset barcodes.",
                    actionLabel = "Grant Camera",
                    actionType = ReadinessActionType.RUNTIME_PERMISSION,
                    permissions = listOf(Manifest.permission.CAMERA)
                )
            }
            else -> {
                ReadinessCheckItem(
                    id = "camera_motion",
                    title = "Physical Activity Recognition",
                    status = ReadinessStatus.DEGRADED_OPTIONAL,
                    explanation = "Enables automatic step-walk dead reckoning during floorplan RF surveys.",
                    actionLabel = "Grant Activity",
                    actionType = ReadinessActionType.RUNTIME_PERMISSION,
                    permissions = listOf(Manifest.permission.ACTIVITY_RECOGNITION)
                )
            }
        }
    }

    private fun checkNfc(): ReadinessCheckItem {
        val adapter = NfcAdapter.getDefaultAdapter(context)
        return when {
            adapter == null -> {
                ReadinessCheckItem(
                    id = "nfc",
                    title = "NFC Hardware Radio",
                    status = ReadinessStatus.DEGRADED_OPTIONAL,
                    explanation = "Device hardware does not include NFC controller. NFC tag inventory is disabled.",
                    actionLabel = null,
                    actionType = ReadinessActionType.NONE
                )
            }
            adapter.isEnabled -> {
                ReadinessCheckItem(
                    id = "nfc",
                    title = "NFC Hardware Radio",
                    status = ReadinessStatus.READY,
                    explanation = "NFC radio active for server asset tag scanning & NDEF programming.",
                    actionLabel = null,
                    actionType = ReadinessActionType.NONE
                )
            }
            else -> {
                ReadinessCheckItem(
                    id = "nfc",
                    title = "NFC Radio Disabled",
                    status = ReadinessStatus.DEGRADED_OPTIONAL,
                    explanation = "NFC hardware is present but switched off in Android system settings.",
                    actionLabel = "Enable NFC",
                    actionType = ReadinessActionType.INTENT,
                    settingsIntentAction = Settings.ACTION_NFC_SETTINGS
                )
            }
        }
    }

    private fun checkNotifications(): ReadinessCheckItem {
        val hasNotifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        return if (hasNotifications) {
            ReadinessCheckItem(
                id = "notifications",
                title = "24/7 Background Watcher Notifications",
                status = ReadinessStatus.READY,
                explanation = "Foreground service notifications and instant LAN intrusion alerts authorized.",
                actionLabel = null,
                actionType = ReadinessActionType.NONE
            )
        } else {
            ReadinessCheckItem(
                id = "notifications",
                title = "Notification Permission Missing",
                status = ReadinessStatus.BLOCKED,
                explanation = "Required for persistent 24/7 LAN intrusion monitors, gateway watchers, and outage alerts.",
                actionLabel = "Allow Alerts",
                actionType = ReadinessActionType.RUNTIME_PERMISSION,
                permissions = listOf(Manifest.permission.POST_NOTIFICATIONS)
            )
        }
    }

    private fun checkBatteryOptimization(): ReadinessCheckItem {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val isIgnoring = powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true

        return if (isIgnoring) {
            ReadinessCheckItem(
                id = "battery_doze",
                title = "Doze & Background Execution Exemption",
                status = ReadinessStatus.READY,
                explanation = "App is unrestricted: 24/7 intrusion watcher and syslog collector will not be killed by OS Doze.",
                actionLabel = null,
                actionType = ReadinessActionType.NONE
            )
        } else {
            ReadinessCheckItem(
                id = "battery_doze",
                title = "Battery Optimization / Doze Active",
                status = ReadinessStatus.DEGRADED_OPTIONAL,
                explanation = "Android Doze may suspend long-running 24/7 background monitors when phone is stationary. Select 'Unrestricted' in App Info -> Battery.",
                actionLabel = "Set Unrestricted",
                actionType = ReadinessActionType.INTENT,
                settingsIntentAction = Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS,
                instructions = "On Samsung One UI: Settings -> Apps -> Enterweb Slinger -> Battery -> Select 'Unrestricted'."
            )
        }
    }

    private fun checkVpnAndUsb(): ReadinessCheckItem {
        val vpnConsentNeeded = VpnService.prepare(context) != null
        val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager
        val attachedUsbCount = usbManager?.deviceList?.size ?: 0

        return if (!vpnConsentNeeded) {
            ReadinessCheckItem(
                id = "vpn_usb",
                title = "VPN & Hardware Host Controller",
                status = ReadinessStatus.READY,
                explanation = "VPN tunnel profile authorized. Connected USB devices: $attachedUsbCount.",
                actionLabel = null,
                actionType = ReadinessActionType.NONE
            )
        } else {
            ReadinessCheckItem(
                id = "vpn_usb",
                title = "VPN Tunnel Consent Pending",
                status = ReadinessStatus.DEGRADED_OPTIONAL,
                explanation = "Required to activate WireGuard/OpenVPN tunnel workbench and intercept local packet streams.",
                actionLabel = "Authorize VPN",
                actionType = ReadinessActionType.VPN_PREPARE
            )
        }
    }

    companion object {
        internal fun localNetworkTitleForSdk(sdkInt: Int): String {
            return if (sdkInt >= 37) {
                "Android 17 Local Network Access"
            } else {
                "Local Network Access"
            }
        }

        internal fun localNetworkPermissionsForSdk(sdkInt: Int): List<String> {
            return if (sdkInt >= 37) {
                listOf("android.permission.ACCESS_LOCAL_NETWORK")
            } else {
                listOf(Manifest.permission.NEARBY_WIFI_DEVICES)
            }
        }
    }
}
