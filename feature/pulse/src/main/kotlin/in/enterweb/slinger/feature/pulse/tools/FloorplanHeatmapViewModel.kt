package `in`.enterweb.slinger.feature.pulse.tools

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.LocationManager
import android.net.Uri
import android.net.wifi.WifiManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import `in`.enterweb.slinger.core.data.export.ExportFormat
import `in`.enterweb.slinger.core.data.export.SafReportExporter
import `in`.enterweb.slinger.core.network.LocalNetworkGate
import `in`.enterweb.slinger.core.network.LocalNetworkPermissionStatus
import `in`.enterweb.slinger.feature.pulse.engine.HeatmapEngine
import `in`.enterweb.slinger.feature.pulse.engine.HeatmapSurveyPoint
import `in`.enterweb.slinger.feature.pulse.engine.WifiAnalyzerEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import kotlin.math.cos
import kotlin.math.sin

enum class HeatmapSurveyMode {
    TAP_TO_SAMPLE,
    STEP_WALK
}

data class FloorplanHeatmapUiState(
    val floorplanUri: Uri? = null,
    val isUsingBlankCanvas: Boolean = true,
    val surveyPoints: List<HeatmapSurveyPoint> = emptyList(),
    val selectedPoint: HeatmapSurveyPoint? = null,
    val surveyMode: HeatmapSurveyMode = HeatmapSurveyMode.TAP_TO_SAMPLE,
    val isTrackingSteps: Boolean = false,
    val hasStepDetectorHardware: Boolean = true,
    val currentStepCount: Int = 0,
    val currentXRatio: Float = 0.5f,
    val currentYRatio: Float = 0.5f,
    val currentRssiDbm: Int = -100,
    val currentSsid: String? = null,
    val currentBssid: String? = null,
    val currentBand: String = "2.4 GHz",
    val currentChannel: Int = 0,
    val currentLinkSpeedMbps: Int = 0,
    val headingDegrees: Float = 0f,
    val heatmapOpacity: Float = 0.65f,
    val heatmapBitmap: Bitmap? = null,
    val strideLengthRatio: Float = 0.04f,
    val selectedBandFilter: String = "ALL", // "ALL", "2.4 GHz", "5 GHz", "6 GHz"
    val selectedSsidFilter: String? = null,
    val isCalibrating: Boolean = false,
    val calibrationPointA: Pair<Float, Float>? = null,
    val calibrationPointB: Pair<Float, Float>? = null,
    val isAveragingBurst: Boolean = false,
    val permissionStatus: LocalNetworkPermissionStatus = LocalNetworkPermissionStatus.NOT_REQUIRED,
    val isLocationEnabled: Boolean = true,
    val hasActivityRecognitionPermission: Boolean = false,
    val errorMessage: String? = null,
    val exportMessage: String? = null
)

@HiltViewModel
@SuppressLint("MissingPermission")
class FloorplanHeatmapViewModel @Inject constructor(
    application: Application,
    private val heatmapEngine: HeatmapEngine,
    private val localNetworkGate: LocalNetworkGate,
    private val safReportExporter: SafReportExporter
) : AndroidViewModel(application), SensorEventListener {

    private val sensorManager = application.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val wifiManager = application.getSystemService(Context.WIFI_SERVICE) as WifiManager
    private val locationManager = application.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    private val stepSensor = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)
    private val rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)

    private val _uiState = MutableStateFlow(
        FloorplanHeatmapUiState(
            hasStepDetectorHardware = stepSensor != null
        )
    )
    val uiState: StateFlow<FloorplanHeatmapUiState> = _uiState.asStateFlow()

    private var currentHeadingRad = 0f

    init {
        checkPermissions()
        refreshWifiStatus()
    }

    fun getRequiredPermissions() = localNetworkGate.getRequiredPermissions()

    fun checkPermissions() {
        val permStatus = localNetworkGate.checkPermissionStatus()
        val locEnabled = locationManager.isLocationEnabled
        val hasActivityRec = ContextCompat.checkSelfPermission(
            getApplication(),
            Manifest.permission.ACTIVITY_RECOGNITION
        ) == PackageManager.PERMISSION_GRANTED

        _uiState.update {
            it.copy(
                permissionStatus = permStatus,
                isLocationEnabled = locEnabled,
                hasActivityRecognitionPermission = hasActivityRec
            )
        }
    }

    fun setFloorplanUri(uri: Uri?) {
        _uiState.update {
            it.copy(
                floorplanUri = uri,
                isUsingBlankCanvas = (uri == null)
            )
        }
    }

    fun useBlankCanvas() {
        _uiState.update {
            it.copy(
                floorplanUri = null,
                isUsingBlankCanvas = true
            )
        }
    }

    fun setSurveyMode(mode: HeatmapSurveyMode) {
        if (mode == HeatmapSurveyMode.STEP_WALK && stepSensor == null) {
            _uiState.update {
                it.copy(
                    errorMessage = "This device lacks a hardware Step Detector sensor. Please use Tap-to-Sample mode."
                )
            }
            return
        }
        if (mode == HeatmapSurveyMode.TAP_TO_SAMPLE && _uiState.value.isTrackingSteps) {
            stopStepTracking()
        }
        _uiState.update { it.copy(surveyMode = mode, errorMessage = null) }
    }

    fun setHeatmapOpacity(opacity: Float) {
        _uiState.update { it.copy(heatmapOpacity = opacity.coerceIn(0.1f, 1.0f)) }
    }

    fun selectPoint(point: HeatmapSurveyPoint?) {
        _uiState.update { it.copy(selectedPoint = point) }
    }

    fun undoLastPoint() {
        val points = _uiState.value.surveyPoints
        if (points.isNotEmpty()) {
            val updated = points.dropLast(1)
            val selected = if (_uiState.value.selectedPoint == points.last()) null else _uiState.value.selectedPoint
            _uiState.update { it.copy(surveyPoints = updated, selectedPoint = selected) }
            recalculateHeatmap()
        }
    }

    fun clearSurvey() {
        _uiState.update {
            it.copy(
                surveyPoints = emptyList(),
                selectedPoint = null,
                currentStepCount = 0,
                currentXRatio = 0.5f,
                currentYRatio = 0.5f,
                heatmapBitmap = null
            )
        }
    }

    fun startStepTracking() {
        if (_uiState.value.isTrackingSteps) return
        checkPermissions()

        if (stepSensor == null) {
            _uiState.update {
                it.copy(
                    isTrackingSteps = false,
                    errorMessage = "Hardware Step Detector not available on this device. Use Tap-to-Sample mode."
                )
            }
            return
        }

        stepSensor.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
        rotationSensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }

        _uiState.update { it.copy(isTrackingSteps = true, errorMessage = null) }
    }

    fun stopStepTracking() {
        sensorManager.unregisterListener(this)
        _uiState.update { it.copy(isTrackingSteps = false) }
    }

    fun setBandFilter(band: String) {
        _uiState.update { it.copy(selectedBandFilter = band) }
        recalculateHeatmap()
    }

    fun setSsidFilter(ssid: String?) {
        _uiState.update { it.copy(selectedSsidFilter = ssid) }
        recalculateHeatmap()
    }

    fun toggleCalibrationMode() {
        val next = !_uiState.value.isCalibrating
        _uiState.update {
            it.copy(
                isCalibrating = next,
                calibrationPointA = null,
                calibrationPointB = null,
                errorMessage = if (next) "Tap Point A, then tap Point B on the floorplan to calibrate scale." else null
            )
        }
    }

    fun setCalibrationPoint(xRatio: Float, yRatio: Float) {
        val currentA = _uiState.value.calibrationPointA
        if (currentA == null) {
            _uiState.update {
                it.copy(
                    calibrationPointA = Pair(xRatio, yRatio),
                    errorMessage = "Point A marked. Now tap Point B to measure distance."
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    calibrationPointB = Pair(xRatio, yRatio),
                    errorMessage = "Points A and B marked. Confirm real-world distance to scale."
                )
            }
        }
    }

    fun applyCalibrationDistance(realWorldMeters: Float) {
        val pA = _uiState.value.calibrationPointA ?: return
        val pB = _uiState.value.calibrationPointB ?: return
        val distRatio = kotlin.math.hypot((pB.first - pA.first).toDouble(), (pB.second - pA.second).toDouble()).toFloat()
        if (distRatio > 0.001f && realWorldMeters >= 0.5f) {
            val ratioPerMeter = distRatio / realWorldMeters
            // Average human stride is ~0.75m
            val newStride = (0.75f * ratioPerMeter).coerceIn(0.01f, 0.20f)
            _uiState.update {
                it.copy(
                    strideLengthRatio = newStride,
                    isCalibrating = false,
                    calibrationPointA = null,
                    calibrationPointB = null,
                    errorMessage = "Scale calibrated: Stride set to ${String.format(java.util.Locale.US, "%.3f", newStride)} map ratio"
                )
            }
        } else {
            _uiState.update { it.copy(isCalibrating = false, calibrationPointA = null, calibrationPointB = null) }
        }
    }

    fun cancelCalibration() {
        _uiState.update {
            it.copy(
                isCalibrating = false,
                calibrationPointA = null,
                calibrationPointB = null,
                errorMessage = null
            )
        }
    }

    fun recordPointAt(xRatio: Float, yRatio: Float) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isAveragingBurst = true) }

            // 3-sample burst over ~600ms (200ms apart)
            val samples = mutableListOf<WifiMetrics>()
            samples.add(captureCurrentWifiMetrics())
            kotlinx.coroutines.delay(200L)
            samples.add(captureCurrentWifiMetrics())
            kotlinx.coroutines.delay(200L)
            samples.add(captureCurrentWifiMetrics())

            // Discard outlier: find median of the 3 rssi readings
            val sorted = samples.sortedBy { it.rssi }
            val median = sorted[1]
            val diff0 = kotlin.math.abs(sorted[0].rssi - median.rssi)
            val diff2 = kotlin.math.abs(sorted[2].rssi - median.rssi)
            val averagedRssi = if (diff0 >= diff2) {
                (median.rssi + sorted[2].rssi) / 2.0f
            } else {
                (sorted[0].rssi + median.rssi) / 2.0f
            }

            val newPoint = HeatmapSurveyPoint(
                xRatio = xRatio.coerceIn(0.01f, 0.99f),
                yRatio = yRatio.coerceIn(0.01f, 0.99f),
                rssiDbm = averagedRssi,
                stepIndex = _uiState.value.currentStepCount,
                bssid = median.bssid,
                ssid = median.ssid,
                band = median.band,
                channel = median.channel,
                linkSpeedMbps = median.linkSpeed,
                timestampMs = System.currentTimeMillis()
            )

            withContext(Dispatchers.Main) {
                val updatedPoints = _uiState.value.surveyPoints + newPoint
                _uiState.update {
                    it.copy(
                        isAveragingBurst = false,
                        surveyPoints = updatedPoints,
                        currentXRatio = xRatio,
                        currentYRatio = yRatio,
                        currentRssiDbm = averagedRssi.toInt(),
                        currentSsid = median.ssid,
                        currentBssid = median.bssid,
                        currentBand = median.band,
                        currentChannel = median.channel,
                        currentLinkSpeedMbps = median.linkSpeed,
                        selectedPoint = newPoint
                    )
                }
                recalculateHeatmap()
            }
        }
    }

    private fun recalculateHeatmap() {
        val state = _uiState.value
        val filteredPoints = state.surveyPoints.filter { pt ->
            (state.selectedBandFilter == "ALL" || pt.band == state.selectedBandFilter) &&
            (state.selectedSsidFilter == null || pt.ssid.equals(state.selectedSsidFilter, ignoreCase = true))
        }

        viewModelScope.launch(Dispatchers.Default) {
            val bitmap = heatmapEngine.generateHeatmapBitmap(filteredPoints, width = 120, height = 120)
            withContext(Dispatchers.Main) {
                _uiState.update { it.copy(heatmapBitmap = bitmap) }
            }
        }
    }

    private fun captureCurrentWifiMetrics(): WifiMetrics {
        return try {
            @Suppress("DEPRECATION")
            val info = wifiManager.connectionInfo
            val rssi = info?.rssi ?: -100
            val bssid = info?.bssid ?: "00:00:00:00:00:00"
            val ssid = info?.ssid?.removePrefix("\"")?.removeSuffix("\"")?.ifBlank { null }
            val freq = info?.frequency ?: 0
            val (ch, band) = WifiAnalyzerEngine.frequencyToChannel(freq)
            val linkSpeed = info?.linkSpeed ?: 0
            WifiMetrics(rssi, ssid, bssid, band, ch, linkSpeed)
        } catch (_: SecurityException) {
            WifiMetrics(-100, null, "00:00:00:00:00:00", "2.4 GHz", 0, 0)
        }
    }

    fun exportSurveyCsv(destinationUri: Uri) {
        val points = _uiState.value.surveyPoints
        if (points.isEmpty()) {
            _uiState.update { it.copy(exportMessage = "No survey points to export.") }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val csv = buildString {
                appendLine("stepIndex,xRatio,yRatio,rssiDbm,ssid,bssid,band,channel,linkSpeedMbps,timestampMs")
                points.forEach { pt ->
                    val safeSsid = (pt.ssid ?: "").replace("\"", "\"\"")
                    appendLine("${pt.stepIndex},${pt.xRatio},${pt.yRatio},${pt.rssiDbm},\"$safeSsid\",${pt.bssid ?: ""},${pt.band},${pt.channel},${pt.linkSpeedMbps},${pt.timestampMs}")
                }
            }
            val ok = safReportExporter.exportReport(
                destinationUri = destinationUri,
                format = ExportFormat.CSV,
                title = "RF_Floorplan_Survey",
                content = csv
            )
            _uiState.update {
                it.copy(
                    exportMessage = if (ok) "Exported ${points.size} RF survey points to CSV." else "Failed to export RF survey CSV."
                )
            }
        }
    }

    private fun refreshWifiStatus() {
        val metrics = captureCurrentWifiMetrics()
        _uiState.update {
            it.copy(
                currentRssiDbm = metrics.rssi,
                currentSsid = metrics.ssid,
                currentBssid = metrics.bssid,
                currentBand = metrics.band,
                currentChannel = metrics.channel,
                currentLinkSpeedMbps = metrics.linkSpeed
            )
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null) return

        when (event.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR -> {
                val rotationMatrix = FloatArray(9)
                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                val orientation = FloatArray(3)
                SensorManager.getOrientation(rotationMatrix, orientation)
                currentHeadingRad = orientation[0]
                val degrees = (Math.toDegrees(currentHeadingRad.toDouble()).toFloat() + 360f) % 360f
                _uiState.update { it.copy(headingDegrees = degrees) }
            }

            Sensor.TYPE_STEP_DETECTOR -> {
                val newCount = _uiState.value.currentStepCount + 1
                val stride = _uiState.value.strideLengthRatio
                val newX = (_uiState.value.currentXRatio + stride * sin(currentHeadingRad)).coerceIn(0.05f, 0.95f)
                val newY = (_uiState.value.currentYRatio - stride * cos(currentHeadingRad)).coerceIn(0.05f, 0.95f)

                val metrics = captureCurrentWifiMetrics()
                val point = HeatmapSurveyPoint(
                    xRatio = newX,
                    yRatio = newY,
                    rssiDbm = metrics.rssi.toFloat(),
                    stepIndex = newCount,
                    bssid = metrics.bssid,
                    ssid = metrics.ssid,
                    band = metrics.band,
                    channel = metrics.channel,
                    linkSpeedMbps = metrics.linkSpeed,
                    timestampMs = System.currentTimeMillis()
                )

                val updatedPoints = _uiState.value.surveyPoints + point
                _uiState.update {
                    it.copy(
                        currentStepCount = newCount,
                        currentXRatio = newX,
                        currentYRatio = newY,
                        currentRssiDbm = metrics.rssi,
                        currentSsid = metrics.ssid,
                        currentBssid = metrics.bssid,
                        currentBand = metrics.band,
                        currentChannel = metrics.channel,
                        currentLinkSpeedMbps = metrics.linkSpeed,
                        surveyPoints = updatedPoints,
                        selectedPoint = point
                    )
                }

                recalculateHeatmap()
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    override fun onCleared() {
        super.onCleared()
        sensorManager.unregisterListener(this)
    }

    data class WifiMetrics(
        val rssi: Int,
        val ssid: String?,
        val bssid: String,
        val band: String,
        val channel: Int,
        val linkSpeed: Int
    )
}
