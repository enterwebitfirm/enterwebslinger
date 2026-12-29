package `in`.enterweb.slinger.core.data.assets

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.security.MessageDigest

class OfflineAssetChecksumTest {

    private fun computeSha256(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val hash = digest.digest(bytes)
        return hash.joinToString("") { "%02x".format(it) }
    }

    @Test
    fun testSha256ChecksumVerification() {
        val sampleData = "00-50-56\tVMware, Inc.\n00-0C-29\tVMware, Inc.\n".toByteArray(Charsets.UTF_8)
        val checksum = computeSha256(sampleData)

        assertEquals(64, checksum.length)
        assertEquals(checksum, computeSha256(sampleData))

        val alteredData = "00-50-56\tVMware, Inc.\n00-0C-29\tTampered, Inc.\n".toByteArray(Charsets.UTF_8)
        val alteredChecksum = computeSha256(alteredData)

        assertNotEquals(checksum, alteredChecksum)
    }

    @Test
    fun testEmptyBytesChecksum() {
        val emptyChecksum = computeSha256(ByteArray(0))
        // Known SHA-256 of empty string is e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", emptyChecksum)
    }

    @Test
    fun testBundledOuiDatabaseMetadata_reportsRealCountsSizeAndSha256() {
        val assetFile = listOf(
            File("src/main/assets/oui_database.tsv"),
            File("core/data/src/main/assets/oui_database.tsv")
        ).firstOrNull { it.exists() }
        assertNotNull("Expected bundled oui_database.tsv asset to exist", assetFile)

        val rawBytes = assetFile!!.readBytes()
        val metadata = rawBytes.inputStream().use { OfflineAssetManager.inspectOuiStream(it) }

        assertTrue("Expected > 800 bundled OUI records, got ${metadata.recordCount}", metadata.recordCount > 800L)
        assertTrue("Expected byte size > 0", metadata.byteSize > 0L)
        assertEquals(rawBytes.size.toLong(), metadata.byteSize)
        assertTrue("Expected diskSizeMb > 0f", metadata.diskSizeMb > 0f)
        assertTrue(
            "Expected 64-char lowercase SHA-256 hex digest, got ${metadata.sha256Hex}",
            metadata.sha256Hex.matches(Regex("^[0-9a-f]{64}$"))
        )
        assertEquals(computeSha256(rawBytes), metadata.sha256Hex)
    }

    @Test
    fun testInspectOuiStream_deduplicatesAndSkipsComments() {
        val sample = """
            # comment line
            00:00:0C	Cisco Systems
            00-00-0c	Cisco Systems Duplicate
            0418D6	Ubiquiti Networks

        """.trimIndent().toByteArray(Charsets.UTF_8)

        val metadata = ByteArrayInputStream(sample).use { OfflineAssetManager.inspectOuiStream(it) }
        assertEquals(2L, metadata.recordCount)
        assertEquals(sample.size.toLong(), metadata.byteSize)
        assertEquals(computeSha256(sample), metadata.sha256Hex)
    }
}
