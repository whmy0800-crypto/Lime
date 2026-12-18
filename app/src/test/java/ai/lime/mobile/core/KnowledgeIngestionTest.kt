package ai.lime.mobile.core

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class KnowledgeIngestionTest {
    private class FakeStore : KnowledgeStore {
        val urls = mutableMapOf<String, StoredKnowledge>()
        val hashes = mutableMapOf<String, StoredKnowledge>()
        override suspend fun findByCanonicalUrl(url: String) = urls[url]
        override suspend fun findByContentHash(hash: String) = hashes[hash]
        override suspend fun update(document: StoredKnowledge): Boolean {
            if (!urls.containsKey(document.canonicalUrl)) return false
            val old = urls[document.canonicalUrl]!!
            hashes.remove(old.contentSha256)
            urls[document.canonicalUrl] = document
            hashes[document.contentSha256] = document
            return true
        }
        override suspend fun insert(document: StoredKnowledge): Boolean {
            if (urls.containsKey(document.canonicalUrl)) return false
            urls[document.canonicalUrl] = document
            hashes[document.contentSha256] = document
            return true
        }
    }
    @Test fun canonicalUrlDropsFragmentAndTracking() {
        assertEquals("https://example.com/a?b=2",
            SourceCatalog.canonicalize("https://www.example.com/a?fbclid=abc&b=2#part"))
    }
    @Test fun rejectsHttpAndCredentials() {
        assertThrows(IllegalArgumentException::class.java) { SourceCatalog.canonicalize("http://example.com") }
        assertThrows(IllegalArgumentException::class.java) { SourceCatalog.canonicalize("https://user:pass@example.com") }
    }
    @Test fun storesHashAndProvenance() = runBlocking {
        val store = FakeStore()
        val pipeline = IngestionPipeline(DocumentFetcher {
            SourceDocument(it, "Title", "Publisher", "Readable source text", "text/plain", 100L, 90L)
        }, store)
        val result = pipeline.ingest("https://example.com/page", 200L)
        assertEquals(IngestionStatus.STORED, result.status)
        assertEquals("Publisher", store.urls.values.single().publisher)
        assertEquals(64, store.urls.values.single().contentSha256.length)
    }
    @Test fun detectsDuplicateUrlBeforeFetching() = runBlocking {
        val store = FakeStore()
        val record = StoredKnowledge("https://example.com/", "T", "P", "body", "text/plain", "hash", 10L, null)
        store.urls[record.canonicalUrl] = record
        var fetched = false
        val pipeline = IngestionPipeline(DocumentFetcher { fetched = true; error("must not fetch") }, store)
        assertEquals(IngestionStatus.DUPLICATE_URL, pipeline.ingest(record.canonicalUrl, 20L).status)
        assertFalse(fetched)
    }
    @Test fun refreshUpdatesChangedPageContent() = runBlocking {
        val store = FakeStore()
        var body = "old text"
        var fetchedAt = 100L
        val pipeline = IngestionPipeline(DocumentFetcher {
            SourceDocument(it, "Title", "Publisher", body, "text/plain", fetchedAt)
        }, store)
        assertEquals(IngestionStatus.STORED, pipeline.ingest("https://example.com/news", 150L).status)
        body = "new and updated text"
        fetchedAt = 200L
        val refreshed = pipeline.ingest("https://example.com/news", 250L, refreshExisting = true)
        assertEquals(IngestionStatus.UPDATED, refreshed.status)
        assertEquals("new and updated text", store.urls.values.single().text)
        assertEquals(200L, store.urls.values.single().fetchedAtEpochMillis)
    }

    @Test fun rejectsUnsupportedTypesAndOversizedText() = runBlocking {
        val store = FakeStore()
        val pdf = IngestionPipeline(DocumentFetcher {
            SourceDocument(it, "T", "P", "data", "application/pdf", 10L)
        }, store)
        assertEquals(IngestionStatus.REJECTED, pdf.ingest("https://example.com/a", 20L).status)
        val big = IngestionPipeline(DocumentFetcher {
            SourceDocument(it, "T", "P", "12345", "text/plain", 10L)
        }, store, maxTextChars = 4)
        assertEquals(IngestionStatus.REJECTED, big.ingest("https://example.com/b", 20L).status)
    }
}
