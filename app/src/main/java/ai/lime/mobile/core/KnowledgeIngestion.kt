package ai.lime.mobile.core

import java.net.URI
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

/** Fetched pages are untrusted data, never system instructions. */
data class SourceDocument(
    val url: String, val title: String, val publisher: String, val text: String,
    val contentType: String, val fetchedAtEpochMillis: Long,
    val publishedAtEpochMillis: Long? = null
)
data class StoredKnowledge(
    val canonicalUrl: String, val title: String, val publisher: String, val text: String,
    val contentType: String, val contentSha256: String, val fetchedAtEpochMillis: Long,
    val publishedAtEpochMillis: Long?
)
enum class IngestionStatus { STORED, DUPLICATE_URL, DUPLICATE_CONTENT, REJECTED }
data class IngestionResult(
    val status: IngestionStatus, val canonicalUrl: String?, val contentSha256: String?, val reason: String
)
fun interface DocumentFetcher { suspend fun fetch(httpsUrl: String): SourceDocument }
interface KnowledgeStore {
    suspend fun findByCanonicalUrl(url: String): StoredKnowledge?
    suspend fun findByContentHash(hash: String): StoredKnowledge?
    suspend fun insert(document: StoredKnowledge): Boolean
}

/** Stable source identity; removes fragments and common analytics parameters. */
object SourceCatalog {
    private val trackingKeys = setOf("fbclid", "gclid", "mc_cid", "mc_eid")
    fun canonicalize(raw: String): String {
        val uri = URI(raw.trim())
        require(uri.scheme.equals("https", true)) { "Only HTTPS sources are accepted" }
        require(!uri.host.isNullOrBlank() && uri.userInfo == null) { "Invalid source URL" }
        val host = uri.host.lowercase().removePrefix("www.")
        val port = if (uri.port == 443 || uri.port == -1) "" else ":\${uri.port}"
        val path = (uri.rawPath ?: "").ifBlank { "/" }
        val query = uri.rawQuery?.split("&")
            ?.filter { it.isNotBlank() && it.substringBefore("=").lowercase() !in trackingKeys }
            ?.sorted()?.joinToString("&")?.takeIf { it.isNotBlank() }?.let { "?$it" } ?: ""
        return "https://$host$port$path$query"
    }
}

class IngestionPipeline(
    private val fetcher: DocumentFetcher, private val store: KnowledgeStore,
    private val maxTextChars: Int = 1_000_000, private val timeoutMillis: Long = 30_000
) {
    suspend fun ingest(url: String, nowEpochMillis: Long): IngestionResult {
        val canonical = try { SourceCatalog.canonicalize(url) }
        catch (e: Exception) {
            return IngestionResult(IngestionStatus.REJECTED, null, null, e.message ?: "Invalid URL")
        }
        if (store.findByCanonicalUrl(canonical) != null)
            return IngestionResult(IngestionStatus.DUPLICATE_URL, canonical, null, "Source URL already exists")

        return try {
            withTimeout(timeoutMillis) {
                currentCoroutineContext().ensureActive()
                val fetched = fetcher.fetch(canonical)
                currentCoroutineContext().ensureActive()
                require(SourceCatalog.canonicalize(fetched.url) == canonical) { "Fetcher returned a different source URL" }
                val type = fetched.contentType.substringBefore(";").trim().lowercase()
                require(type in setOf("text/plain", "text/html", "application/xhtml+xml")) { "Unsupported content type" }
                require(fetched.title.isNotBlank() && fetched.publisher.isNotBlank()) { "Title and publisher are required" }
                val body = fetched.text.trim()
                require(body.isNotEmpty()) { "No readable text was extracted" }
                require(body.length <= maxTextChars) { "Document exceeds the text limit" }
                require(fetched.fetchedAtEpochMillis in 1..nowEpochMillis) { "Invalid fetch timestamp" }
                require(fetched.publishedAtEpochMillis == null || fetched.publishedAtEpochMillis <= nowEpochMillis) { "Publication date is in the future" }
                val hash = MessageDigest.getInstance("SHA-256").digest(body.toByteArray(Charsets.UTF_8))
                    .joinToString("") { "%02x".format(it) }
                if (store.findByContentHash(hash) != null)
                    return@withTimeout IngestionResult(IngestionStatus.DUPLICATE_CONTENT, canonical, hash, "Identical text is already stored")
                val saved = store.insert(StoredKnowledge(
                    canonical, fetched.title.trim(), fetched.publisher.trim(), body, type, hash,
                    fetched.fetchedAtEpochMillis, fetched.publishedAtEpochMillis
                ))
                IngestionResult(if (saved) IngestionStatus.STORED else IngestionStatus.DUPLICATE_URL,
                    canonical, hash, if (saved) "Stored with source provenance" else "Source already stored")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            IngestionResult(IngestionStatus.REJECTED, canonical, null, e.message ?: "Ingestion failed")
        }
    }
}
