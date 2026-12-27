package org.ascensionassociation.fltr.data

import java.io.IOException
import java.time.Instant
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody

/** Why a call to FLTR failed, in terms the UI can act on. */
sealed class ApiException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    /** No connection at all: off the home network, or the appliance is down. */
    class Unreachable(cause: Throwable?) : ApiException("Can't reach your FLTR appliance.", cause)

    /** 403, or a connection FLTR closed before TLS: not on the home network. */
    class NotHome(cause: Throwable? = null) : ApiException("FLTR only answers on your home network.", cause)

    /** The server's key doesn't match the pin: some other device has this address. */
    class WrongAppliance(cause: Throwable?) : ApiException("The device at this address isn't your FLTR appliance.", cause)

    /** 401: the token was replaced with -unpair. */
    class Unauthorized : ApiException("This phone is no longer paired with FLTR.")

    /** 429: too many failed logins from this address. */
    class RateLimited(val retryAfterSeconds: Long?) : ApiException(
        "FLTR is pausing logins from this phone" +
            (retryAfterSeconds?.let { " for $it seconds." } ?: ".")
    )

    /** 409 from POST /pair: another app paired first, so only the QR code works now. */
    class AlreadyPaired(val reply: String? = null) : ApiException("Your FLTR appliance is already paired with another phone.")

    /** 409 from anything else, in the appliance's words. */
    class Conflict(message: String) : ApiException(message)

    /** 409 from POST /requests/{id}: someone already answered it. */
    class AlreadyDecided : ApiException("That request was already answered, maybe on another phone.")

    class NotFound(message: String) : ApiException(message)
    class BadRequest(message: String) : ApiException(message)
    class Server(val code: Int, message: String) : ApiException(message)
}

/**
 * Client for FLTR's app API v1 (docs/API.md). Every call needs the bearer
 * token from pairing and goes through the pinned [client].
 */
class FltrApi(
    private val pairing: Pairing,
    private val client: OkHttpClient = PinnedTls.client(pairing.pin),
    /** The way away from home, when this phone has remote access ([Pairing.away]). */
    private val route: AwayRoute? = null,
) {
    private val base: HttpUrl = pairing.url.toHttpUrl()

    // Away, a connection first crosses the relays: allow it more time.
    private val awayClient: OkHttpClient by lazy {
        client.newBuilder().connectTimeout(30, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).build()
    }

    suspend fun status(): FltrStatus = get(url("status"), FltrStatus.serializer())

    suspend fun users(): List<FltrUser> = get(url("users"), ListSerializer(FltrUser.serializer()))

    suspend fun user(name: String): FltrUser = get(url("users", name), FltrUser.serializer())

    suspend fun putUser(name: String, body: PutUserBody): FltrUser =
        call("PUT", url("users", name), json(PutUserBody.serializer(), body), FltrUser.serializer())

    suspend fun deleteUser(name: String) {
        execute("DELETE", url("users", name), null)
    }

    /** Grants (or with a negative value, takes back) extra time until the next reset. */
    suspend fun addExtra(name: String, seconds: Long): FltrUser =
        call("POST", url("users", name, "extra"), json(ExtraBody.serializer(), ExtraBody(seconds)), FltrUser.serializer())

    suspend fun setPaused(name: String, paused: Boolean): FltrUser =
        call(if (paused) "PUT" else "DELETE", url("users", name, "pause"), null, FltrUser.serializer())

    /** Gives [name] a bedtime, or with null takes it away; returns the user. */
    suspend fun setBedtime(name: String, bedtime: Bedtime?): FltrUser =
        if (bedtime == null) call("DELETE", url("users", name, "bedtime"), null, FltrUser.serializer())
        else call("PUT", url("users", name, "bedtime"), json(Bedtime.serializer(), bedtime), FltrUser.serializer())

    suspend fun devices(): List<SeenDevice> = get(url("devices"), ListSerializer(SeenDevice.serializer()))

    /** Names a device, or with an empty [name] removes its name. */
    suspend fun setName(type: String, value: String, name: String): NameBody =
        call("PUT", url("names"), json(NameBody.serializer(), NameBody(type, value, name)), NameBody.serializer())

    /** Blocks the device with [mac] from the internet, or with false lets it back online. */
    suspend fun setBlocked(mac: String, blocked: Boolean): BlockedBody =
        call(if (blocked) "PUT" else "DELETE", url("blocked", mac), null, BlockedBody.serializer())

    /** Marks the device with [mac] as smart home gear, or with false makes it an ordinary device (FLTR 0.3.12). */
    suspend fun setSmartHome(mac: String, on: Boolean): SmartHomeBody =
        call(if (on) "PUT" else "DELETE", url("smart-home", mac), null, SmartHomeBody.serializer())

    /** Says the smart home or shared device with [mac] is really itself, after an impostor alert (FLTR 0.3.12). */
    suspend fun trust(mac: String) {
        execute("PUT", url("devices", mac, "trust"), null)
    }

    /** Allows [domain] on the device with [mac] only, or with false takes it back (FLTR 0.3.12). */
    suspend fun allowOnDevice(mac: String, domain: String, allow: Boolean): DeviceAllowBody =
        call(if (allow) "PUT" else "DELETE", url("devices", mac, "allow", domain), null, DeviceAllowBody.serializer())

    /**
     * Removes a device from FLTR's list (by MAC address, else IP address),
     * with its name: for a guest's device that won't be back.
     */
    suspend fun forgetDevice(id: String) {
        execute("DELETE", url("devices", id), null)
    }

    /** Recent blocks, oldest first, as the API returns them. */
    suspend fun blocks(user: String? = null, since: Instant? = null, until: Instant? = null, limit: Int = 200): List<BlockEntry> {
        val u = url("blocks").newBuilder().apply {
            user?.let { addQueryParameter("user", it) }
            since?.let { addQueryParameter("since", it.toString()) }
            until?.let { addQueryParameter("until", it.toString()) }
            addQueryParameter("limit", limit.coerceIn(1, 1000).toString())
        }.build()
        return get(u, ListSerializer(BlockEntry.serializer()))
    }

    /** Blocks from [since] until just before [until], newest first, following pages back up to [max]. */
    suspend fun blocksBetween(since: Instant, until: Instant, max: Int = 5000): BlockPages {
        val all = mutableListOf<BlockEntry>()
        var before = until
        while (all.size < max) {
            val page = blocks(since = since.minusMillis(1), until = before, limit = BLOCKS_PAGE)
            val inRange = page.filter { b -> parseTime(b.time)?.isBefore(before) == true }
            all += inRange.asReversed()
            // Appliances before 0.6.17 ignore until and send the newest again.
            if (inRange.size < page.size) return BlockPages(all, outdated = true)
            if (page.size < BLOCKS_PAGE) return BlockPages(all)
            before = parseTime(page.first().time) ?: return BlockPages(all)
        }
        return BlockPages(all, truncated = true)
    }

    /** Requests from FLTR's page, newest first. Appliances older than 0.2.11 answer 404. */
    suspend fun requests(): List<FltrRequest> = get(url("requests"), ListSerializer(FltrRequest.serializer()))

    /** Answers a request with one of the FltrRequest.DECISION_ values; [until] ends a let-in guest's stay. */
    suspend fun decide(id: String, decision: String, until: Instant? = null): FltrRequest = try {
        call("POST", url("requests", id), json(DecisionBody.serializer(), DecisionBody(decision, until?.toString())), FltrRequest.serializer())
    } catch (e: ApiException.AlreadyPaired) { // 409
        throw ApiException.AlreadyDecided()
    }

    /** Whether new devices with a random address must sign in. Appliances without sign-in answer 404. */
    suspend fun signIn(): SignInSetting = get(url("signin"), SignInSetting.serializer())

    suspend fun setSignIn(enabled: Boolean): SignInSetting =
        call("PUT", url("signin"), json(SignInSetting.serializer(), SignInSetting(enabled)), SignInSetting.serializer())

    /** Whether IPv6 is blocked on the home network. Appliances without the switch answer 404. */
    suspend fun ipv6(): Ipv6Setting = get(url("ipv6"), Ipv6Setting.serializer())

    /** Whether the whole home is paused. Appliances before 0.3.13 answer 404. */
    suspend fun homePause(): HomePause = get(url("pause"), HomePause.serializer())

    /** Pauses the whole home for [seconds], or with 0 until resumed (FLTR 0.3.13). */
    suspend fun pauseHome(seconds: Long): HomePause =
        call("PUT", url("pause"), json(PauseBody.serializer(), PauseBody(seconds)), HomePause.serializer())

    /** Resumes the internet for the whole home (FLTR 0.3.13). */
    suspend fun resumeHome(): HomePause = call("DELETE", url("pause"), null, HomePause.serializer())

    /**
     * Resets the appliance to factory settings (FLTR 0.4.1), for a new owner:
     * it restarts, and forgets every paired phone and all its settings.
     * Older appliances answer 404.
     */
    suspend fun resetAppliance(): ResetState =
        call("POST", url("reset"), json(ResetBody.serializer(), ResetBody("reset")), ResetState.serializer())

    /** Whether malware and trackers are blocked with OISD Big rather than Small. Appliances before 0.4.8 answer 404. */
    suspend fun oisd(): OisdSetting = get(url("oisd"), OisdSetting.serializer())

    /** Whether FLTR watches for devices behaving as if taken over (FLTR 0.4.11). */
    suspend fun threatAlerts(): ThreatAlertsSetting = get(url("threat-alerts"), ThreatAlertsSetting.serializer())

    suspend fun setThreatAlerts(on: Boolean): ThreatAlertsSetting =
        call("PUT", url("threat-alerts"), json(ThreatAlertsSetting.serializer(), ThreatAlertsSetting(on)), ThreatAlertsSetting.serializer())

    /** "That was expected" for the device with [mac]'s alerts of [kind] (FLTR 0.4.11). */
    suspend fun expected(mac: String, kind: String, risk: String? = null, sites: List<String>? = null) {
        execute("PUT", url("devices", mac, "expected"), json(ExpectedBody.serializer(), ExpectedBody(kind, risk, sites)))
    }

    /** Lets a device FLTR keeps to its usual sites reach any site again (FLTR 0.4.11). */
    suspend fun releaseKept(mac: String) {
        execute("DELETE", url("devices", mac, "kept"), null)
    }

    suspend fun setOisdBig(big: Boolean): OisdSetting =
        call("PUT", url("oisd"), json(OisdSetting.serializer(), OisdSetting(big)), OisdSetting.serializer())

    suspend fun setIpv6Blocked(blocked: Boolean): Ipv6Setting =
        call("PUT", url("ipv6"), json(Ipv6Setting.serializer(), Ipv6Setting(blocked)), Ipv6Setting.serializer())

    /** Sets [name]'s sign-in PIN (4 to 6 digits), or with null removes it; returns the user. */
    suspend fun setPin(name: String, pin: String?): FltrUser =
        if (pin == null) call("DELETE", url("users", name, "pin"), null, FltrUser.serializer())
        else call("PUT", url("users", name, "pin"), json(PinBody.serializer(), PinBody(pin)), FltrUser.serializer())

    suspend fun sessions(): List<SignInSession> = get(url("sessions"), ListSerializer(SignInSession.serializer()))

    /** Changes a guest's end. */
    suspend fun setSessionEnd(id: String, until: Instant): SignInSession =
        call("PUT", url("sessions", id), json(UntilBody.serializer(), UntilBody(until.toString())), SignInSession.serializer())

    /** Signs a device out: it must sign in again. */
    suspend fun signOut(id: String) {
        execute("DELETE", url("sessions", id), null)
    }

    /** Sets the appliance's timezone (an IANA name; "" for the appliance's own); returns the new status. */
    suspend fun setTimeZone(name: String): FltrStatus =
        call("PUT", url("timezone"), json(TimeZoneBody.serializer(), TimeZoneBody(name)), FltrStatus.serializer())

    /** What FLTR manages, and every protocol it could. Appliances from before 0.2.23 answer 404. */
    suspend fun protocols(): ProtocolList = get(url("protocols"), ProtocolList.serializer())

    /** Replaces what FLTR manages; null goes back to the appliance's default. */
    suspend fun setProtocols(list: List<String>?): ProtocolList =
        call("PUT", url("protocols"), json(ProtocolsBody.serializer(), ProtocolsBody(list)), ProtocolList.serializer())

    /** Sites allowed for every device. Appliances from before 0.2.23 answer 404. */
    suspend fun allowlist(): Allowlist = get(url("allowlist"), Allowlist.serializer())

    /** Allows [domain] (and its subdomains) for every device; returns the new list. */
    suspend fun allowSite(domain: String): Allowlist = call("PUT", url("allowlist", domain), null, Allowlist.serializer())

    /** Takes back a site allowed for every device; returns the new list. */
    suspend fun unallowSite(domain: String): Allowlist = call("DELETE", url("allowlist", domain), null, Allowlist.serializer())

    /** Whether [domain] is blocked, and why. Appliances from before 0.6.20 answer 404. */
    suspend fun checkSite(domain: String): SiteCheck = get(url("check", domain), SiteCheck.serializer())

    /**
     * The hourly history since [since], oldest first, following pages up to
     * [maxEntries] entries. Appliances from before 0.2.40 answer 404.
     */
    suspend fun history(since: Instant, maxEntries: Int = 30_000): List<HistoryHour> {
        val all = mutableListOf<HistoryHour>()
        var from = since
        while (all.size < maxEntries) {
            val u = url("history").newBuilder()
                .addQueryParameter("type", "hour")
                .addQueryParameter("since", from.toString())
                .addQueryParameter("limit", "10000")
                .build()
            val page = get(u, ListSerializer(HistoryHour.serializer()))
            all += page
            if (page.size < 10_000) break
            // Entries share an hour's start time: start the next page just after it.
            from = parseTime(page.last().time)?.plusSeconds(1) ?: break
        }
        return all
    }

    /** Remote access (FLTR 0.5.0): the appliance's peer ID and the phones that have it. Older appliances answer 404. */
    suspend fun remote(): RemoteStatus = get(url("remote"), RemoteStatus.serializer())

    /** Turns remote access on for the phone with [peerId]; only on the home network. */
    suspend fun addRemotePhone(peerId: String, name: String): RemoteStatus =
        call("PUT", url("remote", "phones", peerId), json(RemotePhoneBody.serializer(), RemotePhoneBody(name)), RemoteStatus.serializer())

    /** Turns remote access off for the phone with [peerId]. */
    suspend fun removeRemotePhone(peerId: String): RemoteStatus =
        call("DELETE", url("remote", "phones", peerId), null, RemoteStatus.serializer())

    /**
     * Pairs this phone (FLTR 0.6.0), with the pairing code's token: the
     * appliance answers with a token of this phone's own. Older appliances
     * answer 404.
     */
    suspend fun pairPhone(name: String): PairedPhone =
        call("POST", url("phones"), json(PhoneNameBody.serializer(), PhoneNameBody(name)), PairedPhone.serializer())

    /** The admin phones paired with the appliance (FLTR 0.6.0). */
    suspend fun phones(): List<AdminPhone> = get(url("phones"), ListSerializer(AdminPhone.serializer()))

    /** Unpairs an admin phone, cutting it off at home and away. */
    suspend fun removePhone(id: String): List<AdminPhone> =
        call("DELETE", url("phones", id), null, ListSerializer(AdminPhone.serializer()))

    /** A code that pairs one more phone, once, within 10 minutes. */
    suspend fun invitePhone(): PhoneInvite = call("POST", url("phones", "invite"), null, PhoneInvite.serializer())

    /** The phones with Roam Companion. Appliances from before 0.6.18 answer 404. */
    suspend fun companions(): List<LinkedPhone> = get(url("companions"), ListSerializer(LinkedPhone.serializer()))

    /** A code that links one phone with Roam Companion to [user], once, within 10 minutes. */
    suspend fun inviteCompanion(user: String): PhoneInvite =
        orConflict { call("POST", url("users", user, "companions"), null, PhoneInvite.serializer()) }

    /**
     * Releases a linked phone, which stays listed until it confirms; or
     * [forget]s it at once, without releasing it.
     */
    suspend fun removeCompanion(id: String, forget: Boolean): List<LinkedPhone> {
        val url = url("companions", id).newBuilder().apply { if (forget) addQueryParameter("forget", "true") }.build()
        return call("DELETE", url, null, ListSerializer(LinkedPhone.serializer()))
    }

    private inline fun <T> orConflict(request: () -> T): T = try {
        request()
    } catch (e: ApiException.AlreadyPaired) {
        throw ApiException.Conflict(e.reply ?: "FLTR can't do that right now.")
    }

    /** Blocked domains by kind and the last speed test. Appliances from before 0.3.3 answer 404. */
    suspend fun metrics(): FltrMetrics = get(url("metrics"), FltrMetrics.serializer())

    /** Starts a speed test on the appliance; poll [metrics] for its result. */
    suspend fun startSpeedTest(): SpeedTestState = call("POST", url("speedtest"), ByteArray(0).toRequestBody(null), SpeedTestState.serializer())

    private fun url(vararg segments: String): HttpUrl =
        base.newBuilder().addPathSegments("api/v1").apply { segments.forEach { addPathSegment(it) } }.build()

    private fun <T> json(serializer: KSerializer<T>, value: T): RequestBody =
        JSON.encodeToString(serializer, value).toRequestBody(JSON_TYPE)

    private suspend fun <T> get(url: HttpUrl, serializer: KSerializer<T>): T = call("GET", url, null, serializer)

    /** Sends a request and decodes the JSON response. */
    private suspend fun <T> call(method: String, url: HttpUrl, body: RequestBody?, serializer: KSerializer<T>): T =
        JSON.decodeFromString(serializer, execute(method, url, body))

    /**
     * Sends a request and returns the response body; throws [ApiException]
     * on any failure. With remote access, a request the home network can't
     * carry (the appliance can't be reached, or answers that this isn't its
     * home network) goes away from home instead, and the other way round;
     * the way that worked is tried first next time.
     */
    private suspend fun execute(method: String, url: HttpUrl, body: RequestBody?): String {
        val away = pairing.away
        if (away == null || route == null || !route.tunnel.available) return send(method, url, body, client)
        val awayFirst = route.awayFirst()
        val ways = if (awayFirst) listOf(true, false) else listOf(false, true)
        var failure: ApiException? = null
        for (viaAway in ways) {
            try {
                val text = if (viaAway) {
                    val port = withContext(Dispatchers.IO) {
                        try {
                            route.tunnel.port(away)
                        } catch (e: IOException) {
                            throw ApiException.Unreachable(e)
                        }
                    }
                    send(method, url.newBuilder().host("127.0.0.1").port(port).build(), body, awayClient)
                } else {
                    send(method, url, body, client)
                }
                route.worked(viaAway)
                return text
            } catch (e: ApiException.Unreachable) {
                failure = failure ?: e
            } catch (e: ApiException.NotHome) {
                // Away, a failed TLS handshake means the relays couldn't reach the appliance.
                failure = failure ?: if (viaAway) ApiException.Unreachable(e) else e
            } catch (e: ApiException.WrongAppliance) {
                // On someone else's Wi-Fi, another device may answer at the appliance's home address.
                if (viaAway) throw e
                failure = failure ?: e
            }
        }
        throw failure!!
    }

    private suspend fun send(method: String, url: HttpUrl, body: RequestBody?, client: OkHttpClient): String =
        withContext(Dispatchers.IO) {
            val request = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer ${pairing.token}")
                .header("Accept", "application/json")
                .method(method, body ?: if (method == "PUT" || method == "POST") EMPTY_BODY else null)
                .build()
            try {
                client.newCall(request).execute().use { response ->
                    val text = response.body.string()
                    if (!response.isSuccessful) {
                        throw httpError(response.code, text, response.header("Retry-After"))
                    }
                    text
                }
            } catch (e: ApiException) {
                throw e
            } catch (e: IOException) {
                throw networkError(e)
            }
        }

    companion object {
        val JSON = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
            encodeDefaults = false
            coerceInputValues = true
        }
        private val JSON_TYPE = "application/json; charset=utf-8".toMediaType()
        private val EMPTY_BODY = ByteArray(0).toRequestBody(null)

        internal fun httpError(code: Int, body: String, retryAfter: String?): ApiException {
            val message = runCatching { JSON.decodeFromString(ErrorBody.serializer(), body).error }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?.replaceFirstChar { it.uppercase() }
                ?: "FLTR answered with HTTP $code."
            return when (code) {
                400 -> ApiException.BadRequest(message)
                401 -> ApiException.Unauthorized()
                403 -> ApiException.NotHome()
                404 -> ApiException.NotFound(message)
                409 -> ApiException.AlreadyPaired(message)
                429 -> ApiException.RateLimited(retryAfter?.trim()?.toLongOrNull())
                else -> ApiException.Server(code, message)
            }
        }

        internal fun networkError(e: IOException): ApiException {
            var cause: Throwable? = e
            while (cause != null) {
                if (cause is PinMismatchException) return ApiException.WrongAppliance(e)
                cause = cause.cause
            }
            // FLTR drops connections from outside the home network before
            // TLS, which shows up as a handshake failure or a reset.
            return if (e is SSLException) ApiException.NotHome(e) else ApiException.Unreachable(e)
        }
    }
}

/** How many blocks to ask for at once. */
const val BLOCKS_PAGE = 500

/**
 * Blocks of a time range, newest first. [truncated]: there are more, older
 * ones; [outdated]: the appliance is too old to be asked for a range.
 */
data class BlockPages(val blocks: List<BlockEntry>, val truncated: Boolean = false, val outdated: Boolean = false)
