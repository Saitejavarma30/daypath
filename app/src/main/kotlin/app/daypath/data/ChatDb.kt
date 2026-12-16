package app.daypath.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class Conversation(val id: Long, val title: String, val updatedAt: Long, val preview: String)

data class ChatMessage(val id: Long, val conversationId: Long, val fromUser: Boolean, val text: String, val at: Long)

/** Conversations with the assistant, kept in a SQLite database inside the app's private
 *  storage. Two tables: one row per conversation, one row per message. */
class ChatDb(context: Context) : SQLiteOpenHelper(context.applicationContext, "chats.db", null, 1) {

    /** Bumped on every write so screens know to read again. */
    private val revisionFlow = MutableStateFlow(0)
    val revision: StateFlow<Int> get() = revisionFlow

    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE conversations (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE messages (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                conversation_id INTEGER NOT NULL REFERENCES conversations(id) ON DELETE CASCADE,
                from_user INTEGER NOT NULL,
                body TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX messages_by_conversation ON messages(conversation_id, id)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    private fun changed() {
        revisionFlow.value = revisionFlow.value + 1
    }

    fun start(title: String, now: Long = System.currentTimeMillis()): Long {
        val values = ContentValues().apply {
            put("title", title)
            put("created_at", now)
            put("updated_at", now)
        }
        return writableDatabase.insert("conversations", null, values).also { changed() }
    }

    fun add(conversationId: Long, fromUser: Boolean, text: String, now: Long = System.currentTimeMillis()): Long {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("conversation_id", conversationId)
            put("from_user", if (fromUser) 1 else 0)
            put("body", text)
            put("created_at", now)
        }
        val id = db.insert("messages", null, values)
        db.execSQL("UPDATE conversations SET updated_at = ? WHERE id = ?", arrayOf<Any>(now, conversationId))
        changed()
        return id
    }

    fun removeMessage(id: Long) {
        writableDatabase.delete("messages", "id = ?", arrayOf(id.toString()))
        changed()
    }

    fun rename(conversationId: Long, title: String) {
        writableDatabase.execSQL("UPDATE conversations SET title = ? WHERE id = ?", arrayOf<Any>(title, conversationId))
        changed()
    }

    fun delete(conversationId: Long) {
        writableDatabase.delete("conversations", "id = ?", arrayOf(conversationId.toString()))
        changed()
    }

    fun conversations(): List<Conversation> {
        val sql = """
            SELECT c.id, c.title, c.updated_at,
                   COALESCE((SELECT body FROM messages m WHERE m.conversation_id = c.id ORDER BY m.id DESC LIMIT 1), '')
            FROM conversations c ORDER BY c.updated_at DESC
        """.trimIndent()
        return readableDatabase.rawQuery(sql, null).use { c ->
            buildList {
                while (c.moveToNext()) add(Conversation(c.getLong(0), c.getString(1), c.getLong(2), c.getString(3)))
            }
        }
    }

    fun messages(conversationId: Long): List<ChatMessage> {
        val sql = "SELECT id, from_user, body, created_at FROM messages WHERE conversation_id = ? ORDER BY id"
        return readableDatabase.rawQuery(sql, arrayOf(conversationId.toString())).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(ChatMessage(c.getLong(0), conversationId, c.getInt(1) == 1, c.getString(2), c.getLong(3)))
                }
            }
        }
    }
}
