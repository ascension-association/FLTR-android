package org.ascensionassociation.fltr.data

import android.content.Context
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.concurrent.TimeUnit

/**
 * Runs fltr-away, FLTR-appliance's helper that the app ships as
 * libfltraway.so (plain Go, for arm64 phones), to reach the appliance away
 * from home (FLTR 0.5.0). It listens on a loopback port and carries each
 * connection to the appliance's app API over libp2p, through FLTR's relays
 * or directly, so [FltrApi] runs its usual pinned TLS over it.
 *
 * The helper gets the phone's key on its standard input, never on disk, and
 * exits when that closes (the app's process died) or after a few idle
 * minutes; [port] starts it again when needed.
 */
class AwayTunnel(context: Context) : AwayWay {
    private val exe = File(context.applicationInfo.nativeLibraryDir, "libfltraway.so")

    /** False on phones the helper isn't built for (not arm64). */
    override val available: Boolean get() = exe.isFile

    private var process: Process? = null
    private var input: OutputStream? = null
    private var running: AwayAccess? = null
    private var port = 0

    override fun newKey(): Pair<String, String> {
        val p = ProcessBuilder(exe.path, "newkey").redirectErrorStream(true).start()
        val lines = p.inputStream.bufferedReader().readLines()
        if (!p.waitFor(10, TimeUnit.SECONDS) || p.exitValue() != 0 || lines.size < 2) {
            throw IOException("fltr-away newkey: ${lines.joinToString(" ")}")
        }
        return lines[0].trim() to lines[1].trim()
    }

    /** The loopback port that reaches the appliance [away] names, starting the helper if needed. */
    @Synchronized
    override fun port(away: AwayAccess): Int {
        val p = process
        if (p != null && p.isAlive && running == away) return port
        stopLocked()
        val started = ProcessBuilder(exe.path, "serve", "-appliance", away.appliancePeer).start()
        try {
            started.outputStream.apply {
                write((away.key + "\n").toByteArray())
                flush()
            }
            // Its errors (a relay it couldn't reach) are for debugging only.
            Thread { started.errorStream.bufferedReader().forEachLine { android.util.Log.i(TAG, it) } }
                .apply { isDaemon = true }.start()
            val line = started.inputStream.bufferedReader().readLine()
                ?: throw IOException("fltr-away exited")
            val listening = line.removePrefix("listening 127.0.0.1:").trim().toIntOrNull()
                ?: throw IOException("fltr-away said $line")
            process = started
            input = started.outputStream
            running = away
            port = listening
            return listening
        } catch (e: IOException) {
            started.destroy()
            throw e
        }
    }

    /** Stops the helper (remote access turned off, or another appliance). */
    @Synchronized
    override fun stop() = stopLocked()

    private fun stopLocked() {
        runCatching { input?.close() }
        process?.let { p -> if (!p.waitFor(2, TimeUnit.SECONDS)) p.destroy() }
        process = null
        input = null
        running = null
        port = 0
    }

    private companion object {
        const val TAG = "fltr-away"
    }
}

/** A loopback port that reaches the appliance away from home: [AwayTunnel], or a stand-in in tests. */
interface AwayWay {
    /** False on phones the helper isn't built for. */
    val available: Boolean

    /** The loopback port that reaches the appliance [away] names; throws IOException when it can't start. */
    fun port(away: AwayAccess): Int

    fun stop()

    /** A new key for this phone: (key in base64, peer ID). */
    fun newKey(): Pair<String, String>
}

/**
 * Which way [FltrApi] tries first when the phone has remote access: away
 * when the phone isn't on Wi-Fi, or when away worked last; otherwise the
 * home network.
 */
class AwayRoute(val tunnel: AwayWay, private val onLocalNetwork: () -> Boolean) {
    @Volatile private var awayWorked = false

    fun awayFirst(): Boolean = !onLocalNetwork() || awayWorked

    fun worked(away: Boolean) {
        awayWorked = away
    }

    /** True when the last request went away from home. */
    val away: Boolean get() = awayWorked
}
