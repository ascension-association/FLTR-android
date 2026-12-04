package org.ascensionassociation.fltr.data

/**
 * Making sense of a device from what FLTR learns about it (its own name,
 * model, host name, maker and OS), so a parent sees "Ben's iPhone" or
 * "Roku Ultra" instead of an IP and MAC address.
 */

/** What kind of device it is, as far as can be told. */
enum class DeviceKind(val label: String) {
    Phone("Phone"),
    Tablet("Tablet"),
    Computer("Computer"),
    Tv("TV or streaming"),
    Console("Game console"),
    Speaker("Smart speaker"),
    Watch("Watch"),
    Printer("Printer"),
    Camera("Camera"),
    SmartHome("Smart home"),
    Unknown("Device"),
}

private val kindWords: List<Pair<DeviceKind, List<String>>> = listOf(
    DeviceKind.Console to listOf("xbox", "playstation", "ps4", "ps5", "nintendo", "switch", "steamdeck", "steam deck"),
    DeviceKind.Tablet to listOf("ipad", "tablet", "kindle", "galaxy tab", "sm-t", "sm-x", "fire hd", "lenovo tab"),
    DeviceKind.Phone to listOf("iphone", "pixel", "galaxy", "sm-g", "sm-s", "sm-a", "oneplus", "motorola", "moto ", "phone"),
    DeviceKind.Watch to listOf("watch"),
    DeviceKind.Tv to listOf(
        "roku", "chromecast", "fire tv", "firetv", "fire-tv", "aft", "apple tv", "appletv", "shield", "bravia",
        "webos", "tizen", "vizio", "tv", "android-tv", "google tv",
    ),
    DeviceKind.Speaker to listOf("echo", "alexa", "homepod", "sonos", "google home", "nest audio", "nest mini", "nest hub"),
    DeviceKind.Printer to listOf("printer", "epson", "brother", "canon", "officejet", "laserjet", "deskjet", "hp "),
    DeviceKind.Camera to listOf("camera", "cam", "ring", "wyze", "arlo", "blink", "doorbell"),
    DeviceKind.SmartHome to listOf("nest", "hue", "thermostat", "plug", "tuya", "espressif", "shelly", "smartthings", "ecobee", "lifx", "tplink", "kasa"),
    DeviceKind.Computer to listOf("macbook", "imac", "mac mini", "macmini", "desktop", "laptop", "msft", "thinkpad", "chromebook", "surface"),
)

/** Its kind: from what it calls itself, then its maker and OS. */
val SeenDevice.kind: DeviceKind
    get() {
        val text = listOfNotNull(deviceName, model, hostname, dhcpVendorClass, clientLabel)
            .joinToString(" ").lowercase()
        for ((kind, words) in kindWords) {
            if (words.any { word -> containsWord(text, word) }) return kind
        }
        val maker = manufacturer.orEmpty().lowercase()
        return when {
            os == "Windows" -> DeviceKind.Computer
            os == "Android" -> DeviceKind.Phone
            "intel" in maker || "dell" in maker || "lenovo" in maker || "hewlett" in maker || "asustek" in maker -> DeviceKind.Computer
            "roku" in maker || "vizio" in maker -> DeviceKind.Tv
            "sonos" in maker -> DeviceKind.Speaker
            "espressif" in maker || "tuya" in maker -> DeviceKind.SmartHome
            "nintendo" in maker || "sony interactive" in maker -> DeviceKind.Console
            else -> DeviceKind.Unknown
        }
    }

/**
 * A word in text: "tv" in "living room tv" but not in "atv-box"; words of
 * several letters ("iphone") match inside others ("bens-iphone").
 */
private fun containsWord(text: String, word: String): Boolean {
    if (word.length > 3) return word in text
    return Regex("(^|[^a-z])" + Regex.escape(word.trim()) + "($|[^a-z])").containsMatchIn(text)
}

/**
 * FLTR's best guess at a name: what the device calls itself, its model, a
 * readable host name, or else its maker and kind ("Intel computer").
 */
val SeenDevice.guessedName: String?
    get() = deviceName?.takeIf { it.isNotBlank() }
        ?: model?.takeIf { it.isNotBlank() && !it.looksLikeCode() }
        ?: hostname?.let(::readableHostname)
        ?: manufacturer?.takeIf { it.isNotBlank() }?.let { maker ->
            val brand = shortMaker(maker)
            if (kind == DeviceKind.Unknown) "$brand device" else "$brand ${kind.label.lowercase()}"
        }
        ?: model?.takeIf { it.isNotBlank() }
        ?: clientLabel

/** "Bens-iPhone" is "Bens iPhone"; random host names ("android-1a2b3c4d") aren't worth showing. */
fun readableHostname(host: String): String? {
    val h = host.substringBefore('.').trim()
    if (h.isEmpty() || h.looksLikeCode()) return null
    if (Regex("(?i)^(android|localhost|unknown|esp|espressif)[-_]?[0-9a-f]*$").matches(h)) return null
    return h.replace('-', ' ').replace('_', ' ')
}

/** Mostly digits or hex, like "MacBookPro18,3" isn't, but "a1b2c3d4e5" is. */
private fun String.looksLikeCode(): Boolean {
    val letters = count { it.isLetter() }
    return length >= 6 && (letters * 2 < length || Regex("^[0-9a-fA-F]+$").matches(this))
}

/** "Intel Corporate" is "Intel", "Apple, Inc." is "Apple". */
fun shortMaker(maker: String): String =
    maker.split(',', '(').first().trim()
        .replace(Regex("(?i)\\s+(corporate|corporation|corp\\.?|inc\\.?|co\\.?,? ?ltd\\.?|ltd\\.?|limited|gmbh|technologies|technology|electronics)$"), "")
        .trim()
        .ifEmpty { maker }

/** "Computer · Intel · Windows": what kind it is, by whom, running what. */
val SeenDevice.description: String
    get() = listOfNotNull(
        kind.takeIf { it != DeviceKind.Unknown }?.label,
        manufacturer?.let(::shortMaker),
        os?.takeIf { it != "Apple" || kind == DeviceKind.Unknown },
    ).distinct().joinToString(" · ")

/**
 * Whose it probably is, from its own name: "Bens-iPhone" or "Ben's iPad"
 * for Ben. Only for a device that's nobody's yet, and only a clear match.
 */
fun SeenDevice.suggestedOwner(users: List<FltrUser>): FltrUser? {
    if (user != null || router) return null
    val words = listOfNotNull(deviceName, hostname)
        .joinToString(" ")
        .lowercase()
        .replace("'s", "s")
        .replace("’s", "s")
        .split(Regex("[^\\p{L}]+"))
        .filter { it.isNotEmpty() }
    val matches = users.filter { u ->
        val n = u.name.lowercase()
        n.length >= 3 && words.any { it == n || it == n + "s" }
    }
    return matches.singleOrNull()
}
