package com.myquest.data.adb

import android.content.Context
import android.os.Build
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import java.io.DataInputStream
import java.io.File
import java.io.IOException
import java.math.BigInteger
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Date
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder

class WirelessAdb(private val context: Context) {

    private class Manager(
        private val key: PrivateKey,
        private val certificate: Certificate,
    ) : AbsAdbConnectionManager() {

        init {
            api = Build.VERSION.SDK_INT
            setTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        }

        override fun getPrivateKey(): PrivateKey = key

        override fun getCertificate(): Certificate = certificate

        override fun getDeviceName(): String = "MyQuest"
    }

    suspend fun findConnectPort(
        host: String,
        pairingPort: Int,
        preferredPort: Int? = null,
    ): Int? = withContext(Dispatchers.IO) {
        if (preferredPort != null && preferredPort > 0 && preferredPort != pairingPort && speaksAdb(host, preferredPort)) {
            return@withContext preferredPort
        }
        var fallback: Int? = null
        var candidates = 0
        for (range in PORT_RANGES) {
            for (chunk in range.chunked(SCAN_PARALLELISM)) {
                for (port in openPorts(host, chunk)) {
                    if (port == pairingPort) continue
                    if (speaksAdb(host, port)) return@withContext port
                    candidates++
                    fallback = port
                }
            }
        }
        fallback.takeIf { candidates == 1 }
    }

    suspend fun pairAndConnect(
        host: String,
        pairingPort: Int,
        pairingCode: String,
        knownConnectPort: Int?,
        refreshConnectPort: (suspend () -> Int?)? = null,
        onProgress: suspend (String) -> Unit,
    ): AdbSession = withContext(Dispatchers.IO) {
        val (key, certificate) = identity()
        val manager = Manager(key, certificate)
        try {
            report(onProgress, "Pairing with the headset over Wi-Fi")
            val paired = try {
                manager.pair(host, pairingPort, pairingCode)
            } catch (error: Exception) {
                throw IOException("Could not pair with the headset over Wi-Fi. This phone has to be on the same network as the headset.", error)
            }
            if (!paired) throw IOException("The headset refused the pairing code. Try again.")

            val directPort = knownConnectPort?.takeIf { it > 0 && it != pairingPort }
                ?: refreshConnectPort?.invoke()?.takeIf { it > 0 && it != pairingPort }
            val port = connect(manager, host, directPort, pairingPort, onProgress)
                ?: throw IOException("Paired, but could not find the headset's debugging port. Try again.")
            AdbSession(manager, host, port)
        } catch (error: Throwable) {
            runCatching { manager.close() }
            throw error
        }
    }

    suspend fun reconnect(host: String, port: Int): AdbSession? = withContext(Dispatchers.IO) {
        val (key, certificate) = identity()
        val manager = Manager(key, certificate)
        if (tryConnect(manager, host, port)) {
            AdbSession(manager, host, port)
        } else {
            runCatching { manager.close() }
            null
        }
    }

    suspend fun enableUsbDebugging(
        host: String,
        pairingPort: Int,
        pairingCode: String,
        knownConnectPort: Int?,
        refreshConnectPort: (suspend () -> Int?)? = null,
        onConnectedPort: ((Int) -> Unit)? = null,
        onProgress: suspend (String) -> Unit,
    ): Boolean = pairAndConnect(host, pairingPort, pairingCode, knownConnectPort, refreshConnectPort, onProgress).use { session ->
        onConnectedPort?.invoke(session.port)
        withContext(Dispatchers.IO) {
            report(onProgress, "Turning on USB debugging")
            session.shell("settings put global adb_enabled 1")
            session.shell("settings get global adb_enabled").trim() == "1"
        }
    }

    private suspend fun report(onProgress: suspend (String) -> Unit, message: String) {
        withContext(Dispatchers.Main) { onProgress(message) }
    }

    private suspend fun connect(
        manager: Manager,
        host: String,
        knownPort: Int?,
        pairingPort: Int,
        onProgress: suspend (String) -> Unit,
    ): Int? {
        if (knownPort != null && knownPort > 0) {
            report(onProgress, "Connecting to the headset")
            if (tryConnect(manager, host, knownPort)) return knownPort
        }
        report(onProgress, "Finding the headset's debugging port")
        for (range in PORT_RANGES) {
            for (chunk in range.chunked(SCAN_PARALLELISM)) {
                for (port in openPorts(host, chunk)) {
                    if (port != pairingPort && port != knownPort && tryConnect(manager, host, port)) return port
                }
            }
        }
        return null
    }

    private suspend fun openPorts(host: String, ports: List<Int>): List<Int> = coroutineScope {
        ports.map { port -> async(Dispatchers.IO) { port.takeIf { isOpen(host, it) } } }.awaitAll()
    }.filterNotNull()

    private fun isOpen(host: String, port: Int): Boolean = try {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(host, port), SCAN_TIMEOUT_MS)
            true
        }
    } catch (error: IOException) {
        false
    }

    private fun speaksAdb(host: String, port: Int): Boolean = try {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(host, port), PROBE_TIMEOUT_MS)
            socket.soTimeout = PROBE_TIMEOUT_MS
            socket.getOutputStream().apply {
                write(connectMessage())
                flush()
            }
            val header = ByteArray(ADB_HEADER_LENGTH)
            DataInputStream(socket.getInputStream()).readFully(header)
            val words = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
            val command = words.getInt(0)
            val magic = words.getInt(20)
            (command xor magic) == -1 && command in ADB_GREETINGS
        }
    } catch (error: IOException) {
        false
    }

    private fun connectMessage(): ByteArray {
        val banner = "host::\u0000".toByteArray(Charsets.US_ASCII)
        return ByteBuffer.allocate(ADB_HEADER_LENGTH + banner.size)
            .order(ByteOrder.LITTLE_ENDIAN)
            .putInt(ADB_CONNECT)
            .putInt(ADB_VERSION)
            .putInt(ADB_MAX_PAYLOAD)
            .putInt(banner.size)
            .putInt(banner.sumOf { it.toInt() and 0xff })
            .putInt(ADB_CONNECT.inv())
            .put(banner)
            .array()
    }

    private fun tryConnect(manager: AbsAdbConnectionManager, host: String, port: Int): Boolean = try {
        manager.connect(host, port)
    } catch (error: Exception) {
        false
    }

    private fun identity(): Pair<PrivateKey, Certificate> {
        val keyFile = File(context.filesDir, KEY_FILE)
        val certificateFile = File(context.filesDir, CERTIFICATE_FILE)
        if (keyFile.exists() && certificateFile.exists()) {
            try {
                val key = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(keyFile.readBytes()))
                val certificate = certificateFile.inputStream().use {
                    CertificateFactory.getInstance("X.509").generateCertificate(it)
                }
                return key to certificate
            } catch (error: Exception) {
                keyFile.delete()
                certificateFile.delete()
            }
        }
        val generator = KeyPairGenerator.getInstance("RSA")
        generator.initialize(2048)
        val pair = generator.generateKeyPair()
        val name = X500Name("CN=MyQuest")
        val now = System.currentTimeMillis()
        val builder = JcaX509v3CertificateBuilder(
            name,
            BigInteger.valueOf(now),
            Date(now - ONE_DAY_MS),
            Date(now + CERTIFICATE_LIFETIME_MS),
            name,
            pair.public,
        )
        val signer = JcaContentSignerBuilder("SHA256withRSA").build(pair.private)
        val certificate = JcaX509CertificateConverter().getCertificate(builder.build(signer))
        keyFile.writeBytes(pair.private.encoded)
        certificateFile.writeBytes(certificate.encoded)
        return pair.private to certificate
    }

    private companion object {
        const val KEY_FILE = "wireless_adb_key.pk8"
        const val CERTIFICATE_FILE = "wireless_adb_cert.der"
        const val CONNECT_TIMEOUT_SECONDS = 10L
        const val SCAN_TIMEOUT_MS = 300
        const val PROBE_TIMEOUT_MS = 1_500
        const val SCAN_PARALLELISM = 256
        const val ADB_HEADER_LENGTH = 24
        const val ADB_CONNECT = 0x4e584e43
        const val ADB_AUTH = 0x48545541
        const val ADB_TLS = 0x534c5453
        const val ADB_VERSION = 0x01000000
        const val ADB_MAX_PAYLOAD = 4096
        val ADB_GREETINGS = setOf(ADB_CONNECT, ADB_AUTH, ADB_TLS)
        const val ONE_DAY_MS = 86_400_000L
        const val CERTIFICATE_LIFETIME_MS = 3_650L * ONE_DAY_MS
        val PORT_RANGES = listOf(30_000..49_999, 1_024..29_999, 50_000..65_535)
    }
}
