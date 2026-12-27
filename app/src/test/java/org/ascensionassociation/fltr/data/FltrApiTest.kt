package org.ascensionassociation.fltr.data

import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.time.Instant

/**
 * Runs the API client against an HTTPS server with a self-signed certificate
 * that, like FLTR's, isn't valid for the address it's reached on.
 */
class FltrApiTest {

    private val token = "ab".repeat(32)
    private val cert = HeldCertificate.Builder().commonName("fltr").build()
    private val server = MockWebServer()

    @Before
    fun setUp() {
        server.useHttps(HandshakeCertificates.Builder().heldCertificate(cert).build().sslSocketFactory())
        server.start()
    }

    @After
    fun tearDown() {
        server.close()
    }

    private fun api(pin: String = PinnedTls.spkiPin(cert.keyPair.public)): FltrApi {
        // 127.0.0.1 isn't in the certificate: only the pin makes this work.
        val url = "https://127.0.0.1:${server.port}"
        return FltrApi(Pairing(url, token, pin))
    }

    private fun json(body: String, code: Int = 200) =
        MockResponse.Builder().code(code).addHeader("Content-Type", "application/json").body(body).build()

    @Test
    fun trustsThePinnedKeyAndSendsTheToken() = runTest {
        server.enqueue(
            json(
                """{"mode":"queue","fail_closed":true,"protocols":["YouTube"],"started":"2026-10-12T08:00:00Z",
                   "time":"2026-10-12T15:00:00Z","uptime_seconds":25200,"next_reset":"2026-10-13T00:00:00-06:00",
                   "rules":{"ip":1,"mac":3,"ja4":0},"users":2,"some_future_field":1}"""
            )
        )
        val status = api().status()
        assertEquals("queue", status.mode)
        assertEquals(null, status.version) // an appliance from before 0.2.26
        assertEquals(listOf("YouTube"), status.protocols)
        assertEquals("2026-10-13T06:00:00Z", parseTime(status.nextReset).toString())

        val request = server.takeRequest()
        assertEquals("/api/v1/status", request.url.encodedPath)
        assertEquals("Bearer $token", request.headers["Authorization"])
    }

    @Test
    fun tradesThePairingCodeForThisPhonesOwnToken() = runTest {
        val own = "cd".repeat(32)
        server.enqueue(json("""{"id":"5a1c9e0f2b7d4e63","name":"Pixel 9","token":"$own"}""", code = 201))
        val pairing = Pairing("https://127.0.0.1:${server.port}", token, PinnedTls.spkiPin(cert.keyPair.public))
        val traded = PhoneToken.ensure(pairing, "Pixel 9")
        assertEquals(own, traded.token)
        assertEquals("5a1c9e0f2b7d4e63", traded.phoneId)
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/v1/phones", request.url.encodedPath)
        assertEquals("Bearer $token", request.headers["Authorization"])
        assertEquals("""{"name":"Pixel 9"}""", request.body?.utf8())

        // Already traded: nothing to do.
        assertEquals(traded, PhoneToken.ensure(traded, "Pixel 9"))
    }

    @Test
    fun keepsThePairingCodeWithAnApplianceFromBefore() = runTest {
        server.enqueue(json("""{"error":"404 page not found"}""", code = 404))
        val pairing = Pairing("https://127.0.0.1:${server.port}", token, PinnedTls.spkiPin(cert.keyPair.public))
        assertEquals(pairing, PhoneToken.ensure(pairing, "Pixel 9"))
    }

    @Test
    fun rejectsAnyOtherKey() = runTest {
        server.enqueue(json("{}"))
        val other = HeldCertificate.Builder().build()
        try {
            api(pin = PinnedTls.spkiPin(other.keyPair.public)).status()
            fail("expected WrongAppliance")
        } catch (e: ApiException.WrongAppliance) {
            // expected
        }
    }

    @Test
    fun decodesProtectionAndRouter() = runTest {
        server.enqueue(
            json(
                """{"mode":"queue","protection":{"state":"waiting","message":"Not protecting","devices_active":3},
                "events":[{"id":7,"kind":"offline","message":"Off","from":"2026-10-12T06:00:00Z","to":"2026-10-12T08:00:00Z"},
                {"id":6,"kind":"router_side","message":"Plugged in"}]}"""
            )
        )
        val st = api().status()
        assertEquals("waiting", st.protection?.state)
        assertTrue(st.protection!!.unprotected)
        assertEquals(3, st.protection!!.devicesActive)
        assertEquals(listOf(7L, 6L), st.events.map { it.id })
        assertTrue(st.events[0].warning)
        assertFalse(st.events[1].warning)

        server.enqueue(json("""{"mode":"queue"}"""))
        val old = api().status()
        assertNull(old.protection)
        assertTrue(old.events.isEmpty())

        server.enqueue(json("""[{"ip":"192.168.1.1","router":true},{"ip":"192.168.1.10"}]"""))
        val devices = api().devices()
        assertTrue(devices[0].router)
        assertFalse(devices[1].router)
    }

    @Test
    fun decodesTheVersion() = runTest {
        server.enqueue(json("""{"version":"0.2.26","mode":"queue","fail_closed":true,"timezone":"America/Phoenix","timezone_source":"app"}"""))
        assertEquals("0.2.26", api().status().version)
    }

    @Test
    fun decodesTheIpv6Offer() = runTest {
        server.enqueue(
            json(
                """{"mode":"queue","protection":{"state":"steering","devices_active":5,
                "ipv6":{"since":"2026-12-02T18:00:00Z","last_advert":"2026-12-02T19:20:00Z","router":"aa:bb:cc:00:00:01",
                "prefixes":["2001:db8:1:2::/64"],"devices":[{"mac":"02:11:22:33:44:55","addresses":["2001:db8:1:2::1234"],"last_seen":"2026-12-02T19:18:40Z"}]}},
                "events":[{"id":9,"kind":"ipv6","message":"Your router offers IPv6"},{"id":8,"kind":"ipv6_off","message":"Stopped"}]}"""
            )
        )
        val st = api().status()
        val offer = st.protection!!.ipv6!!
        assertEquals(listOf("2001:db8:1:2::/64"), offer.prefixes)
        assertEquals("02:11:22:33:44:55", offer.devices.single().mac)
        assertFalse(st.protection!!.unprotected)
        assertTrue(st.events[0].warning)
        assertFalse(st.events[1].warning)

        server.enqueue(json("""{"mode":"queue","protection":{"state":"steering"}}"""))
        assertNull(api().status().protection!!.ipv6)
    }

    @Test
    fun homePauseCalls() = runTest {
        server.enqueue(json("""{"paused":true,"from":"2026-12-15T01:00:00Z","until":"2026-12-15T02:00:00Z"}"""))
        val paused = api().pauseHome(3600)
        var request = server.takeRequest()
        assertEquals("PUT", request.method)
        assertEquals("/api/v1/pause", request.url.encodedPath)
        assertEquals("""{"seconds":3600}""", request.body?.utf8())
        val at = java.time.Instant.parse("2026-12-15T01:30:00Z")
        assertTrue(paused.pausedAt(at))
        assertFalse(paused.pausedAt(at.plusSeconds(1800))) // its hour is up

        server.enqueue(json("""{"paused":true,"from":"2026-12-15T01:00:00Z"}"""))
        assertTrue(api().pauseHome(0).pausedAt(at.plusSeconds(86400))) // until resumed
        server.takeRequest()

        server.enqueue(json("""{"paused":false}"""))
        assertFalse(api().resumeHome().paused)
        request = server.takeRequest()
        assertEquals("DELETE", request.method)
        assertEquals("/api/v1/pause", request.url.encodedPath)

        server.enqueue(json("""{"error":"not found"}""", 404))
        try {
            api().homePause()
            fail("an appliance from before 0.3.13 answers 404")
        } catch (_: ApiException.NotFound) {
        }
    }

    @Test
    fun signInCalls() = runTest {
        server.enqueue(json("""{"enabled":true}"""))
        assertTrue(api().setSignIn(true).enabled)
        var request = server.takeRequest()
        assertEquals("PUT", request.method)
        assertEquals("/api/v1/signin", request.url.encodedPath)
        assertEquals("""{"enabled":true}""", request.body?.utf8())
        // false is sent too: the appliance turns {} away.
        server.enqueue(json("""{"enabled":false}"""))
        assertFalse(api().setSignIn(false).enabled)
        assertEquals("""{"enabled":false}""", server.takeRequest().body?.utf8())
        server.enqueue(json("""{"blocked":false}"""))
        assertFalse(api().setIpv6Blocked(false).blocked)
        request = server.takeRequest()
        assertEquals("/api/v1/ipv6", request.url.encodedPath)
        assertEquals("""{"blocked":false}""", request.body?.utf8())

        server.enqueue(json("""{"resetting":true}"""))
        assertTrue(api().resetAppliance().resetting)
        request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/v1/reset", request.url.encodedPath)
        assertEquals("""{"confirm":"reset"}""", request.body?.utf8())

        server.enqueue(json("""{"name":"kid","has_pin":true,"devices":[{"type":"mac","value":"02:aa:00:00:00:30","source":"signin"}]}"""))
        val kid = api().setPin("kid", "1234")
        assertTrue(kid.hasPin)
        assertEquals(UserDevice.SOURCE_SIGNIN, kid.devices.single().source)
        assertFalse(kid.devices.single().editable)
        request = server.takeRequest()
        assertEquals("/api/v1/users/kid/pin", request.url.encodedPath)
        assertEquals("""{"pin":"1234"}""", request.body?.utf8())

        server.enqueue(
            json(
                """[{"id":"s1","kind":"guest","guest":"Sam","start":"2026-10-12T18:00:00Z","end":"2026-10-13T06:00:00Z",
                "latest":"2026-10-19T18:00:00Z","devices":[{"mac":"06:aa:00:00:00:32","ip":"192.168.1.32"}]}]"""
            )
        )
        val sessions = api().sessions()
        assertEquals("Sam", sessions.single().guest)
        server.takeRequest()

        server.enqueue(json("""{"id":"r1","kind":"guest","status":"allowed","ip":"192.168.1.32","guest":"Sam","until":"2026-10-14T06:00:00Z"}"""))
        val done = api().decide("r1", FltrRequest.DECISION_ALLOW, java.time.Instant.parse("2026-10-14T06:00:00Z"))
        assertEquals("Sam", done.guest)
        request = server.takeRequest()
        assertEquals("""{"decision":"allow","until":"2026-10-14T06:00:00Z"}""", request.body?.utf8())

        server.enqueue(json("""{"id":"r2","kind":"site","status":"denied","ip":"192.168.1.10"}"""))
        api().decide("r2", FltrRequest.DECISION_DENY)
        assertEquals("""{"decision":"deny"}""", server.takeRequest().body?.utf8())
    }

    @Test
    fun decodesBlocklistEntries() = runTest {
        server.enqueue(
            json(
                """[{"time":"2026-10-12T14:20:05Z","proto":"dns","client":"192.168.1.10","class":"DNS",
                "host":"www.bet365.com","user":"alice","reason":"blocklist","list":"HaGeZi Gambling",
                "category":"Gambling","entry":"bet365.com"},
                {"time":"2026-10-12T14:21:00Z","class":"DNS","host":"x.example","reason":"blocklist","list":"lists.example.org/x"},
                {"time":"2026-10-12T14:22:00Z","class":"TLS.YouTube","reason":"rule","rule":{"type":"ip","value":"192.168.1.10/32"}}]"""
            )
        )
        val (list, unknown, rule) = api().blocks()
        assertTrue(list.fromList)
        assertEquals("Gambling", list.app)
        assertEquals("HaGeZi Gambling", list.list)
        assertEquals("bet365.com", list.entry)
        assertNull(list.rule)
        assertEquals("Blocked site", unknown.app)
        assertFalse(rule.fromList)
        assertEquals("YouTube", rule.app)
    }

    @Test
    fun requestsAndDecisions() = runTest {
        server.enqueue(
            json(
                """[{"id":"r1","kind":"site","status":"pending","ip":"192.168.1.10","user":"alice","host":"www.x.example",
                "domain":"x.example","category":"Risky sites","blocked":3,"message":"homework"},
                {"id":"r2","kind":"time","status":"allowed","ip":"192.168.1.11","minutes":30}]"""
            )
        )
        val (site, time) = api().requests()
        assertTrue(site.pending && site.isSite)
        assertEquals("x.example", site.domain)
        assertEquals(3, site.blocked)
        assertFalse(time.pending || time.isSite)
        assertEquals(30, time.minutes)

        server.enqueue(json("""{"id":"r1","kind":"site","status":"allowed","decision":"allow_hour","until":"2026-10-12T16:00:00Z"}"""))
        val done = api().decide("r1", FltrRequest.DECISION_ALLOW_HOUR)
        assertEquals(FltrRequest.STATUS_ALLOWED, done.status)
        server.takeRequest() // the GET
        val post = server.takeRequest()
        assertEquals("/api/v1/requests/r1", post.url.encodedPath)
        assertEquals("""{"decision":"allow_hour"}""", post.body?.utf8())

        server.enqueue(json("""{"error":"request r1 is already allowed"}""", code = 409))
        try {
            api().decide("r1", FltrRequest.DECISION_DENY)
            fail("expected AlreadyDecided")
        } catch (e: ApiException.AlreadyDecided) {
        }
    }

    @Test
    fun linksReleasesAndForgetsPhones() = runTest {
        server.enqueue(json("""[{"id":"c1","user":"bob","name":"TCL","linked":"2026-12-24T10:00:00Z","last_seen":"2026-12-24T12:00:00Z","app_version":"0.1.0","protected":true}]"""))
        val phone = api().companions().single()
        assertEquals("bob", phone.user)
        assertEquals(true, phone.protected)
        assertEquals(false, phone.releasing)
        server.takeRequest()

        server.enqueue(json("""{"token":"$token","expires":"2026-12-24T12:10:00Z"}""", code = 201))
        assertEquals(token, api().inviteCompanion("bob").token)
        val invite = server.takeRequest()
        assertEquals("POST /api/v1/users/bob/companions", "${invite.method} ${invite.url.encodedPath}")

        server.enqueue(json("""{"error":"too many phones are linked; release one first"}""", code = 409))
        try {
            api().inviteCompanion("bob")
            fail("expected Conflict")
        } catch (e: ApiException.Conflict) {
            assertEquals("Too many phones are linked; release one first", e.message)
        }
        server.takeRequest()

        server.enqueue(json("""[{"id":"c1","user":"bob","releasing":true}]"""))
        assertEquals(true, api().removeCompanion("c1", forget = false).single().releasing)
        val release = server.takeRequest()
        assertEquals("DELETE /api/v1/companions/c1", "${release.method} ${release.url.encodedPath}")
        assertEquals(null, release.url.query)

        server.enqueue(json("[]"))
        assertEquals(emptyList<LinkedPhone>(), api().removeCompanion("c1", forget = true))
        assertEquals("forget=true", server.takeRequest().url.query)
    }

    @Test
    fun marksTheRouterByThePhonesGateway() {
        val seen = listOf(
            SeenDevice(ip = "192.168.1.1"),
            SeenDevice(ip = "192.168.1.10"),
            SeenDevice(ip = "192.168.1.254", router = true),
        )
        val marked = markRouter(seen, listOf("192.168.1.1"))
        assertEquals(listOf("192.168.1.10", "192.168.1.1", "192.168.1.254"), marked.map { it.ip })
        assertEquals(listOf(false, true, true), marked.map { it.router })
        assertEquals(listOf(false, false, true), markRouter(seen, emptyList()).map { it.router })
    }

    @Test
    fun decodesUsers() = runTest {
        server.enqueue(
            json(
                """[{"name":"alice","allowance_seconds":7200,"used_seconds":2580,"all_seconds":9300,"extra_seconds":1800,
                    "remaining_seconds":6420,"paused":false,"managed":true,
                    "devices":[{"type":"mac","value":"aa:bb:cc:dd:ee:01","source":"settings"},
                               {"type":"ip","value":"192.168.1.23/32","source":"rules"}]}]"""
            )
        )
        val alice = api().users().single()
        assertEquals(9000, alice.totalSeconds)
        assertEquals(9300L, alice.allSeconds)
        assertEquals(6420f / 9000f, alice.remainingFraction, 0.0001f)
        assertEquals(listOf("aa:bb:cc:dd:ee:01"), alice.settingsDevices.map { it.value })
        assertFalse(alice.devices[1].editable)
    }

    @Test
    fun putSendsOnlyDocumentedFields() = runTest {
        server.enqueue(json("""{"name":"bob","allowance_seconds":3600,"devices":[]}"""))
        api().putUser("bob", PutUserBody(allowanceSeconds = 3600, devices = listOf(DeviceBody("ip", "192.168.1.9"))))
        val request = server.takeRequest()
        assertEquals("PUT", request.method)
        assertEquals("/api/v1/users/bob", request.url.encodedPath)
        assertEquals(
            """{"allowance_seconds":3600,"devices":[{"type":"ip","value":"192.168.1.9"}]}""",
            request.body?.utf8(),
        )
    }

    @Test
    fun nullAllowanceIsLeftOut() = runTest {
        server.enqueue(json("""{"name":"bob"}"""))
        api().putUser("bob", PutUserBody(devices = listOf(DeviceBody("mac", "aa:bb:cc:dd:ee:02"))))
        assertEquals("""{"devices":[{"type":"mac","value":"aa:bb:cc:dd:ee:02"}]}""", server.takeRequest().body?.utf8())
    }

    @Test
    fun pauseAndExtraUseTheRightMethods() = runTest {
        repeat(3) { server.enqueue(json("""{"name":"alice","paused":true}""")) }
        val a = api()
        assertTrue(a.setPaused("alice", true).paused)
        a.setPaused("alice", false)
        a.addExtra("alice", -900)
        assertEquals("PUT", server.takeRequest().method)
        assertEquals("DELETE", server.takeRequest().method)
        val extra = server.takeRequest()
        assertEquals("/api/v1/users/alice/extra", extra.url.encodedPath)
        assertEquals("""{"seconds":-900}""", extra.body?.utf8())
    }

    @Test
    fun blocksQueryAndClassField() = runTest {
        server.enqueue(
            json(
                """[{"time":"2026-10-12T22:19:17.702995018Z","proto":"tcp","client":"192.168.1.10","client_port":35338,
                    "server":"142.250.1.1","server_port":443,"class":"TLS.YouTube","host":"www.youtube.com",
                    "rule":{"type":"ip","value":"192.168.1.0/28"},"reason":"allowance_exhausted","mode":"queue"}]"""
            )
        )
        val block = api().blocks(user = "alice", limit = 5000).single()
        assertEquals("YouTube", block.app)
        assertEquals(BlockEntry.REASON_ALLOWANCE, block.reason)
        val url = server.takeRequest().url
        assertEquals("alice", url.queryParameter("user"))
        assertEquals("1000", url.queryParameter("limit"))
    }

    private fun blocksPage(times: List<Instant>) =
        json(times.joinToString(",", "[", "]") { """{"time":"$it","class":"DNS","host":"x.example","reason":"blocklist"}""" })

    @Test
    fun blocksBetweenFollowsPages() = runTest {
        val start = Instant.parse("2026-12-01T07:00:00Z")
        val end = start.plusSeconds(86_400)
        val times = (0 until BLOCKS_PAGE + 20).map { start.plusSeconds(it * 60L) }
        server.enqueue(blocksPage(times.drop(20)))
        server.enqueue(blocksPage(times.take(20)))
        val pages = api().blocksBetween(start, end)
        assertEquals(times.reversed().map { it.toString() }, pages.blocks.map { it.time })
        assertFalse(pages.truncated || pages.outdated)
        assertEquals(end.toString(), server.takeRequest().url.queryParameter("until"))
        assertEquals(times[20].toString(), server.takeRequest().url.queryParameter("until"))
    }

    @Test
    fun blocksBetweenOnAnOldAppliance() = runTest {
        // Before 0.6.17 it ignores until: only what's in the range counts, and it says so.
        val start = Instant.parse("2026-12-01T07:00:00Z")
        val end = start.plusSeconds(86_400)
        server.enqueue(blocksPage(listOf(end.minusSeconds(60), end.plusSeconds(60))))
        val pages = api().blocksBetween(start, end)
        assertEquals(1, pages.blocks.size)
        assertTrue(pages.outdated)
    }

    @Test
    fun deleteAccepts204() = runTest {
        server.enqueue(MockResponse.Builder().code(204).build())
        api().deleteUser("bob")
        assertEquals("DELETE", server.takeRequest().method)
    }

    @Test
    fun mapsHttpErrors() {
        assertTrue(FltrApi.httpError(401, "{}", null) is ApiException.Unauthorized)
        assertTrue(FltrApi.httpError(403, """{"error":"forbidden"}""", null) is ApiException.NotHome)
        val limited = FltrApi.httpError(429, "", " 42 ")
        assertEquals(42L, (limited as ApiException.RateLimited).retryAfterSeconds)
        assertNull((FltrApi.httpError(429, "", "soon") as ApiException.RateLimited).retryAfterSeconds)
        val bad = FltrApi.httpError(400, """{"error":"allowance_seconds 90000 out of range (0 to 86400)"}""", null)
        assertEquals("Allowance_seconds 90000 out of range (0 to 86400)", bad.message)
        assertTrue(FltrApi.httpError(404, "", null) is ApiException.NotFound)
        assertTrue(FltrApi.httpError(500, "not json", null) is ApiException.Server)
    }

    @Test
    fun unreachableServer() = runTest {
        val port = server.port
        server.close()
        try {
            FltrApi(Pairing("https://127.0.0.1:$port", token, PinnedTls.spkiPin(cert.keyPair.public))).status()
            fail("expected Unreachable")
        } catch (e: ApiException.Unreachable) {
            // expected
        }
    }

    @Test
    fun checksASite() = runTest {
        server.enqueue(
            json("""{"domain":"bet365.com","host":"bet365.com","blocked":true,"list":"HaGeZi Gambling","category":"Gambling","entry":"bet365.com"}""")
        )
        val c = api().checkSite("https://bet365.com/sports")
        assertTrue(c.blocked && c.canAllow)
        assertEquals("Gambling", c.category)
        assertEquals("/api/v1/check/https:%2F%2Fbet365.com%2Fsports", server.takeRequest().url.encodedPath)
    }
}
