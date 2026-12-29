package `in`.enterweb.slinger.feature.pulse

import `in`.enterweb.slinger.feature.pulse.engine.HeatmapEngine
import `in`.enterweb.slinger.feature.pulse.engine.HeatmapSurveyPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class HeatmapEngineTest {

    private lateinit var heatmapEngine: HeatmapEngine

    @Before
    fun setUp() {
        heatmapEngine = HeatmapEngine()
    }

    @Test
    fun testEmptyPointsReturnsDefault() {
        val rssi = heatmapEngine.interpolateRssiAt(0.5f, 0.5f, emptyList())
        assertEquals(-100f, rssi, 0.01f)
    }

    @Test
    fun testSinglePointInterpolation() {
        val points = listOf(HeatmapSurveyPoint(0.5f, 0.5f, -50f, 1))
        val rssi = heatmapEngine.interpolateRssiAt(0.5f, 0.5f, points)
        assertEquals(-50f, rssi, 0.5f)
    }

    @Test
    fun testTwoPointsInterpolationMidpoint() {
        val points = listOf(
            HeatmapSurveyPoint(0.2f, 0.5f, -40f, 1),
            HeatmapSurveyPoint(0.8f, 0.5f, -60f, 2)
        )
        // Midpoint at 0.5, 0.5 should be equidistant (-50 dBm)
        val rssi = heatmapEngine.interpolateRssiAt(0.5f, 0.5f, points)
        assertEquals(-50f, rssi, 1.0f)
    }

    @Test
    fun testRssiColorThresholds() {
        val colorStrong = heatmapEngine.getRssiColor(-50f)
        val colorModerate = heatmapEngine.getRssiColor(-65f)
        val colorWeak = heatmapEngine.getRssiColor(-75f)
        val colorDeadzone = heatmapEngine.getRssiColor(-85f)

        assertTrue(colorStrong != colorDeadzone)
        assertTrue(colorModerate != colorWeak)
    }

    @Test
    fun testInterpolateArgbThresholds() {
        val argbStrong = heatmapEngine.interpolateArgb(-30f)
        val argbModerate = heatmapEngine.interpolateArgb(-65f)
        val argbWeak = heatmapEngine.interpolateArgb(-85f)

        // Verify alpha channel is 0xBB (187)
        assertEquals(0xBB, (argbStrong ushr 24) and 0xFF)
        assertEquals(0xBB, (argbModerate ushr 24) and 0xFF)
        assertEquals(0xBB, (argbWeak ushr 24) and 0xFF)

        // Strong should have higher green component than red
        val strongRed = (argbStrong ushr 16) and 0xFF
        val strongGreen = (argbStrong ushr 8) and 0xFF
        assertTrue(strongGreen > strongRed)

        // Weak should have higher red component than green
        val weakRed = (argbWeak ushr 16) and 0xFF
        val weakGreen = (argbWeak ushr 8) and 0xFF
        assertTrue(weakRed > weakGreen)
    }
}
