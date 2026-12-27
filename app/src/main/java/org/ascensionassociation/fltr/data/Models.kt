package org.ascensionassociation.fltr.data

import java.time.Instant
import java.time.OffsetDateTime
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Wire types for the FLTR app API v1. Field names follow docs/API.md.
// Times are kept as strings and parsed with [parseTime]: Go writes them in
// RFC 3339 with either "Z" or a local offset (next_reset uses the appliance's zone).

@Serializable
data class FltrStatus(
    /** The appliance's fltr release, e.g. "0.2.26"; null before 0.2.26 (0.2.24 and 0.2.25 shipped 0.2.23's binary). */
    val version: String? = null,
    val mode: String = "",
    @SerialName("fail_closed") val failClosed: Boolean = true,
    val protocols: List<String> = emptyList(),
    val started: String? = null,
    val time: String? = null,
    @SerialName("uptime_seconds") val uptimeSeconds: Long = 0,
    /** How long the appliance itself has been on; FLTR 0.4.3 and later. A new release doesn't reset it. */
    @SerialName("appliance_uptime_seconds") val applianceUptimeSeconds: Long? = null,
    @SerialName("next_reset") val nextReset: String? = null,
    val rules: Map<String, Int> = emptyMap(),
    val users: Int = 0,
    /** Missing from FLTR appliances older than 0.2.9. */
    val protection: Protection? = null,
    /** Newest first. */
    val events: List<ProtectionEvent> = emptyList(),
    /** The appliance's timezone (IANA name); missing from appliances before 0.2.23. */
    val timezone: String? = null,
    /** Where [timezone] came from: [TZ_APP], "appliance" (FLTR_ARGS; "box" before FLTR 0.3.8) or [TZ_DEFAULT] (nothing set: UTC). */
    @SerialName("timezone_source") val timezoneSource: String? = null,
    /** FLTR's page answers https://my.fltr.us (FLTR 0.2.32 and later, once it has the certificate). */
    @SerialName("page_https") val pageHttps: Boolean = false,
    /** The key exchange this connection used, e.g. "X25519MLKEM768" (post-quantum). FLTR 0.2.40+. */
    @SerialName("tls_key_exchange") val tlsKeyExchange: String? = null,
) {
    companion object {
        const val TZ_APP = "app"
        const val TZ_DEFAULT = "default"
    }
}

/** PUT /timezone. */
@Serializable
data class TimeZoneBody(val timezone: String)

/** What FLTR's network protection covers now (docs/API.md, GET /status). */
@Serializable
data class Protection(
    val state: String = "",
    val since: String? = null,
    val message: String = "",
    @SerialName("devices_active") val devicesActive: Int = 0,
    /** Set while the router offers IPv6, a way around FLTR. Appliances before the IPv6 watch don't have it. */
    val ipv6: Ipv6Offer? = null,
) {
    /** True when FLTR isn't protecting the home network right now. */
    val unprotected: Boolean get() = state == STATE_WAITING || state == STATE_OFF

    companion object {
        const val STATE_STEERING = "steering"
        const val STATE_BRIDGE = "bridge"
        const val STATE_WAITING = "waiting"
        const val STATE_OFF = "off"
    }
}

/**
 * The home router offers IPv6: devices can reach the internet over it,
 * around FLTR. FLTR hears it on the network; it doesn't see the traffic.
 */
@Serializable
data class Ipv6Offer(
    val since: String? = null,
    @SerialName("last_advert") val lastAdvert: String? = null,
    val router: String? = null,
    val prefixes: List<String> = emptyList(),
    val dhcpv6: Boolean = false,
    /** Seen with an IPv6 address that reaches the internet in the last day, most recent first. */
    val devices: List<Ipv6Device> = emptyList(),
)

@Serializable
data class Ipv6Device(
    val mac: String,
    val addresses: List<String> = emptyList(),
    @SerialName("last_seen") val lastSeen: String? = null,
)

/** A change to FLTR's protection the parent should hear about. */
@Serializable
data class ProtectionEvent(
    val id: Long,
    val time: String? = null,
    val kind: String = "",
    val message: String = "",
    val from: String? = null,
    val to: String? = null,
    /** For [KIND_REQUEST]: the request it's about (GET /requests). */
    @SerialName("request_id") val requestId: String? = null,
    /**
     * For [KIND_NIGHT]: the person, how many minutes they were online
     * between [from] and [to], and on which devices. The appliance keeps one such
     * event per person per night and updates it as the night goes on.
     */
    val user: String? = null,
    val minutes: Int = 0,
    val devices: List<String> = emptyList(),
    /** For [KIND_BYPASS]: the VPN or proxy services looked up (also [user], [from] and [devices]). */
    val sites: List<String> = emptyList(),
    /**
     * For [KIND_MANY_ADDRESSES] (FLTR 0.4.11): the device ("mac ..." or
     * "ip ...") and its MAC address, how many internet addresses it tried in
     * [minutes] minutes, the worm ports among them, and whether FLTR keeps
     * it to the addresses its own lookups gave it.
     */
    val device: String? = null,
    val mac: String? = null,
    val addresses: Int = 0,
    val ports: List<Int> = emptyList(),
    val held: Boolean = false,
    /**
     * For [KIND_RISKY_CONNECTION] (FLTR 0.4.12): the risk, one of
     * [RISK_EXPLOIT], [RISK_PASSWORD] or [RISK_MADE_UP_NAME], with [device],
     * [mac] and the sites it was seen with in [sites].
     */
    val risks: List<String> = emptyList(),
    /** For [RISK_KNOWN_MALWARE] and [RISK_TESTING_TOOL] (FLTR 0.4.13): what the device's fingerprint is listed as. */
    val software: List<String> = emptyList(),
    /**
     * For [KIND_LARGE_UPLOAD] (FLTR 0.4.14): what the smart home device sent
     * to the internet in its unusual hours that day (over [minutes]: 60 per
     * hour), its usual hour, and the sites most of it went to, with [device]
     * and [mac].
     */
    val bytes: Long = 0,
    @SerialName("usual_bytes") val usualBytes: Long = 0,
    val servers: List<String> = emptyList(),
) {
    /** Bad news: protection stopped or was off for a while, or a device was busy late at night. Other events are reassurance. */
    val warning: Boolean get() = kind == KIND_WAITING || kind == KIND_OFFLINE || kind == KIND_NIGHT || kind == KIND_IPV6 || kind == KIND_PIN_LOCKED || kind == KIND_STEER_CONFLICT || kind == KIND_LARGE_NETWORK || kind == KIND_IMPOSTOR || kind == KIND_MANY_ADDRESSES || kind == KIND_RISKY_CONNECTION || kind == KIND_LARGE_UPLOAD

    /**
     * [message], for showing. Appliances before 0.4.4 worded [KIND_BYPASS]
     * as if someone were trying to get around FLTR, though it's usually a
     * phone's or app's own privacy feature: this words those calmly, as
     * newer appliances do.
     */
    val text: String get() = if (kind != KIND_BYPASS) message else message
        .replace(
            ": an app may be trying to get around FLTR. FLTR blocked them.",
            ". FLTR blocked them, as it does for everyone. Phones and apps often do this on their own, " +
                "such as a built-in privacy feature, so it's usually nothing to worry about.",
        )
        .replace(
            ". That's unusual for it: someone may be posing as it, or it may have been tampered with. FLTR blocked them.",
            ". FLTR blocked them. Smart home devices don't usually do that, so you may want to check its settings.",
        )

    /** Kinds the appliance updates as they go on (one per person per night or day): their notifications are kept up to date. */
    val grows: Boolean get() = kind == KIND_NIGHT || kind == KIND_BYPASS || kind == KIND_MANY_ADDRESSES || kind == KIND_RISKY_CONNECTION || kind == KIND_LARGE_UPLOAD

    /** A kind this app knows; a newer appliance's others show as a new kind of alert. */
    val known: Boolean get() = kind in KNOWN_KINDS

    companion object {
        /** Network protection's states (GET /status), whose changes are events too. */
        const val KIND_STEERING = "steering"
        const val KIND_BRIDGE = "bridge"
        const val KIND_WAITING = "waiting"
        const val KIND_OFFLINE = "offline"
        const val KIND_ROUTER_SIDE = "router_side"
        const val KIND_REQUEST = "request"
        const val KIND_NIGHT = "night_activity"
        /** A device looked up several VPN or proxy services in a few minutes (FLTR 0.3.11): one per person or device per day. */
        const val KIND_BYPASS = "bypass_attempt"
        /** Something using a smart home device's address says it's another device (FLTR 0.3.12): one per device per day. */
        const val KIND_IMPOSTOR = "smart_home_impostor"
        /** A device tried to reach many internet addresses (FLTR 0.4.11): one per device per day. */
        const val KIND_MANY_ADDRESSES = "many_addresses"
        /** A device's connection had a flow risk (FLTR 0.4.12): one per device, risk and day. */
        const val KIND_RISKY_CONNECTION = "risky_connection"
        /** A smart home device sent far more than its usual hour (FLTR 0.4.14): one per device per day. */
        const val KIND_LARGE_UPLOAD = "large_upload"
        const val RISK_EXPLOIT = "possible_exploit"
        const val RISK_PASSWORD = "clear_text_password"
        const val RISK_MADE_UP_NAME = "dga_domain"
        const val RISK_KNOWN_MALWARE = "known_malware"
        const val RISK_TESTING_TOOL = "testing_tool"
        /** The router offers IPv6 ([Protection.ipv6]), and [KIND_IPV6_OFF] when it stopped. */
        const val KIND_IPV6 = "ipv6"
        const val KIND_IPV6_OFF = "ipv6_off"
        /** A device's replies went around FLTR (the router's fast path); FLTR now routes it both ways. */
        const val KIND_ONE_WAY = "one_way"
        /** Someone signed in a new device as a person on FLTR's page. */
        const val KIND_SIGNIN = "signin"
        /** Too many wrong PINs for a person: signing in as them is locked for a while. */
        const val KIND_PIN_LOCKED = "pin_locked"
        /** Another device steers traffic the way FLTR does (another filtering device); FLTR leaves it alone. */
        const val KIND_STEER_CONFLICT = "steer_conflict"
        /** The home network is too large for FLTR to scan, or it steers as many devices as it can. */
        const val KIND_LARGE_NETWORK = "large_network"

        private val KNOWN_KINDS = setOf(
            KIND_STEERING, KIND_BRIDGE, KIND_WAITING, KIND_OFFLINE, KIND_ROUTER_SIDE, KIND_REQUEST, KIND_NIGHT,
            KIND_BYPASS, KIND_IMPOSTOR, KIND_MANY_ADDRESSES, KIND_RISKY_CONNECTION, KIND_LARGE_UPLOAD,
            KIND_IPV6, KIND_IPV6_OFF, KIND_ONE_WAY, KIND_SIGNIN, KIND_PIN_LOCKED, KIND_STEER_CONFLICT, KIND_LARGE_NETWORK,
        )
    }
}

@Serializable
data class FltrUser(
    val name: String,
    /** Today's allowance. */
    @SerialName("allowance_seconds") val allowanceSeconds: Long = 0,
    /** Each day's allowance ("mon" ... "sun"), when days differ (FLTR 0.4.10 and later). */
    @SerialName("allowance_days") val allowanceDays: Map<String, Long>? = null,
    @SerialName("used_seconds") val usedSeconds: Long = 0,
    /** Today's time with any activity, also what a parent left out and short quiet spells: never enforced. Appliances before 0.6.16 don't have it. */
    @SerialName("all_seconds") val allSeconds: Long? = null,
    @SerialName("extra_seconds") val extraSeconds: Long = 0,
    @SerialName("remaining_seconds") val remainingSeconds: Long = 0,
    val paused: Boolean = false,
    val managed: Boolean = false,
    val devices: List<UserDevice> = emptyList(),
    /** When their devices get no internet at all (appliance time), if set. Appliances before 0.2.23 don't have it. */
    val bedtime: Bedtime? = null,
    @SerialName("bedtime_now") val bedtimeNow: Boolean = false,
    @SerialName("bedtime_ends") val bedtimeEnds: String? = null,
    /** Has a sign-in PIN, so they can sign in a new device on FLTR's page. */
    @SerialName("has_pin") val hasPin: Boolean = false,
    /** Not a person but a device the household shares, such as the living room TV (FLTR 0.3.12 and later). */
    val shared: Boolean = false,
) {
    /** Today's total: the daily allowance plus any extra time granted. */
    val totalSeconds: Long get() = allowanceSeconds + extraSeconds

    /** Share of today's time still left, 0..1. */
    val remainingFraction: Float
        get() = if (totalSeconds <= 0) 0f else (remainingSeconds.toFloat() / totalSeconds).coerceIn(0f, 1f)

    /** True when the protocols are blocked outright: no allowance and no extra. */
    val alwaysBlocked: Boolean get() = allowanceSeconds == 0L && extraSeconds == 0L

    val settingsDevices: List<UserDevice> get() = devices.filter { it.editable }
}

/**
 * A daily time without internet, "HH:MM" to "HH:MM" (appliance time); [to]
 * before [from] spans midnight. [days] (FLTR 0.4.10) are nights of the week
 * with a bedtime of their own, or none, by the day the night starts.
 */
@Serializable
data class Bedtime(val from: String, val to: String, val days: Map<String, BedtimeDay>? = null) {
    companion object {
        /** What a bedtime starts as when a parent turns it on for someone. */
        val DEFAULT = Bedtime("21:00", "06:00")

        /** The bedtime FLTR gives on its own, such as a new shared device's: the late-night hours. */
        val SYSTEM = Bedtime("22:30", "04:30")
    }
}

/** One night's own bedtime, or [off] for none that night. */
@Serializable
data class BedtimeDay(val from: String? = null, val to: String? = null, val off: Boolean = false)

@Serializable
data class UserDevice(
    val type: String,
    val value: String,
    val source: String = SOURCE_SETTINGS,
    /** The name given to this device in the app, if any. */
    val name: String? = null,
) {
    /** Devices from the settings file can be changed by the app; rules.txt ones can't. */
    val editable: Boolean get() = source == SOURCE_SETTINGS

    fun toBody() = DeviceBody(type, value)

    companion object {
        const val SOURCE_SETTINGS = "settings"
        const val SOURCE_RULES = "rules"
        /** Signed in on FLTR's page with the person's PIN, until the daily reset. */
        const val SOURCE_SIGNIN = "signin"
    }
}

@Serializable
data class SeenDevice(
    val ip: String,
    val mac: String? = null,
    @SerialName("client_label") val clientLabel: String? = null,
    val ja4: String? = null,
    val host: String? = null,
    @SerialName("last_seen") val lastSeen: String? = null,
    val user: String? = null,
    val rule: String? = null,
    /** The name given to this device in the app (by MAC, or else IP), if any. */
    val name: String? = null,
    /**
     * The home network's router. FLTR sets it for its default gateway; the
     * app also sets it for the phone's (see [markRouter]). It isn't offered
     * to be given to a person.
     */
    val router: Boolean = false,
    /** Seen in the last 15 minutes; null from appliances before 0.2.29 (see [isActive]). */
    val active: Boolean? = null,
    /** Waiting to sign in on FLTR's page: no internet until then (sign-in, see [SignInSession]). */
    val held: Boolean = false,
    /** A parent blocked it from the internet (FLTR 0.2.33 and later). */
    val blocked: Boolean = false,
    /** The sign-in it belongs to ([SignInSession.id]), if any. */
    val session: String? = null,
    /**
     * Its MAC address is a random ("private") one. It may stay the same on
     * this network or change on every connection; FLTR can't tell which.
     */
    @SerialName("private_mac") val privateMac: Boolean = false,
    /**
     * What the device says about itself on the home network, and its MAC
     * address's maker; each null when unknown (see [DeviceIdentity]).
     */
    val manufacturer: String? = null,
    val model: String? = null,
    val hostname: String? = null,
    @SerialName("device_name") val deviceName: String? = null,
    val os: String? = null,
    @SerialName("dhcp_vendor_class") val dhcpVendorClass: String? = null,
    /** When its current stretch of activity began (FLTR 0.2.33 and later). */
    val since: String? = null,
    /**
     * Smart home gear (FLTR 0.3.12 and later): nobody's, so no limits. It
     * learns the sites it uses ([learnedSites]) until [lockFrom], then is
     * [locked] to them and [allowedSites]. [impostor]: something using its
     * address says different things about itself.
     */
    @SerialName("smart_home") val smartHome: Boolean = false,
    @SerialName("lock_from") val lockFrom: String? = null,
    val locked: Boolean = false,
    @SerialName("learned_sites") val learnedSites: List<String> = emptyList(),
    val impostor: Boolean = false,
    /** Since when FLTR keeps it to the addresses its own lookups give it, after it tried to reach many (FLTR 0.4.11). */
    @SerialName("kept_since") val keptSince: String? = null,
    /** Sites a parent allowed on this device only (FLTR 0.3.12 and later). */
    @SerialName("allowed_sites") val allowedSites: List<String> = emptyList(),
) {
    /** Active now: FLTR saw its traffic in the last 15 minutes. */
    val isActive: Boolean
        get() = active ?: parseTime(lastSeen)?.let { java.time.Duration.between(it, java.time.Instant.now()).toMinutes() < 15 } ?: false

    /** What to call it: its given name, else FLTR's best guess (see [guessedName]). */
    val title: String? get() = name?.takeIf { it.isNotBlank() } ?: guessedName

    /**
     * Came online in the last 10 minutes, after being quiet: turning a
     * device's Wi-Fi off and on shows which one it is.
     */
    fun justConnected(now: java.time.Instant = java.time.Instant.now()): Boolean =
        isActive && parseTime(since)?.let { java.time.Duration.between(it, now).toMinutes() < 10 } == true
}

/**
 * Marks the router in [devices], also by the phone's own default [gateways]
 * on the home Wi-Fi, for appliances that don't flag it themselves. The router
 * goes last: it's listed, but there's nothing to do with it.
 */
fun markRouter(devices: List<SeenDevice>, gateways: Collection<String>): List<SeenDevice> =
    devices.map { if (!it.router && it.ip in gateways) it.copy(router = true) else it }
        .sortedBy { it.router }

@Serializable
data class BlockRule(val type: String = "", val value: String = "")

@Serializable
data class BlockEntry(
    val time: String,
    val proto: String = "",
    val client: String = "",
    /** When [client] is the device's IPv6 address: its IPv4 one, if the appliance knows it. */
    @SerialName("client_v4") val clientV4: String? = null,
    @SerialName("client_port") val clientPort: Int? = null,
    val server: String = "",
    @SerialName("server_port") val serverPort: Int? = null,
    val mac: String? = null,
    @SerialName("class") val classification: String = "",
    val host: String? = null,
    val ja4: String? = null,
    @SerialName("client_label") val clientLabel: String? = null,
    val rule: BlockRule? = null,
    val user: String? = null,
    val reason: String = REASON_RULE,
    val allowance: String? = null,
    val mode: String? = null,
    /** For [REASON_BLOCKLIST]: the domain list that has [host], e.g. "HaGeZi Gambling". */
    val list: String? = null,
    /** For [REASON_BLOCKLIST]: what that list blocks, e.g. "Gambling". */
    val category: String? = null,
    /** For [REASON_BLOCKLIST]: the listed domain that matched ([host] or a parent). */
    val entry: String? = null,
    /** For [REASON_CHANGE]: what kind of setting a parent changed, e.g. "allowlist_add". */
    val change: String? = null,
    /** For [REASON_CHANGE]: how, in words, e.g. "allowed school.example on every device". */
    val detail: String? = null,
    /**
     * For a try while cut off ([REASON_BEDTIME], out of time, paused): the
     * sites the device looked up then, most first; [host] is the first
     * (FLTR 0.4.8 and later).
     */
    val sites: List<String> = emptyList(),
    /**
     * Nobody asked for it: a device checking for an encrypted DNS resolver by
     * itself. Blocked on purpose and kept in Activity, but not an alert.
     */
    val routine: Boolean = false,
    /** The name given to the device in the app, as it is now (FLTR 0.3.9 and later). */
    @SerialName("client_name") val clientName: String? = null,
) {
    /** The device's address for people: IPv4 when known, which they recognise, else [client]. */
    val clientAddress: String get() = clientV4?.takeIf { it.isNotEmpty() } ?: client

    /**
     * What to call the device, for people: its name (given in the app, or
     * else FLTR's guess from [devices]), else its IPv4 address, and its IPv6
     * address only as a last resort.
     */
    fun deviceLabel(devices: List<SeenDevice> = emptyList()): String =
        clientName?.takeIf { it.isNotBlank() }
            ?: devices.firstOrNull { d ->
                if (!mac.isNullOrEmpty() && !d.mac.isNullOrEmpty()) d.mac.equals(mac, ignoreCase = true)
                else d.ip == clientAddress || d.ip == client
            }?.title
            ?: clientAddress

    /** Not a block: a parent changed what FLTR blocks, from the phone at [client]. */
    val isChange: Boolean get() = reason == REASON_CHANGE

    /** A domain list has [host]: blocked, or let through because a parent allowed it. */
    val fromList: Boolean get() = reason == REASON_BLOCKLIST || reason == REASON_ALLOWED

    /** Locked categories (adult content, malware, VPNs ...): FLTR never lets a parent allow them, so the app doesn't offer to. */
    val canAllow: Boolean get() = reason == REASON_BLOCKLIST && category !in LOCKED_CATEGORIES

    /** Not a block: a list has [host], but a parent allowed it, so it went through. */
    val allowed: Boolean get() = reason == REASON_ALLOWED

    /**
     * What was blocked: the protocol nDPI saw, e.g. "YouTube" from
     * "TLS.YouTube", or for a domain list, the kind of site.
     */
    val app: String
        get() = if (reason == REASON_BEDTIME) "Bedtime"
        else if (fromList) category?.takeIf { it.isNotBlank() } ?: "Blocked site"
        else classification.substringAfterLast('.').ifEmpty { classification }

    companion object {
        const val REASON_RULE = "rule"
        const val REASON_ALLOWANCE = "allowance_exhausted"
        const val REASON_PAUSED = "paused"
        const val REASON_BLOCKLIST = "blocklist"
        const val REASON_ALLOWED = "allowed"
        const val REASON_CHANGE = "change"
        const val REASON_BEDTIME = "bedtime"
        /** List categories FLTR keeps blocked whatever is allowed (filter.lockedCategories on the appliance). */
        val LOCKED_CATEGORIES = setOf("Adult content", "Malware", "Phishing", "Spyware", "Filter bypass", "VPNs & proxies", "FLTR test page")
    }
}

/** Something someone asked a parent for on FLTR's page (http://my.fltr.us). */
@Serializable
data class FltrRequest(
    val id: String,
    val time: String? = null,
    val kind: String = "",
    val status: String = STATUS_PENDING,
    val ip: String = "",
    val mac: String? = null,
    val name: String? = null,
    val user: String? = null,
    val host: String? = null,
    val domain: String? = null,
    val list: String? = null,
    val category: String? = null,
    val blocked: Int = 0,
    val minutes: Int = 0,
    /** For [KIND_GUEST]: the name the guest typed. */
    val guest: String? = null,
    /** For [KIND_DEVICE]: the person the device says it belongs to. */
    @SerialName("for") val forUser: String? = null,
    val message: String? = null,
    val decided: String? = null,
    val decision: String? = null,
    val until: String? = null,
) {
    val pending: Boolean get() = status == STATUS_PENDING
    val isSite: Boolean get() = kind == KIND_SITE

    companion object {
        const val KIND_SITE = "site"
        const val KIND_TIME = "time"
        /** A device waiting to sign in asks to come online as a guest. */
        const val KIND_GUEST = "guest"
        /** A device that's nobody's says it's [forUser]'s ("Is this your device?" on FLTR's page). */
        const val KIND_DEVICE = "device"
        const val STATUS_PENDING = "pending"
        const val STATUS_ALLOWED = "allowed"
        const val STATUS_DENIED = "denied"
        const val DECISION_ALLOW_HOUR = "allow_hour"
        const val DECISION_ALLOW_TODAY = "allow_today"
        const val DECISION_ALLOW_ALWAYS = "allow_always"
        const val DECISION_ALLOW = "allow"
        const val DECISION_DENY = "deny"
    }
}

// Request bodies. FLTR rejects unknown fields, so these carry only what the
// API documents; nulls are omitted (Json.explicitNulls = false).

@Serializable
data class PutUserBody(
    @SerialName("allowance_seconds") val allowanceSeconds: Long? = null,
    /** Days with their own allowance (FLTR 0.4.10); null keeps the user's, empty removes them. */
    @SerialName("allowance_days") val allowanceDays: Map<String, Long>? = null,
    val devices: List<DeviceBody>? = null,
    /** True makes the user a shared device (FLTR 0.3.12); it stays shared once set. */
    val shared: Boolean? = null,
)

@Serializable
data class DeviceBody(val type: String, val value: String)

@Serializable
data class ExtraBody(val seconds: Long)

/** PUT /names: a device's name; an empty [name] removes it. */
@Serializable
data class NameBody(val type: String, val value: String, val name: String)

/** PUT/DELETE /blocked/{mac}: the device's MAC address, normalized, and whether it's blocked now. */
@Serializable
data class BlockedBody(val mac: String, val blocked: Boolean)

/** PUT/DELETE /smart-home/{mac} (FLTR 0.3.12). */
@Serializable
data class SmartHomeBody(val mac: String, @SerialName("smart_home") val smartHome: Boolean)

/** PUT/DELETE /devices/{mac}/allow/{domain} (FLTR 0.3.12): the device's allowed sites now. */
@Serializable
data class DeviceAllowBody(val mac: String, val domains: List<String> = emptyList())

/** POST /requests/{id}; [until] is when a let-in guest's stay ends (null: midnight). */
@Serializable
data class DecisionBody(val decision: String, val until: String? = null)

/**
 * GET/PUT /signin. No default for [enabled]: with encodeDefaults off, false
 * would be left out, and the appliance turns `{}` away.
 */
@Serializable
data class SignInSetting(val enabled: Boolean)

/**
 * GET/PUT/DELETE /pause (FLTR 0.3.13): whether the internet is paused for
 * the whole home, since [from] and until [until] (null: until resumed).
 */
@Serializable
data class HomePause(val paused: Boolean = false, val from: String? = null, val until: String? = null) {
    val untilTime: Instant? get() = parseTime(until)

    /** Paused at [now]: a pause whose end has passed is over, before FLTR is asked again. */
    fun pausedAt(now: Instant): Boolean = paused && untilTime?.isAfter(now) != false
}

/** PUT /pause's body: how long, or 0 for until resumed. */
@Serializable
data class PauseBody(val seconds: Long)

/** POST /reset's body (FLTR 0.4.1): the confirmation, always "reset". */
@Serializable
data class ResetBody(val confirm: String)

/** POST /reset's answer. */
@Serializable
data class ResetState(val resetting: Boolean = false)

/**
 * GET/PUT /ipv6: whether IPv6 is blocked on the home network. No default
 * for [blocked], so false is sent too (see [SignInSetting]).
 */
@Serializable
data class Ipv6Setting(val blocked: Boolean)

/**
 * GET/PUT /oisd (appliance 0.4.8): whether ads, trackers and malware are
 * blocked with OISD Big, the default from appliance 0.4.9, rather than OISD Small. No default for
 * [big], so false is sent too (see [SignInSetting]).
 */
@Serializable
data class OisdSetting(val big: Boolean)

/** Whether FLTR watches for devices behaving as if taken over (FLTR 0.4.11). */
@Serializable
data class ThreatAlertsSetting(val on: Boolean)

/** "That was expected", for a threat alert of [kind] (FLTR 0.4.11). */
@Serializable
data class ExpectedBody(val kind: String, val risk: String? = null, val sites: List<String>? = null)

@Serializable
data class PinBody(val pin: String)

@Serializable
data class UntilBody(val until: String)

/** A sign-in on FLTR's page (GET /sessions). */
@Serializable
data class SignInSession(
    val id: String,
    val kind: String = "",
    val user: String? = null,
    val guest: String? = null,
    val start: String? = null,
    val end: String? = null,
    /** For a guest: the latest [end] may be set to. */
    val latest: String? = null,
    val devices: List<SessionDevice> = emptyList(),
) {
    companion object {
        const val KIND_PERSON = "person"
        const val KIND_GUEST = "guest"
        const val KIND_PARENT = "parent"
    }
}

@Serializable
data class SessionDevice(val mac: String, val ip: String? = null, val name: String? = null)

@Serializable
data class ErrorBody(val error: String = "")

fun parseTime(value: String?): Instant? =
    value?.let { runCatching { OffsetDateTime.parse(it).toInstant() }.getOrNull() }

/** What FLTR meters and blocks, and what it could (docs/API.md, GET /protocols). */
@Serializable
data class ProtocolList(
    /** In effect: nDPI protocol names, or "category:NAME". */
    val protocols: List<String> = emptyList(),
    /** The appliance's own list (-protocols), used until the app sets one. */
    val default: List<String> = emptyList(),
    /** True when [protocols] was set by an app. */
    val custom: Boolean = false,
    val categories: List<ProtocolCategory> = emptyList(),
)

@Serializable
data class ProtocolCategory(val name: String, val protocols: List<String> = emptyList())

/** PUT /protocols; a null list goes back to the appliance's default. */
@Serializable
data class ProtocolsBody(val protocols: List<String>?)

/** Sites allowed for every device although a domain list blocks them (GET /allowlist). */
@Serializable
data class Allowlist(val domains: List<String> = emptyList())

/**
 * Whether an ordinary device at home can open a site, and if not, why
 * (GET /check/{domain}, FLTR 0.6.20). [host] is [domain], or its www. name
 * when only that is on a list. [locked]: no parent can allow it.
 * [addressBlocked]: its servers are in a blocked range, such as a blocked
 * country's. [noAddress]: no list has it, but the DNS service gives no
 * address. [unknown]: that service didn't answer. [loading]: FLTR's lists
 * are still downloading after a start.
 */
@Serializable
data class SiteCheck(
    val domain: String,
    val host: String = domain,
    val blocked: Boolean = false,
    val allowed: Boolean = false,
    val list: String? = null,
    val category: String? = null,
    val entry: String? = null,
    val locked: Boolean = false,
    @SerialName("address_blocked") val addressBlocked: Boolean = false,
    @SerialName("safe_search") val safeSearch: Boolean = false,
    @SerialName("no_address") val noAddress: Boolean = false,
    val unknown: Boolean = false,
    val loading: Boolean = false,
    val app: String? = null,
    /** Every site counts toward screen time, unless a parent left its [app] out. */
    @SerialName("screen_time") val screenTime: Boolean = true,
) {
    /** Allowing it on every device would unblock it. */
    val canAllow: Boolean get() = blocked && !locked && !addressBlocked
}

/** An hour's summary for one device or person (docs/API.md, GET /history, type "hour"). */
@Serializable
data class HistoryHour(
    val type: String = "",
    val time: String = "",
    val user: String? = null,
    /** "mac ..." or "ip ..."; null on a person's own entry (their managed time and app time). */
    val device: String? = null,
    /** Everything the device moved to and from the internet in the hour. */
    val bytes: Long = 0,
    /** How long each app (nDPI protocol name) was in use in the hour, from FLTR 0.3.3. */
    @SerialName("app_seconds") val appSeconds: Map<String, Long> = emptyMap(),
    /** The sites the device looked up most in the hour, from FLTR 0.3.11 ("other" for the rest). */
    @SerialName("top_lookups") val topLookups: List<DomainCount> = emptyList(),
    /** Time per website no app accounts for (the TLS, QUIC and HTTP of [appSeconds]), from FLTR 0.3.10. */
    @SerialName("site_seconds") val siteSeconds: Map<String, Long> = emptyMap(),
)

/** How many times a site was looked up in an hour. */
@Serializable
data class DomainCount(val domain: String, val count: Long)

/** GET /metrics (FLTR 0.3.3): what's blocked, and the internet's speed. */
@Serializable
data class FltrMetrics(
    /** Domains blocked by kind of site; null until network protection's lists load. */
    @SerialName("blocked_domains") val blockedDomains: Map<String, Int>? = null,
    @SerialName("blocked_domains_total") val blockedDomainsTotal: Int = 0,
    @SerialName("speed_test") val speedTest: SpeedTestState = SpeedTestState(),
)

@Serializable
data class SpeedTestState(
    val available: Boolean = false,
    val running: Boolean = false,
    val last: SpeedTestResult? = null,
    /** Why a newer test than [last] failed. */
    val error: String? = null,
)

@Serializable
data class SpeedTestResult(
    val time: String = "",
    @SerialName("download_mbps") val downloadMbps: Double = 0.0,
    @SerialName("upload_mbps") val uploadMbps: Double = 0.0,
    @SerialName("latency_ms") val latencyMs: Double = 0.0,
    /** The test server: its name, e.g. "Denver, USA (Sharktech)" (a location code like "DEN" before FLTR 0.3.8). */
    val server: String? = null,
)

/** GET /remote (FLTR 0.5.0): remote access, through FLTR's relays. */
@Serializable
data class RemoteStatus(
    val available: Boolean = false,
    @SerialName("peer_id") val peerId: String? = null,
    val on: Boolean = false,
    val reserved: Int = 0,
    @SerialName("relay_count") val relayCount: Int = 0,
    val phones: List<RemotePhone> = emptyList(),
    /** This request came away from home. */
    val away: Boolean = false,
)

@Serializable
data class RemotePhone(
    @SerialName("peer_id") val peerId: String,
    val name: String? = null,
    val added: String? = null,
    val connected: Boolean = false,
)

@Serializable
data class RemotePhoneBody(val name: String)

/** An admin phone paired with the appliance (GET /phones, FLTR 0.6.0). */
@Serializable
data class AdminPhone(
    val id: String,
    val name: String? = null,
    val added: String? = null,
    @SerialName("last_seen") val lastSeen: String? = null,
    /** Its MAC address on the home network (FLTR 0.6.1), to call it by its name in the Devices tab. */
    val mac: String? = null,
    /** The phone asking. */
    val `this`: Boolean = false,
    /** Has remote access on. */
    val remote: Boolean = false,
)

/** POST /phones: the token this phone uses from now on. */
@Serializable
data class PairedPhone(val id: String, val name: String? = null, val token: String)

/** POST /phones/invite: a code that pairs one more phone, once, until [expires]. */
@Serializable
data class PhoneInvite(val token: String, val expires: String? = null)

/** A person's phone with Roam Companion (GET /companions, FLTR 0.6.18). */
@Serializable
data class LinkedPhone(
    val id: String,
    val user: String,
    val name: String? = null,
    val linked: String? = null,
    @SerialName("last_seen") val lastSeen: String? = null,
    /** Its address on the home network, to find it among the devices; null until known, and before FLTR 0.6.19. */
    val mac: String? = null,
    @SerialName("app_version") val appVersion: String? = null,
    /** Whether its lock and filter were on at its last check-in; null until it says. */
    val protected: Boolean? = null,
    /** Whether Android lets Roam Companion lock it, which a release ends; null until it says, and before FLTR 0.6.20. */
    @SerialName("can_lock") val canLock: Boolean? = null,
    /** A parent released it, and it hasn't confirmed yet. */
    val releasing: Boolean = false,
) {
    val title: String get() = name?.ifBlank { null } ?: "A phone"
}

@Serializable
data class PhoneNameBody(val name: String)
