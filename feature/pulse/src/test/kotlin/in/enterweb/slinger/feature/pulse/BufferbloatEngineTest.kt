package `in`.enterweb.slinger.feature.pulse

import `in`.enterweb.slinger.feature.pulse.engine.BufferbloatEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class BufferbloatEngineTest {

    private lateinit var engine: BufferbloatEngine

    @Before
    fun setUp() {
        engine = BufferbloatEngine()
    }

    @Test
    fun testGradeAPlus() {
        val result = engine.calculateGrade(unloadedMs = 10, loadedMs = 13)
        assertEquals(3, result.deltaMs)
        assertTrue(result.grade.startsWith("A+"))
    }

    @Test
    fun testGradeA() {
        val result = engine.calculateGrade(unloadedMs = 10, loadedMs = 25)
        assertEquals(15, result.deltaMs)
        assertTrue(result.grade.startsWith("A GREAT"))
    }

    @Test
    fun testGradeB() {
        val result = engine.calculateGrade(unloadedMs = 15, loadedMs = 50)
        assertEquals(35, result.deltaMs)
        assertTrue(result.grade.startsWith("B"))
    }

    @Test
    fun testGradeC() {
        val result = engine.calculateGrade(unloadedMs = 20, loadedMs = 150)
        assertEquals(130, result.deltaMs)
        assertTrue(result.grade.startsWith("C"))
    }

    @Test
    fun testGradeF() {
        val result = engine.calculateGrade(unloadedMs = 20, loadedMs = 450)
        assertEquals(430, result.deltaMs)
        assertTrue(result.grade.startsWith("F"))
    }
}
