package com.hecac.bravia.data

import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class BraviaClientTest {
    private lateinit var server: MockWebServer
    private val client = BraviaClient()
    private val host get() = "${server.hostName}:${server.port}"

    @Before fun setUp() { server = MockWebServer().also { it.start() } }
    @After fun tearDown() { server.shutdown() }

    @Test fun testConnection_parsesModelAndMac() = runTest {
        server.enqueue(MockResponse().setBody(
            """{"id":1,"result":[{"model":"KDL-55W950B","macAddr":"54:35:30:C2:8A:EB"}]}"""))
        val info = client.testConnection(host, "1234").getOrThrow()
        assertEquals("KDL-55W950B", info.model)
        assertEquals("54:35:30:C2:8A:EB", info.mac)
        val req = server.takeRequest()
        assertEquals("/sony/system", req.path)
        assertEquals("1234", req.getHeader("X-Auth-PSK"))
        assertTrue(req.body.readUtf8().contains("getSystemInformation"))
    }

    @Test fun testConnection_errorBodyIsFailure() = runTest {
        server.enqueue(MockResponse().setBody("""{"error":[403,"Forbidden"],"id":1}"""))
        assertTrue(client.testConnection(host, "bad").isFailure)
    }

    @Test fun httpErrorIsFailure() = runTest {
        server.enqueue(MockResponse().setResponseCode(403))
        assertTrue(client.rpc(host, "x", "system", "getPowerStatus").isFailure)
    }

    @Test fun sendIrcc_buildsSoapRequest() = runTest {
        server.enqueue(MockResponse().setBody("<ok/>"))
        client.sendIrcc(host, "1234", "AAAAAQAAAAEAAABgAw==").getOrThrow()
        val req = server.takeRequest()
        assertEquals("/sony/IRCC", req.path)
        assertEquals("\"urn:schemas-sony-com:service:IRCC:1#X_SendIRCC\"", req.getHeader("SOAPACTION"))
        assertEquals("1234", req.getHeader("X-Auth-PSK"))
        assertTrue(req.body.readUtf8().contains("<IRCCCode>AAAAAQAAAAEAAABgAw==</IRCCCode>"))
    }

    @Test fun isOn_trueOnlyWhenActive() = runTest {
        server.enqueue(MockResponse().setBody("""{"id":1,"result":[{"status":"active"}]}"""))
        assertTrue(client.isOn(host, "1234"))
        server.enqueue(MockResponse().setBody("""{"id":1,"result":[{"status":"standby"}]}"""))
        assertFalse(client.isOn(host, "1234"))
    }

    @Test fun isOn_falseWhenUnreachable() = runTest {
        val h = host
        server.shutdown()
        assertFalse(client.isOn(h, "1234"))
    }

    @Test fun magicPacket_layout() {
        val p = BraviaClient.magicPacket("54:35:30:C2:8A:EB")
        assertEquals(102, p.size)
        assertTrue(p.take(6).all { it == 0xFF.toByte() })
        assertEquals(0x54.toByte(), p[6]); assertEquals(0xEB.toByte(), p[11])
        assertEquals(0x54.toByte(), p[96]) // 16.ª repetición
    }

    @Test fun magicPacket_rejectsBadMac() {
        assertThrows(IllegalArgumentException::class.java) { BraviaClient.magicPacket("54:35:30") }
    }

    private val info = """{"id":1,"result":[{"model":"KDL-55W950B","macAddr":"54:35:30:C2:8A:EB"}]}"""

    @Test fun findTv_picksResponsiveHostWithMatchingMac() = runTest {
        server.enqueue(MockResponse().setBody(info))
        // 127.0.0.1:1 rechaza la conexión; el servidor falso es la "TV".
        val found = client.findTv(listOf("127.0.0.1:1", host), "1234", "54:35:30:c2:8a:eb")
        assertEquals(host, found)
    }

    @Test fun findTv_rejectsOtherDevice() = runTest {
        server.enqueue(MockResponse().setBody(info))
        assertNull(client.findTv(listOf(host), "1234", "AA:BB:CC:DD:EE:FF"))
    }

    @Test fun findTv_nullWhenNothingResponds() = runTest {
        assertNull(client.findTv(listOf("127.0.0.1:1", "127.0.0.1:2"), "1234", null))
    }
}
