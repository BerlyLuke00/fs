package io.github.jqssun.airplay.net

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.util.Base64
import android.util.Log
import java.security.KeyStore
import java.security.cert.CertificateException
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/**
 * Android 5 ships 2015 root certificates and rejects many of today's https sites (e.g. every
 * Let's Encrypt one). Certificates are still fully verified: against the system store first,
 * then against Mozilla's current root list bundled in assets.
 */
object ModernRoots {
    private const val TAG = "ModernRoots"

    fun install(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) return
        val app = context.applicationContext
        runCatching {
            val tm = CombinedTrustManager(_manager(null)) { _manager(_load(app)) }
            val ssl = SSLContext.getInstance("TLS").apply { init(null, arrayOf(tm), null) }
            HttpsURLConnection.setDefaultSSLSocketFactory(ssl.socketFactory)
        }.onFailure { Log.w(TAG, "install failed", it) }
    }

    private fun _manager(store: KeyStore?): X509TrustManager =
        TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(store) }
            .trustManagers.filterIsInstance<X509TrustManager>().first()

    private fun _load(context: Context): KeyStore {
        val store = KeyStore.getInstance(KeyStore.getDefaultType()).apply { load(null) }
        val factory = CertificateFactory.getInstance("X.509")
        context.assets.open("roots.txt").bufferedReader().useLines { lines ->
            lines.filter { it.isNotBlank() }.forEachIndexed { i, b64 ->
                runCatching {
                    val der = Base64.decode(b64, Base64.DEFAULT)
                    store.setCertificateEntry("root$i", factory.generateCertificate(der.inputStream()))
                }
            }
        }
        return store
    }

    @SuppressLint("CustomX509TrustManager")
    private class CombinedTrustManager(
        private val system: X509TrustManager,
        bundledProvider: () -> X509TrustManager,
    ) : X509TrustManager {
        private val bundled by lazy(bundledProvider)

        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) =
            system.checkClientTrusted(chain, authType)

        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
            try {
                system.checkServerTrusted(chain, authType)
            } catch (e: CertificateException) {
                bundled.checkServerTrusted(chain, authType)
            }
        }

        override fun getAcceptedIssuers(): Array<X509Certificate> = system.acceptedIssuers
    }
}
