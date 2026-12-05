package cn.pixcat.webscreensaver

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

object MediaFetcher {
    private const val TIMEOUT_MS = 15000
    private const val UA = "WebScreenSaver/2.0"
    private const val MAX_IMAGE_BYTES = 32 * 1024 * 1024

    fun resolveFinalUrl(rawUrl: String): String {
        var current = cacheBusted(rawUrl)
        for (hop in 0 until 5) {
            val next = followOnce(current) ?: return encodeUrl(current)
            current = next
        }
        return encodeUrl(current)
    }

    private fun followOnce(url: String): String? {
        try {
            val c = open(url, "HEAD")
            c.instanceFollowRedirects = false
            c.connect()
            val code = c.responseCode
            val loc = c.getHeaderField("Location")
            c.disconnect()
            if (code in 300..399 && !loc.isNullOrBlank()) return resolveAgainst(url, loc)
            return null
        } catch (e: Exception) {
        }
        try {
            val c = open(url, "GET")
            c.instanceFollowRedirects = false
            c.setRequestProperty("Range", "bytes=0-0")
            c.connect()
            val code = c.responseCode
            val loc = c.getHeaderField("Location")
            c.disconnect()
            if (code in 300..399 && !loc.isNullOrBlank()) return resolveAgainst(url, loc)
            return null
        } catch (e: Exception) {
            return null
        }
    }

    private fun resolveAgainst(base: String, loc: String): String {
        return try {
            URL(URL(base), encodeUrl(loc)).toString()
        } catch (e: Exception) {
            encodeUrl(loc)
        }
    }

    private fun encodeUrl(raw: String): String {
        val sb = StringBuilder()
        for (ch in raw) {
            when {
                ch == ' ' -> sb.append("%20")
                ch.code > 127 -> {
                    for (b in ch.toString().toByteArray(Charsets.UTF_8)) {
                        sb.append('%')
                        sb.append(String.format("%02X", b))
                    }
                }
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun cacheBusted(url: String): String {
        val sep = if (url.contains("?")) "&" else "?"
        return url + sep + "cb=" + System.nanoTime()
    }

    fun fetchBitmap(rawUrl: String, maxW: Int, maxH: Int): Bitmap? {
        val bytes = downloadBytes(cacheBusted(rawUrl)) ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > maxW || bounds.outHeight / sample > maxH) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    private fun downloadBytes(rawUrl: String): ByteArray? {
        var conn: HttpURLConnection? = null
        try {
            conn = open(rawUrl, "GET")
            conn.connect()
            if (conn.responseCode !in 200..299) return null
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0
            conn.inputStream.use { input ->
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > MAX_IMAGE_BYTES) return null
                    out.write(buf, 0, n)
                }
            }
            return out.toByteArray()
        } catch (e: Exception) {
            return null
        } finally {
            conn?.disconnect()
        }
    }

    private fun open(rawUrl: String, method: String): HttpURLConnection {
        return (URL(rawUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", UA)
        }
    }
}
