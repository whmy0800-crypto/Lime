package ai.lime.mobile.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * On-device storage for knowledge, approval requests, and an audit trail.
 * No content is uploaded or synchronized by this class.
 */
class LocalDatabase(context: Context) : SQLiteOpenHelper(
    context,
    "lime_knowledge.db",
    null,
    4
) {
    override fun onCreate(db: SQLiteDatabase) {
        createKnowledgeTable(db)
        createAuditTable(db)
        createApprovalTable(db)
        createSourceCatalogTable(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) createApprovalTable(db)
        if (oldVersion < 3) createSourceCatalogTable(db)
        if (oldVersion == 3) db.execSQL("ALTER TABLE source_catalog ADD COLUMN body TEXT NOT NULL DEFAULT ''")
    }

    private fun createSourceCatalogTable(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS source_catalog (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                canonical_url TEXT NOT NULL UNIQUE,
                title TEXT NOT NULL,
                publisher TEXT NOT NULL,
                body TEXT NOT NULL,
                content_type TEXT NOT NULL,
                content_sha256 TEXT NOT NULL UNIQUE,
                published_at INTEGER,
                fetched_at INTEGER NOT NULL
            )""".trimIndent()
        )
    }

    private fun createKnowledgeTable(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS knowledge (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                body TEXT NOT NULL,
                source TEXT NOT NULL DEFAULT '',
                created_at INTEGER NOT NULL
            )""".trimIndent()
        )
    }

    private fun createAuditTable(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS audit_log (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                action TEXT NOT NULL,
                outcome TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )""".trimIndent()
        )
    }

    private fun createApprovalTable(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS approval_requests (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                action_title TEXT NOT NULL,
                details TEXT NOT NULL,
                status TEXT NOT NULL DEFAULT 'PENDING',
                created_at INTEGER NOT NULL,
                decided_at INTEGER
            )""".trimIndent()
        )
    }

    fun saveKnowledge(title: String, body: String, source: String = ""): Long {
        val values = ContentValues().apply {
            put("title", title)
            put("body", body)
            put("source", source)
            put("created_at", System.currentTimeMillis())
        }
        return writableDatabase.insert("knowledge", null, values)
    }

    fun searchKnowledge(query: String, limit: Int = 30): List<KnowledgeEntry> {
        val entries = mutableListOf<KnowledgeEntry>()
        val pattern = "%${query.trim()}%"
        readableDatabase.rawQuery(
            """SELECT id, title, body, source, created_at
               FROM knowledge
               WHERE title LIKE ? OR body LIKE ? OR source LIKE ?
               ORDER BY created_at DESC LIMIT ?""".trimIndent(),
            arrayOf(pattern, pattern, pattern, limit.coerceIn(1, 100).toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                entries += KnowledgeEntry(
                    id = cursor.getLong(0),
                    title = cursor.getString(1),
                    body = cursor.getString(2),
                    source = cursor.getString(3),
                    createdAt = cursor.getLong(4)
                )
            }
        }
        readableDatabase.rawQuery(
            """SELECT id, title, body, canonical_url, fetched_at
               FROM source_catalog
               WHERE title LIKE ? OR body LIKE ? OR canonical_url LIKE ?
               ORDER BY fetched_at DESC LIMIT ?""".trimIndent(),
            arrayOf(pattern, pattern, pattern, limit.coerceIn(1, 100).toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                entries += KnowledgeEntry(
                    id = -cursor.getLong(0),
                    title = cursor.getString(1),
                    body = cursor.getString(2),
                    source = cursor.getString(3),
                    createdAt = cursor.getLong(4)
                )
            }
        }
        return entries.sortedByDescending { it.createdAt }.take(limit.coerceIn(1, 100))
    }

    fun createApproval(title: String, details: String): Long {
        val values = ContentValues().apply {
            put("action_title", title)
            put("details", details)
            put("status", "PENDING")
            put("created_at", System.currentTimeMillis())
        }
        val id = writableDatabase.insert("approval_requests", null, values)
        recordAction("طلب موافقة: $title", "PENDING")
        return id
    }

    fun decideApproval(id: Long, approved: Boolean): Boolean {
        val status = if (approved) "APPROVED" else "REJECTED"
        val values = ContentValues().apply {
            put("status", status)
            put("decided_at", System.currentTimeMillis())
        }
        val changed = writableDatabase.update(
            "approval_requests",
            values,
            "id = ? AND status = 'PENDING'",
            arrayOf(id.toString())
        )
        if (changed > 0) recordAction("قرار الموافقة #$id", status)
        return changed > 0
    }

    fun pendingApprovals(): List<ApprovalEntry> {
        val entries = mutableListOf<ApprovalEntry>()
        readableDatabase.rawQuery(
            """SELECT id, action_title, details, created_at
               FROM approval_requests WHERE status = 'PENDING'
               ORDER BY created_at ASC""".trimIndent(),
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                entries += ApprovalEntry(
                    id = cursor.getLong(0),
                    title = cursor.getString(1),
                    details = cursor.getString(2),
                    createdAt = cursor.getLong(3)
                )
            }
        }
        return entries
    }

    fun recordAction(action: String, outcome: String) {
        val values = ContentValues().apply {
            put("action", action)
            put("outcome", outcome)
            put("created_at", System.currentTimeMillis())
        }
        writableDatabase.insert("audit_log", null, values)
    }

    fun countKnowledge(): Int {
        readableDatabase.rawQuery(
            "SELECT (SELECT COUNT(*) FROM knowledge) + (SELECT COUNT(*) FROM source_catalog)",
            null
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }
}

data class KnowledgeEntry(
    val id: Long,
    val title: String,
    val body: String,
    val source: String,
    val createdAt: Long
)

data class ApprovalEntry(
    val id: Long,
    val title: String,
    val details: String,
    val createdAt: Long
)
