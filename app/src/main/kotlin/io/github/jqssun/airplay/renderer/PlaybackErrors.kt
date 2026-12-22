package io.github.jqssun.airplay.renderer

import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource

/** Turns a player error into lines a person can read on the TV. */
@androidx.annotation.OptIn(UnstableApi::class)
internal object PlaybackErrors {
    fun describe(e: PlaybackException): List<String> = buildList {
        val causes = generateSequence(e.cause) { it.cause }.take(6).toList()
        val http = causes.filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()
        add("ERRORE VIDEO: ${_reason(e, http?.responseCode, causes)}")
        add("  codice ${e.errorCodeName} (${e.errorCode})")
        http?.let { add("  HTTP ${it.responseCode} ${it.responseMessage.orEmpty()} da ${it.dataSpec.uri.host}${it.dataSpec.uri.path}") }
        causes.forEach { add("  causa: ${it.javaClass.simpleName}: ${it.message?.take(300)}") }
    }

    private fun _reason(e: PlaybackException, http: Int?, causes: List<Throwable>): String = when {
        http == 401 || http == 403 -> "il sito rifiuta la richiesta della TV (HTTP $http): link legato al telefono, scaduto o riservato"
        http == 404 || http == 410 -> "il video non esiste più a quel link (HTTP $http)"
        http != null && http >= 500 -> "il server del sito ha un problema (HTTP $http)"
        http != null -> "il sito ha risposto con un errore (HTTP $http)"
        causes.any { it is javax.net.ssl.SSLException } -> "collegamento sicuro (https) non riuscito"
        causes.any { it is java.net.UnknownHostException } -> "indirizzo del sito non trovato: controlla la rete della Fire Stick"
        e.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED -> "connessione al sito non riuscita"
        e.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> "il sito non risponde in tempo"
        e.errorCode in 6000..6999 -> "video protetto (DRM): serve l'app ufficiale del sito"
        e.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED -> "il link non contiene un formato video riconosciuto"
        e.errorCode in 3000..3999 -> "file o elenco video non valido"
        e.errorCode in 4000..4999 -> "la Fire Stick non riesce a decodificare questo video (formato o risoluzione)"
        e.errorCode in 5000..5999 -> "problema con l'uscita audio"
        else -> "riproduzione non riuscita"
    }
}
