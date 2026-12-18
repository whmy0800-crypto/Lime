package ai.lime.mobile.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * On-device storage foundation for knowledge entries and an audit trail.
 * No content is uploaded or synchronized by this class.
 */
class LocalDatabase(context: Context) : SQLiteOpenHelper(
    context,
    "lime_knowledge.db",
    null,
    1
) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE knowledge (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                body TEXT NOT NULL,
                source TEXT NOT NULL DEFAULT '',
                created_at INTEGER NOT NULL
            )""".trimIndent()
        )
        db.execSQL(
            """CREATE TABLE audit_log (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                action TEXT NOT NULL,
                outcome TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )""".trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Add explicit, data-preserving migrations when the schema changes.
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

    fun recordAction(action: String, outcome: String) {
        val values = ContentValues().apply {
            put("action", action)
            put("outcome", outcome)
            put("created_at", System.currentTimeMillis())
        }
        writableDatabase.insert("audit_log", null, values)
    }

    fun countKnowledge(): Int {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM knowledge", null).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }
}
