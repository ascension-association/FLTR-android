package org.ascensionassociation.fltr.data

import java.net.ServerSocket
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * With remote access, a request the home network can't carry goes through
 * the tunnel's loopback port (here, the mock appliance itself), and the way
 * that worked is tried first next time.
 */
class AwayRouteTest {

    private val token = "ab".repeat(32)
    private val cert = HeldCertificate.Builder().commonName("fltr").build()
    private val appliance = MockWebServer()
    private val away = AwayAccess(key = "k", peerId = "phone", appliancePeer = "appliance")

    private class FakeWay(private val port: Int) : AwayWay {
        var started = 0
        override val available = true
        override fun port(away: AwayAccess): Int { started++; return port }
        override fun stop() {}
        override fun newKey() = "k" to "phone"
    }

    @Before
    fun setUp() {
        appliance.useHttps(HandshakeCertificates.Builder().heldCertificate(cert).build().sslSocketFactory())
        appliance.start()
    }

    @After
    fun tearDown() {
        appliance.close()
    }

    /** A home address nothing listens on: the phone isn't at home. */
    private fun closedPort(): Int = ServerSocket(0).use { it.localPort }

    private fun status() = MockResponse.Builder().code(200).addHeader("Content-Type", "application/json")
        .body("""{"mode":"queue","protocols":[],"rules":{"ip":0,"mac":0,"ja4":0}}""").build()

    @Test
    fun goesAwayWhenHomeIsUnreachableAndRemembers() = runTest {
        appliance.enqueue(status())
        appliance.enqueue(status())
        val way = FakeWay(appliance.port)
        var onWifi = true
        val route = AwayRoute(way) { onWifi }
        val pairing = Pairing("https://127.0.0.1:${closedPort()}", token, PinnedTls.spkiPin(cert.keyPair.public), away)
        val api = FltrApi(pairing, route = route)

        assertFalse(route.awayFirst())
        api.status()
        assertTrue(route.away)
        assertTrue(route.awayFirst()) // away worked: tried first next time
        api.status()
        assertEquals(2, appliance.requestCount)
        assertEquals("Bearer $token", appliance.takeRequest().headers["Authorization"])
    }

    @Test
    fun withoutRemoteAccessStaysHome() = runTest {
        val way = FakeWay(appliance.port)
        val pairing = Pairing("https://127.0.0.1:${closedPort()}", token, PinnedTls.spkiPin(cert.keyPair.public))
        try {
            FltrApi(pairing, route = AwayRoute(way) { true }).status()
            org.junit.Assert.fail("expected Unreachable")
        } catch (e: ApiException.Unreachable) {
            // expected
        }
        assertEquals(0, way.started)
    }
}
