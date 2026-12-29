package `in`.enterweb.slinger.feature.pulse.engine

import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import `in`.enterweb.slinger.core.designsystem.theme.StatusCriticalRed
import `in`.enterweb.slinger.core.designsystem.theme.StatusHealthyEmerald
import `in`.enterweb.slinger.core.designsystem.theme.StatusTelemetryCyan
import `in`.enterweb.slinger.core.designsystem.theme.StatusWarningAmber
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.pow
import kotlin.math.sqrt

data class HeatmapSurveyPoint(
    val xRatio: Float,
    val yRatio: Float,
    val rssiDbm: Float,
    val stepIndex: Int,
    val bssid: String? = null,
    val ssid: String? = null,
    val band: String = "2.4 GHz",
    val channel: Int = 0,
    val linkSpeedMbps: Int = 0,
    val timestampMs: Long = System.currentTimeMillis()
)

@Singleton
class HeatmapEngine @Inject constructor() {

    fun interpolateRssiAt(
        targetX: Float,
        targetY: Float,
        points: List<HeatmapSurveyPoint>,
        power: Double = 2.0
    ): Float {
        if (points.isEmpty()) return -100f
        if (points.size == 1) return points[0].rssiDbm

        var totalWeight = 0.0
        var weightedRssi = 0.0

        for (pt in points) {
            val dist = sqrt((pt.xRatio - targetX).pow(2) + (pt.yRatio - targetY).pow(2)).toDouble()
            if (dist < 0.001) {
                return pt.rssiDbm
            }
            val weight = 1.0 / dist.pow(power)
            totalWeight += weight
            weightedRssi += pt.rssiDbm * weight
        }

        return if (totalWeight > 0.0) (weightedRssi / totalWeight).toFloat() else -100f
    }

    fun getRssiColor(rssiDbm: Float): Color {
        return when {
            rssiDbm >= -55f -> StatusHealthyEmerald
            rssiDbm >= -68f -> StatusTelemetryCyan
            rssiDbm >= -78f -> StatusWarningAmber
            else -> StatusCriticalRed
        }
    }

    fun interpolateArgb(rssiDbm: Float): Int {
        // -30 dBm: Emerald (0x10, 0xB9, 0x81)
        // -65 dBm: Amber (0xF5, 0x9E, 0x0B)
        // -85 dBm: Crimson (0xEF, 0x44, 0x44)
        val clamped = rssiDbm.coerceIn(-85f, -30f)

        val (r, g, b) = if (clamped >= -65f) {
            // Interpolate between Amber (-65) and Emerald (-30)
            val t = (clamped - (-65f)) / (-30f - (-65f)) // 0 at -65, 1 at -30
            val red = (0xF5 + t * (0x10 - 0xF5)).toInt().coerceIn(0, 255)
            val green = (0x9E + t * (0xB9 - 0x9E)).toInt().coerceIn(0, 255)
            val blue = (0x0B + t * (0x81 - 0x0B)).toInt().coerceIn(0, 255)
            Triple(red, green, blue)
        } else {
            // Interpolate between Crimson (-85) and Amber (-65)
            val t = (clamped - (-85f)) / (-65f - (-85f)) // 0 at -85, 1 at -65
            val red = (0xEF + t * (0xF5 - 0xEF)).toInt().coerceIn(0, 255)
            val green = (0x44 + t * (0x9E - 0x44)).toInt().coerceIn(0, 255)
            val blue = (0x44 + t * (0x0B - 0x44)).toInt().coerceIn(0, 255)
            Triple(red, green, blue)
        }

        val alpha = 0xBB // ~73% base alpha for blending
        return (alpha shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun generateHeatmapBitmap(
        points: List<HeatmapSurveyPoint>,
        width: Int = 100,
        height: Int = 100,
        distanceCutoffRatio: Float = 0.28f
    ): Bitmap? {
        if (points.isEmpty() || width <= 0 || height <= 0) return null

        val pixels = IntArray(width * height)

        for (y in 0 until height) {
            val yRatio = y.toFloat() / height
            for (x in 0 until width) {
                val xRatio = x.toFloat() / width

                // Compute minimum Euclidean distance to surveyed pins
                var minDist = Float.MAX_VALUE
                for (pt in points) {
                    val d = sqrt((pt.xRatio - xRatio).pow(2) + (pt.yRatio - yRatio).pow(2))
                    if (d < minDist) {
                        minDist = d
                    }
                }

                if (minDist > distanceCutoffRatio) {
                    pixels[y * width + x] = 0 // Clean transparent outside survey perimeter
                } else {
                    val rssi = interpolateRssiAt(xRatio, yRatio, points)
                    val baseArgb = interpolateArgb(rssi)
                    // Soft gradient fade at boundary
                    val fadeFactor = if (minDist > distanceCutoffRatio * 0.65f) {
                        1f - ((minDist - distanceCutoffRatio * 0.65f) / (distanceCutoffRatio * 0.35f)).coerceIn(0f, 1f)
                    } else {
                        1f
                    }
                    val baseAlpha = (baseArgb ushr 24) and 0xFF
                    val finalAlpha = (baseAlpha * fadeFactor).toInt().coerceIn(0, 255)
                    pixels[y * width + x] = (finalAlpha shl 24) or (baseArgb and 0x00FFFFFF)
                }
            }
        }

        val smoothedPixels = smoothPixels(pixels, width, height)
        return Bitmap.createBitmap(smoothedPixels, width, height, Bitmap.Config.ARGB_8888)
    }

    private fun smoothPixels(src: IntArray, width: Int, height: Int): IntArray {
        val dst = IntArray(width * height)
        for (y in 0 until height) {
            for (x in 0 until width) {
                var sumA = 0
                var sumR = 0
                var sumG = 0
                var sumB = 0
                var count = 0

                for (dy in -1..1) {
                    val ny = y + dy
                    if (ny !in 0 until height) continue
                    for (dx in -1..1) {
                        val nx = x + dx
                        if (nx !in 0 until width) continue
                        val p = src[ny * width + nx]
                        val a = (p ushr 24) and 0xFF
                        if (a > 0) {
                            sumA += a
                            sumR += (p ushr 16) and 0xFF
                            sumG += (p ushr 8) and 0xFF
                            sumB += p and 0xFF
                            count++
                        }
                    }
                }

                if (count > 0) {
                    val a = (sumA / count).coerceIn(0, 255)
                    val r = (sumR / count).coerceIn(0, 255)
                    val g = (sumG / count).coerceIn(0, 255)
                    val b = (sumB / count).coerceIn(0, 255)
                    dst[y * width + x] = (a shl 24) or (r shl 16) or (g shl 8) or b
                } else {
                    dst[y * width + x] = 0
                }
            }
        }
        return dst
    }
}
