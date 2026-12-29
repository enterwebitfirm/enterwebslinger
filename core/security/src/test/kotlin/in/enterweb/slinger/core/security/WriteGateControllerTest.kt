package `in`.enterweb.slinger.core.security

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.security.MessageDigest

class WriteGateControllerTest {

    private lateinit var writeGateController: WriteGateControllerImpl

    @Before
    fun setUp() {
        writeGateController = WriteGateControllerImpl()
    }

    @Test
    fun testApproveActionWithCorrectHash() = runTest {
        val action = WriteGateAction("1", "SSH Batch", "10.0.10.1", "diff")

        val digest = MessageDigest.getInstance("SHA-256")
        val correctHash = digest.digest("diff".toByteArray()).joinToString("") { "%02x".format(it) }

        var result: WriteGateResult? = null
        val job = CoroutineScope(Dispatchers.Unconfined).launch {
            result = writeGateController.requestConfirmation(action)
        }

        writeGateController.approveCurrentAction(correctHash)
        job.join()

        assertEquals(WriteGateResult.Approved, result)
    }

    @Test
    fun testRejectActionWithTamperedHash() = runTest {
        val action = WriteGateAction("1", "SSH Batch", "10.0.10.1", "diff")

        var result: WriteGateResult? = null
        val job = CoroutineScope(Dispatchers.Unconfined).launch {
            result = writeGateController.requestConfirmation(action)
        }

        writeGateController.approveCurrentAction("tampered_hash")
        job.join()

        assertTrue(result is WriteGateResult.Rejected)
    }
}
