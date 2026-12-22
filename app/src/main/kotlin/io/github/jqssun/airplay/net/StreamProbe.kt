package io.github.jqssun.airplay.net

import androidx.media3.common.MimeTypes
import java.net.HttpURLConnection
import java.net.URL

/** Finds out what a link without a telling extension really is, from its first bytes. */
object StreamProbe {
    data class Result(val mimeType: String?, val summary: String)

    private const val MAX_REDIRECTS = 8
    private val KNOWN = setOf("m3u8", "mpd", "mp4", "m4v", "mov", "mkv", "webm", "ts", "mp3", "m4a", "aac", "flv")

    fun needed(location: String): Boolean {
        if (!location.startsWith("http", ignoreCase = true)) return false
        val path = location.substringBefore('#').substringBefore('?')
        return path.substringAfterLast('/').substringAfterLast('.', "").lowercase() !in KNOWN
    }

    fun run(location: String, userAgent: String): Result {
        var url = URL(location)
        repeat(MAX_REDIRECTS) {
            val c = (url.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false // redirects between http and https are followed here
                connectTimeout = 6000
                readTimeout = 6000
                setRequestProperty("User-Agent", userAgent)
                setRequestProperty("Accept-Encoding", "identity")
            }
            try {
                val code = c.responseCode
                if (code in 300..399) {
                    url = URL(url, c.getHeaderField("Location") ?: return Result(null, "HTTP $code senza destinazione"))
                    return@repeat
                }
                val type = c.contentType ?: "?"
                if (code >= 400) return Result(null, "HTTP $code da ${url.host}, tipo $type")
                val buf = ByteArray(1024)
                var n = 0
                while (n < buf.size) {
                    val r = c.inputStream.read(buf, n, buf.size - n)
                    if (r < 0) break
                    n += r
                }
                val mime = _detect(String(buf, 0, n, Charsets.UTF_8), type)
                return Result(mime, "HTTP $code da ${url.host}, tipo $type, riconosciuto: ${_name(mime, type)}")
            } finally {
                c.disconnect()
            }
        }
        return Result(null, "troppi reindirizzamenti")
    }

    private fun _detect(head: String, type: String): String? {
        val t = type.lowercase()
        val h = head.trimStart('\uFEFF', ' ', '\r', '\n', '\t')
        return when {
            h.startsWith("#EXTM3U") -> MimeTypes.APPLICATION_M3U8
            h.contains("<MPD") -> MimeTypes.APPLICATION_MPD
            h.contains("<SmoothStreamingMedia") -> MimeTypes.APPLICATION_SS
            t.contains("mpegurl") -> MimeTypes.APPLICATION_M3U8
            t.contains("dash+xml") -> MimeTypes.APPLICATION_MPD
            else -> null // plain files are recognised by the player itself
        }
    }

    private fun _name(mime: String?, type: String) = when (mime) {
        MimeTypes.APPLICATION_M3U8 -> "HLS"
        MimeTypes.APPLICATION_MPD -> "DASH"
        MimeTypes.APPLICATION_SS -> "SmoothStreaming"
        else -> if (type.contains("html", true)) "pagina web, non un video" else "file diretto"
    }
}
