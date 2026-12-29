package `in`.enterweb.slinger.feature.aiops

import `in`.enterweb.slinger.feature.aiops.llm.GeminiSseParser
import `in`.enterweb.slinger.feature.aiops.llm.OpenAiSseParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiSseParserTest {

    @Test
    fun testParseGeminiTextChunk() {
        val sseLine = """data: {"candidates": [{"content": {"parts": [{"text": "Checking gateway reachability..."}]}}]}"""
        val chunk = GeminiSseParser.parseLine(sseLine)

        assertNotNull(chunk)
        assertEquals("Checking gateway reachability...", chunk!!.textDelta)
        assertEquals("", chunk.reasoningDelta)
        assertFalse(chunk.isComplete)
    }

    @Test
    fun testParseGeminiThoughtChunk() {
        val sseLine = """data: {"candidates": [{"content": {"parts": [{"text": "Investigating routing table anomalies.", "thought": true}]}}]}"""
        val chunk = GeminiSseParser.parseLine(sseLine)

        assertNotNull(chunk)
        assertEquals("", chunk!!.textDelta)
        assertEquals("Investigating routing table anomalies.", chunk.reasoningDelta)
    }

    @Test
    fun testParseGeminiFunctionCallChunk() {
        val sseLine = """data: {"candidates": [{"content": {"parts": [{"functionCall": {"name": "run_ping", "args": {"host": "192.168.1.1", "count": 4}}}]}}]}"""
        val chunk = GeminiSseParser.parseLine(sseLine)

        assertNotNull(chunk)
        assertEquals(1, chunk!!.toolCalls.size)
        val toolCall = chunk.toolCalls.first()
        assertEquals("run_ping", toolCall.toolName)
        assertTrue(toolCall.argumentsJson.contains("192.168.1.1"))
    }

    @Test
    fun testParseGeminiCompletionChunk() {
        val sseLine = """data: {"candidates": [{"finishReason": "STOP"}]}"""
        val chunk = GeminiSseParser.parseLine(sseLine)

        assertNotNull(chunk)
        assertTrue(chunk!!.isComplete)
        assertEquals("STOP", chunk.finishReason)
    }

    @Test
    fun testParseOpenAiStreamingDeltaAndToolCall() {
        val sseLine = """data: {"choices": [{"delta": {"content": "Inspecting DNS records", "reasoning_content": "Querying root DNS servers"}, "finish_reason": null}]}"""
        val chunk = OpenAiSseParser.parseLine(sseLine)

        assertNotNull(chunk)
        assertEquals("Inspecting DNS records", chunk!!.textDelta)
        assertEquals("Querying root DNS servers", chunk.reasoningDelta)
        assertFalse(chunk.isComplete)
    }

    @Test
    fun testParseOpenAiDoneMarker() {
        val sseLine = "data: [DONE]"
        val chunk = OpenAiSseParser.parseLine(sseLine)

        assertNotNull(chunk)
        assertTrue(chunk!!.isComplete)
        assertEquals("stop", chunk.finishReason)
    }
}
