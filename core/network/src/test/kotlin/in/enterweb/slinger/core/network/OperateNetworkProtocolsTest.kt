package `in`.enterweb.slinger.core.network

import `in`.enterweb.slinger.core.network.cloud.AwsSigV4Signer
import `in`.enterweb.slinger.core.network.database.MySqlWireClient
import `in`.enterweb.slinger.core.network.database.PostgreSqlWireClient
import `in`.enterweb.slinger.core.network.iot.CoapClient
import `in`.enterweb.slinger.core.network.iot.CoapMethod
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class OperateNetworkProtocolsTest {

    @Test
    fun testAwsSigV4SignerCalculatesValidHeaders() {
        val signer = AwsSigV4Signer()
        val headers = mapOf("content-type" to "application/x-www-form-urlencoded")
        val fixedDate = Date(1700000000000L) // 2023-11-14T22:13:20Z

        val signed = signer.signRequest(
            method = "POST",
            uriString = "https://ec2.us-east-1.amazonaws.com/?Action=DescribeInstances&Version=2016-11-15",
            headers = headers,
            payload = "",
            region = "us-east-1",
            service = "ec2",
            accessKey = "AKIAIOSFODNN7EXAMPLE",
            secretKey = "wJalrXUtnFEMI/K7MDENG/bPxRfiCYEXAMPLEKEY",
            date = fixedDate
        )

        assertNotNull(signed["Authorization"])
        val auth = signed["Authorization"]!!
        assertTrue(auth.startsWith("AWS4-HMAC-SHA256 Credential=AKIAIOSFODNN7EXAMPLE/"))
        assertTrue(auth.contains("/us-east-1/ec2/aws4_request"))
        assertTrue(auth.contains("SignedHeaders="))
        assertTrue(auth.contains("Signature="))
        assertEquals("ec2.us-east-1.amazonaws.com", signed["host"])
        assertNotNull(signed["x-amz-date"])
        assertNotNull(signed["x-amz-content-sha256"])
    }

    @Test
    fun testCoapClientPacketBuildingAndTimeout() = runBlocking {
        val coapClient = CoapClient()
        // Connecting to a loopback port where no CoAP server runs should gracefully return error without crash
        val resp = coapClient.sendRequest(
            host = "127.0.0.1",
            port = 59999,
            method = CoapMethod.GET,
            uriPath = ".well-known/core",
            timeoutMs = 200
        )
        assertFalse(resp.isSuccess)
        assertNotNull(resp.errorMessage)
    }

    @Test
    fun testPostgreSqlWireClientConnectionRefusedHandling() = runBlocking {
        val pgClient = PostgreSqlWireClient()
        // Connect to port with no server
        val result = pgClient.executeQuery(
            host = "127.0.0.1",
            port = 54329,
            user = "postgres",
            password = "pwd",
            database = "postgres",
            sql = "SELECT 1;",
            timeoutMs = 200
        )
        assertFalse(result.isSuccess)
        assertNotNull(result.errorMessage)
    }

    @Test
    fun testMySqlWireClientConnectionRefusedHandling() = runBlocking {
        val mySqlClient = MySqlWireClient()
        val result = mySqlClient.executeQuery(
            host = "127.0.0.1",
            port = 33069,
            user = "root",
            password = "pwd",
            database = "test",
            sql = "SHOW DATABASES;",
            timeoutMs = 200
        )
        assertFalse(result.isSuccess)
        assertNotNull(result.errorMessage)
    }
}
