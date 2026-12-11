package com.myquest.data.adb

import android.content.Context
import android.os.Build
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.math.BigInteger
import java.net.InetSocketAddress
import java.net.Socket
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

    suspend fun enableUsbDebugging(
        host: String,
        pairingPort: Int,
        pairingCode: String,
        knownConnectPort: Int?,
        onProgress: suspend (String) -> Unit,
    ): Boolean = withContext(Dispatchers.IO) {
        val (key, certificate) = identity()
        Manager(key, certificate).use { manager ->
            report(onProgress, "Pairing with the headset over Wi-Fi")
            val paired = try {
                manager.pair(host, pairingPort, pairingCode)
            } catch (error: Exception) {
                throw IOException("Could not pair with the headset over Wi-Fi. Check that this phone is on the same network.", error)
            }
            if (!paired) throw IOException("The headset refused the pairing code")

            report(onProgress, "Finding the headset's debugging port")
            connect(manager, host, knownConnectPort, pairingPort)
                ?: throw IOException("Paired, but could not find the headset's debugging port")

            report(onProgress, "Turning on USB debugging")
            shell(manager, "settings put global adb_enabled 1")
            shell(manager, "settings get global adb_enabled").trim() == "1"
        }
    }

    private suspend fun report(onProgress: suspend (String) -> Unit, message: String) {
        withContext(Dispatchers.Main) { onProgress(message) }
    }

    private suspend fun connect(manager: Manager, host: String, knownPort: Int?, pairingPort: Int): Int? {
        if (knownPort != null && knownPort > 0 && tryConnect(manager, host, knownPort)) return knownPort
        for (range in PORT_RANGES) {
            for (chunk in range.chunked(SCAN_PARALLELISM)) {
                val open = coroutineScope {
                    chunk.map { port -> async(Dispatchers.IO) { port.takeIf { isOpen(host, it) } } }.awaitAll()
                }.filterNotNull()
                for (port in open) {
                    if (port != pairingPort && tryConnect(manager, host, port)) return port
                }
            }
        }
        return null
    }

    private fun isOpen(host: String, port: Int): Boolean = try {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(host, port), SCAN_TIMEOUT_MS)
            true
        }
    } catch (error: IOException) {
        false
    }

    private fun tryConnect(manager: Manager, host: String, port: Int): Boolean = try {
        manager.connect(host, port)
    } catch (error: Exception) {
        false
    }

    private fun shell(manager: Manager, command: String): String {
        val output = ByteArrayOutputStream()
        manager.openStream("shell:$command").use { stream ->
            val input = stream.openInputStream()
            val buffer = ByteArray(4096)
            while (true) {
                val read = try {
                    input.read(buffer)
                } catch (error: IOException) {
                    -1
                }
                if (read <= 0) break
                output.write(buffer, 0, read)
            }
        }
        return output.toString(Charsets.UTF_8.name())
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
        const val SCAN_PARALLELISM = 256
        const val ONE_DAY_MS = 86_400_000L
        const val CERTIFICATE_LIFETIME_MS = 3_650L * ONE_DAY_MS
        val PORT_RANGES = listOf(30_000..49_999, 1_024..29_999, 50_000..65_535)
    }
}
