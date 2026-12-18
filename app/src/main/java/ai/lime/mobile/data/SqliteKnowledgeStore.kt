package ai.lime.mobile.data

import android.content.ContentValues
import ai.lime.mobile.core.KnowledgeStore
import ai.lime.mobile.core.StoredKnowledge

/** Persists full source provenance and extracted text in the app-private SQLite database. */
class SqliteKnowledgeStore(private val database: LocalDatabase) : KnowledgeStore {
    override suspend fun findByCanonicalUrl(url: String): StoredKnowledge? =
        database.readableDatabase.rawQuery(
            """SELECT canonical_url, title, publisher, body, content_type, content_sha256,
               fetched_at, published_at FROM source_catalog WHERE canonical_url = ? LIMIT 1""",
            arrayOf(url)
        ).use { cursor ->
            if (!cursor.moveToFirst()) null else StoredKnowledge(
                cursor.getString(0), cursor.getString(1), cursor.getString(2), cursor.getString(3),
                cursor.getString(4), cursor.getString(5), cursor.getLong(6),
                if (cursor.isNull(7)) null else cursor.getLong(7)
            )
        }

    override suspend fun findByContentHash(hash: String): StoredKnowledge? =
        database.readableDatabase.rawQuery(
            """SELECT canonical_url, title, publisher, body, content_type, content_sha256,
               fetched_at, published_at FROM source_catalog WHERE content_sha256 = ? LIMIT 1""",
            arrayOf(hash)
        ).use { cursor ->
            if (!cursor.moveToFirst()) null else StoredKnowledge(
                cursor.getString(0), cursor.getString(1), cursor.getString(2), cursor.getString(3),
                cursor.getString(4), cursor.getString(5), cursor.getLong(6),
                if (cursor.isNull(7)) null else cursor.getLong(7)
            )
        }

    override suspend fun update(document: StoredKnowledge): Boolean {
        val values = ContentValues().apply {
            put("title", document.title)
            put("publisher", document.publisher)
            put("body", document.text)
            put("content_type", document.contentType)
            put("content_sha256", document.contentSha256)
            put("fetched_at", document.fetchedAtEpochMillis)
            if (document.publishedAtEpochMillis == null) putNull("published_at")
            else put("published_at", document.publishedAtEpochMillis)
        }
        return database.writableDatabase.update("source_catalog", values, "canonical_url = ?", arrayOf(document.canonicalUrl)) > 0
    }

    override suspend fun insert(document: StoredKnowledge): Boolean {
        val values = ContentValues().apply {
            put("canonical_url", document.canonicalUrl)
            put("title", document.title)
            put("publisher", document.publisher)
            put("body", document.text)
            put("content_type", document.contentType)
            put("content_sha256", document.contentSha256)
            put("fetched_at", document.fetchedAtEpochMillis)
            if (document.publishedAtEpochMillis == null) putNull("published_at")
            else put("published_at", document.publishedAtEpochMillis)
        }
        return database.writableDatabase.insertWithOnConflict(
            "source_catalog", null, values, android.database.sqlite.SQLiteDatabase.CONFLICT_IGNORE
        ) != -1L
    }
}
