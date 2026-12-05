package org.ascensionassociation.fltr.data

import java.net.InetAddress
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.ExtendedSSLSession
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLSocket
import kotlin.concurrent.thread
import okhttp3.Request
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.Assert.assertEquals
import org.junit.Test

class PinnedTlsTest {

    /** Connects to a TLS server on 127.0.0.1 and returns the server name it was asked for. */
    private fun requestedName(p384: Boolean): String? {
        val held = HeldCertificate.Builder().ecdsa256().build()
        val server = HandshakeCertificates.Builder().heldCertificate(held).build()
            .sslContext().serverSocketFactory.createServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        val name = AtomicReference<String?>(null)
        val t = thread {
            (server.accept() as SSLSocket).use { s ->
                s.startHandshake()
                val names = (s.session as ExtendedSSLSession).requestedServerNames
                name.set(names.filterIsInstance<SNIHostName>().firstOrNull()?.asciiName)
                s.outputStream.write("HTTP/1.1 200 OK\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                s.outputStream.flush()
            }
        }
        val pin = PinnedTls.spkiPin(held.certificate.publicKey)
        PinnedTls.client(pin, p384).newCall(Request.Builder().url("https://127.0.0.1:${server.localPort}/").build())
            .execute().use { assertEquals(200, it.code) }
        t.join()
        server.close()
        return name.get()
    }

    @Test
    fun asksForTheP384CertificateByName() {
        assertEquals(PinnedTls.P384_SERVER_NAME, requestedName(p384 = true))
    }

    @Test
    fun sendsNoNameOtherwise() {
        assertEquals(null, requestedName(p384 = false))
    }
}
