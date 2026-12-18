package ai.lime.mobile.core

import android.text.Html
import android.os.Build
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URI
import java.net.URL
import java.nio.charset.Charset
import java.time.Instant
import java.time.format.DateTimeParseException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** HTTPS-only public web fetcher with robots checks and strict response bounds. */
class HttpsDocumentFetcher(
    private val connectTimeoutMillis: Int = 8_000,
    private val readTimeoutMillis: Int = 12_000,
    private val maxBytes: Int = 2_000_000,
    private val userAgent: String = "LIME-AI-Research/0.1 (+user initiated)"
) : DocumentFetcher {
    private val robotsCache = ConcurrentHashMap<String, Pair<Long, List<Rule>>>()
    private data class Rule(val allow: Boolean, val path: String)

    override suspend fun fetch(httpsUrl: String): SourceDocument = withContext(Dispatchers.IO) {
        var current = SourceCatalog.canonicalize(httpsUrl)
        var redirects = 0
        while (true) {
            val uri = URI(current)
            ensurePublicHost(uri.host)
            checkRobots(uri)
            val connection = (URL(current).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = connectTimeoutMillis
                readTimeout = readTimeoutMillis
                requestMethod = "GET"
                setRequestProperty("User-Agent", userAgent)
                setRequestProperty("Accept", "text/html,application/xhtml+xml,text/plain;q=0.9")
                setRequestProperty("Accept-Encoding", "identity")
            }
            try {
                val status = connection.responseCode
                if (status in 300..399) {
                    require(redirects++ < 3) { "Too many redirects" }
                    val location = connection.getHeaderField("Location") ?: error("Redirect without Location")
                    val next = uri.resolve(location)
                    require(next.scheme.equals("https", true)) { "HTTPS downgrade redirect rejected" }
                    current = SourceCatalog.canonicalize(next.toString())
                    continue
                }
                require(status in 200..299) { "Website returned HTTP $status" }
                val contentType = connection.contentType?.substringBefore(";")?.trim()?.lowercase()
                    ?: "application/octet-stream"
                require(contentType in setOf("text/html", "application/xhtml+xml", "text/plain")) {
                    "Unsupported response type: " + contentType
                }
                val length = connection.contentLengthLong
                require(length < 0 || length <= maxBytes) { "Page exceeds download size limit" }
                val bytes = connection.inputStream.use { input ->
                    val output = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= maxBytes) { "Page exceeds download size limit" }
                        output.write(buffer, 0, count)
                    }
                    output.toByteArray()
                }
                val charsetName = Regex("""charset=([^;\s]+)""", RegexOption.IGNORE_CASE)
                    .find(connection.contentType.orEmpty())?.groupValues?.get(1)?.trim('"', '\'')
                val charset = runCatching { Charset.forName(charsetName ?: "UTF-8") }.getOrDefault(Charsets.UTF_8)
                val raw = bytes.toString(charset)
                val title = htmlTitle(raw).ifBlank { uri.host }
                val publisher = meta(raw, "og:site_name").ifBlank { meta(raw, "application-name") }.ifBlank { uri.host }
                val published = parseDate(meta(raw, "article:published_time").ifBlank {
                    meta(raw, "datePublished").ifBlank { meta(raw, "pubdate") }
                })
                val text = if (contentType == "text/plain") raw else htmlToText(raw)
                require(text.isNotBlank()) { "No readable page text found" }
                return@withContext SourceDocument(
                    current, title, publisher, text, contentType, System.currentTimeMillis(), published
                )
            } finally { connection.disconnect() }
        }
        error("Unreachable")
    }

    private fun ensurePublicHost(host: String) {
        require(host.isNotBlank() && !host.equals("localhost", true)) { "Local hosts are not allowed" }
        val addresses = InetAddress.getAllByName(host)
        require(addresses.isNotEmpty() && addresses.all { address ->
            !address.isAnyLocalAddress && !address.isLoopbackAddress && !address.isLinkLocalAddress &&
                !address.isSiteLocalAddress && !address.isMulticastAddress
        }) { "Private or local network targets are not allowed" }
    }

    private fun checkRobots(uri: URI) {
        val port = if (uri.port == -1 || uri.port == 443) "" else ":" + uri.port
        val origin = "https://" + uri.host + port
        val cached = robotsCache[origin]
        val rules = if (cached != null && System.currentTimeMillis() - cached.first < 6L * 60L * 60L * 1000L) {
            cached.second
        } else {
            val connection = (URL(origin + "/robots.txt").openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = connectTimeoutMillis
                readTimeout = readTimeoutMillis
                setRequestProperty("User-Agent", userAgent)
            }
            val loaded = try {
                val robotsStatus = connection.responseCode
                when {
                    robotsStatus == 200 -> {
                        val bytes = connection.inputStream.use { input ->
                            val output = java.io.ByteArrayOutputStream()
                            val buffer = ByteArray(4096)
                            var total = 0
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                total += count
                                require(total <= 256 * 1024) { "robots.txt exceeds size limit" }
                                output.write(buffer, 0, count)
                            }
                            output.toByteArray()
                        }
                        bytes.toString(Charsets.UTF_8).lineSequence().let { lines ->
                            val result = mutableListOf<Rule>()
                            var applies = false
                            lines.forEach { line ->
                                val clean = line.substringBefore("#").trim()
                                val key = clean.substringBefore(":", "").trim().lowercase(Locale.ROOT)
                                val value = clean.substringAfter(":", "").trim()
                                when (key) {
                                    "user-agent" -> applies = value == "*" || value.equals("LIME-AI-Research", true)
                                    "disallow" -> if (applies && value.isNotEmpty()) result += Rule(false, value)
                                    "allow" -> if (applies && value.isNotEmpty()) result += Rule(true, value)
                                }
                            }
                            result
                        }
                    }
                    robotsStatus in 400..499 -> emptyList()
                    else -> error("Cannot verify robots.txt policy (HTTP " + robotsStatus + ")")
                }
            } finally { connection.disconnect() }
            robotsCache[origin] = System.currentTimeMillis() to loaded
            loaded
        }
        val path = uri.rawPath.ifBlank { "/" } + (uri.rawQuery?.let { "?" + it } ?: "")
        val matching = rules.filter { path.startsWith(it.path) }.maxByOrNull { it.path.length }
        require(matching?.allow != false) { "Blocked by website robots.txt policy" }
    }

    private fun htmlTitle(html: String): String =
        Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(html)?.groupValues?.get(1)?.let(::decode)?.trim().orEmpty()

    private fun meta(html: String, key: String): String {
        for (match in Regex("""<meta\b[^>]*>""", RegexOption.IGNORE_CASE).findAll(html)) {
            val tag = match.value
            val name = attr(tag, "property").ifBlank { attr(tag, "name") }
            if (name.equals(key, true)) return decode(attr(tag, "content")).trim()
        }
        return ""
    }

    private fun attr(tag: String, name: String): String =
        Regex("""\b$name\s*=\s*["']([^"']*)["']""", RegexOption.IGNORE_CASE)
            .find(tag)?.groupValues?.get(1).orEmpty()

    private fun htmlToText(html: String): String {
        val cleaned = html
            .replace(Regex("""<(script|style|noscript|svg|nav|footer|header)[^>]*>.*?</\1>""",
                setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
            .replace(Regex("""<(br|/p|/div|/li|/h[1-6]|/tr)[^>]*>""", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("""<[^>]+>"""), " ")
        return decode(cleaned).replace(Regex("""[\t\x0B\f\r ]+"""), " ")
            .replace(Regex("""\n\s*\n+"""), "\n").trim()
    }

    private fun decode(value: String): String =
        if (Build.VERSION.SDK_INT >= 24) Html.fromHtml(value, Html.FROM_HTML_MODE_LEGACY).toString()
        else Html.fromHtml(value).toString()

    private fun parseDate(value: String): Long? {
        if (value.isBlank()) return null
        return try { Instant.parse(value).toEpochMilli() } catch (_: DateTimeParseException) { null }
    }
}
