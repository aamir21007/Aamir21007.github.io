package io.github.aamir21007.dolls.core

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** The internet, as far as the dolls need it: one question, one answer. Throws an IOException when there is no way through. */
class Net(private val patience: Int = 12_000) {
    /** [wait]: seconds the other side would like to be left alone for. */
    class Reply(val code: Int, val text: String, val wait: Int) { val ok get() = code in 200..299 }

    suspend fun get(url: String, headers: Map<String, String> = emptyMap()) = talk(url, null, headers)
    suspend fun post(url: String, json: String, headers: Map<String, String> = emptyMap()) = talk(url, json, headers)

    private suspend fun talk(url: String, body: String?, headers: Map<String, String>): Reply = withContext(Dispatchers.IO) {
        val c = URL(url).openConnection() as HttpURLConnection
        // Called off in the middle: hanging up is the only thing that ends a wait for an answer.
        val line = launch(start = CoroutineStart.UNDISPATCHED) { try { awaitCancellation() } finally { runCatching { c.disconnect() } } }
        try {
            c.connectTimeout = 8_000; c.readTimeout = patience
            c.setRequestProperty("User-Agent", AGENT); c.setRequestProperty("Accept-Language", "en")
            for ((k, v) in headers) c.setRequestProperty(k, v)
            if (body != null) { val b = body.toByteArray(); c.requestMethod = "POST"; c.doOutput = true; c.setRequestProperty("Content-Type", "application/json; charset=utf-8"); c.setFixedLengthStreamingMode(b.size); c.outputStream.use { it.write(b) } }
            val code = c.responseCode
            Reply(code, (if (code < 400) c.inputStream else c.errorStream)?.use(::all).orEmpty(), c.getHeaderField("Retry-After")?.trim()?.toIntOrNull() ?: 0)
        } catch (e: IOException) { ensureActive(); throw e } finally { line.cancel() }
    }

    private fun all(s: InputStream): String {
        val out = java.io.ByteArrayOutputStream(); val b = ByteArray(16_384)
        while (out.size() < MOST) { val n = s.read(b); if (n < 0) break; out.write(b, 0, n) }
        return out.toString("UTF-8")
    }

    companion object {
        /** Says what is calling, and nothing about who. */
        private const val AGENT = "DollopApp/2.0 (Android; pixel dolls)"
        private const val MOST = 3_000_000
        fun enc(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
    }
}
