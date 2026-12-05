package org.ascensionassociation.fltr.data

import java.net.InetAddress
import java.net.Socket
import java.security.MessageDigest
import java.security.PublicKey
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.X509TrustManager
import okhttp3.OkHttpClient

/**
 * FLTR's API certificate is self-signed and not tied to a host name, so it is
 * trusted by public-key pin alone (docs/API.md, "TLS: trust by pin"):
 *
 * 1. accept the server only if SHA-256(SubjectPublicKeyInfo) equals the pin;
 * 2. skip host name verification, which the pin makes redundant and which
 *    would break whenever the box's address changes.
 */
object PinnedTls {

    /** `sha256/<base64>` of the key's DER-encoded SubjectPublicKeyInfo. */
    fun spkiPin(key: PublicKey): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(key.encoded)
        return "sha256/" + java.util.Base64.getEncoder().encodeToString(digest)
    }

    /**
     * The server name that asks an appliance for its P-384 certificate
     * (FLTR-appliance docs/API.md, "TLS: trust by pin"). Send it only with
     * that certificate's pin: appliances without one ignore it.
     */
    const val P384_SERVER_NAME = "p384.fltr.internal"

    /** A client trusting only [pin]; [p384] sends [P384_SERVER_NAME]. */
    fun client(pin: String, p384: Boolean = false, base: OkHttpClient = OkHttpClient()): OkHttpClient {
        val trustManager = PinnedTrustManager(pin)
        val context = SSLContext.getInstance("TLS").apply {
            init(null, arrayOf(trustManager), SecureRandom())
        }
        val factory = if (p384) ServerNameSocketFactory(context.socketFactory, P384_SERVER_NAME) else context.socketFactory
        return base.newBuilder()
            .sslSocketFactory(factory, trustManager)
            // Safe only because PinnedTrustManager rejects every other key.
            .hostnameVerifier { _, _ -> true }
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }
}

/**
 * Sets the TLS server name (SNI) of every socket [delegate] makes. OkHttp
 * sends none for an IP address, which is how the appliance is reached.
 */
private class ServerNameSocketFactory(private val delegate: SSLSocketFactory, name: String) : SSLSocketFactory() {
    private val serverNames = listOf(SNIHostName(name))

    private fun named(socket: Socket): Socket {
        if (socket is SSLSocket) {
            socket.sslParameters = socket.sslParameters.apply { serverNames = this@ServerNameSocketFactory.serverNames }
        }
        return socket
    }

    override fun getDefaultCipherSuites(): Array<String> = delegate.defaultCipherSuites
    override fun getSupportedCipherSuites(): Array<String> = delegate.supportedCipherSuites
    override fun createSocket(s: Socket?, host: String?, port: Int, autoClose: Boolean): Socket =
        named(delegate.createSocket(s, host, port, autoClose))
    override fun createSocket(): Socket = named(delegate.createSocket())
    override fun createSocket(host: String?, port: Int): Socket = named(delegate.createSocket(host, port))
    override fun createSocket(host: String?, port: Int, localHost: InetAddress?, localPort: Int): Socket =
        named(delegate.createSocket(host, port, localHost, localPort))
    override fun createSocket(host: InetAddress?, port: Int): Socket = named(delegate.createSocket(host, port))
    override fun createSocket(address: InetAddress?, port: Int, localAddress: InetAddress?, localPort: Int): Socket =
        named(delegate.createSocket(address, port, localAddress, localPort))
}

/** Thrown when the server presents a key other than the paired one. */
class PinMismatchException : CertificateException("The server's certificate doesn't match the paired FLTR appliance.")

class PinnedTrustManager(private val pin: String) : X509TrustManager {

    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
        val leaf = chain?.firstOrNull() ?: throw CertificateException("The server sent no certificate.")
        val actual = PinnedTls.spkiPin(leaf.publicKey)
        if (!MessageDigest.isEqual(actual.toByteArray(), pin.toByteArray())) {
            throw PinMismatchException()
        }
    }

    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
        throw CertificateException("Client certificates are not used.")
    }

    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
}
