package com.starcommunications.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.starcommunications.app.model.ChatMessage

/**
 * Private on-device message history. One SQLite table, grouped by room tag.
 * No row leaves the device unless the user opens a room and sends new text.
 *
 * Sender display names and message text are encrypted with [HistoryCipher]
 * before they are saved. Room tag, message id, sender device id, timestamp
 * and flags stay plain text so rows can be listed and cleared.
 */
class MessageStore(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    private val cipher = HistoryCipher { HistoryKeyStore.getOrCreateKey() }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_MESSAGES (
                id TEXT PRIMARY KEY NOT NULL,
                room_tag TEXT NOT NULL,
                sender_id TEXT NOT NULL,
                sender_name TEXT NOT NULL,
                body TEXT NOT NULL,
                sent_at INTEGER NOT NULL,
                is_mine INTEGER NOT NULL,
                sent_to INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX idx_messages_room_time ON $TABLE_MESSAGES(room_tag, sent_at)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            encryptExistingRows(db)
        }
    }

    /** Encrypts plain text rows saved by database version 1. */
    private fun encryptExistingRows(db: SQLiteDatabase) {
        data class LegacyRow(
            val id: String,
            val roomTag: String,
            val senderId: String,
            val senderName: String,
            val body: String,
            val sentAt: Long,
        )

        val rows = ArrayList<LegacyRow>()
        db.query(
            TABLE_MESSAGES,
            arrayOf("id", "room_tag", "sender_id", "sender_name", "body", "sent_at"),
            null,
            null,
            null,
            null,
            "sent_at ASC, rowid ASC",
        ).use { cursor ->
            val idIndex = cursor.getColumnIndexOrThrow("id")
            val roomIndex = cursor.getColumnIndexOrThrow("room_tag")
            val senderIdIndex = cursor.getColumnIndexOrThrow("sender_id")
            val senderNameIndex = cursor.getColumnIndexOrThrow("sender_name")
            val bodyIndex = cursor.getColumnIndexOrThrow("body")
            val sentAtIndex = cursor.getColumnIndexOrThrow("sent_at")
            while (cursor.moveToNext()) {
                rows += LegacyRow(
                    id = cursor.getString(idIndex),
                    roomTag = cursor.getString(roomIndex),
                    senderId = cursor.getString(senderIdIndex),
                    senderName = cursor.getString(senderNameIndex),
                    body = cursor.getString(bodyIndex),
                    sentAt = cursor.getLong(sentAtIndex),
                )
            }
        }

        for (row in rows) {
            if (row.senderName.startsWith(HistoryCipher.PREFIX) &&
                row.body.startsWith(HistoryCipher.PREFIX)
            ) {
                continue
            }
            val senderName = cipher.seal(
                row.senderName,
                HistoryCipher.aad("name", row.id, row.roomTag, row.senderId, row.sentAt),
            ) ?: throw IllegalStateException("Could not encrypt saved message history.")
            val body = cipher.seal(
                row.body,
                HistoryCipher.aad("body", row.id, row.roomTag, row.senderId, row.sentAt),
            ) ?: throw IllegalStateException("Could not encrypt saved message history.")
            val values = ContentValues().apply {
                put("sender_name", senderName)
                put("body", body)
            }
            db.update(TABLE_MESSAGES, values, "id = ?", arrayOf(row.id))
        }
    }

    fun listForRoom(roomTag: String): List<ChatMessage> {
        val messages = ArrayList<ChatMessage>()
        readableDatabase.query(
            TABLE_MESSAGES,
            COLUMNS,
            "room_tag = ?",
            arrayOf(roomTag),
            null,
            null,
            "sent_at ASC, rowid ASC",
        ).use { cursor ->
            val idIndex = cursor.getColumnIndexOrThrow("id")
            val roomIndex = cursor.getColumnIndexOrThrow("room_tag")
            val senderIdIndex = cursor.getColumnIndexOrThrow("sender_id")
            val senderNameIndex = cursor.getColumnIndexOrThrow("sender_name")
            val bodyIndex = cursor.getColumnIndexOrThrow("body")
            val sentAtIndex = cursor.getColumnIndexOrThrow("sent_at")
            val isMineIndex = cursor.getColumnIndexOrThrow("is_mine")
            val sentToIndex = cursor.getColumnIndexOrThrow("sent_to")

            while (cursor.moveToNext()) {
                val id = cursor.getString(idIndex)
                val storedRoomTag = cursor.getString(roomIndex)
                val senderId = cursor.getString(senderIdIndex)
                val sentAt = cursor.getLong(sentAtIndex)
                val senderName = cipher.open(
                    cursor.getString(senderNameIndex),
                    HistoryCipher.aad("name", id, storedRoomTag, senderId, sentAt),
                ) ?: continue
                val text = cipher.open(
                    cursor.getString(bodyIndex),
                    HistoryCipher.aad("body", id, storedRoomTag, senderId, sentAt),
                ) ?: continue
                messages += ChatMessage(
                    id = id,
                    roomTag = storedRoomTag,
                    senderId = senderId,
                    senderName = senderName,
                    text = text,
                    sentAt = sentAt,
                    isMine = cursor.getInt(isMineIndex) != 0,
                    sentTo = cursor.getInt(sentToIndex),
                )
            }
        }
        return messages
    }

    /** Returns false when a message with this id is already saved or cannot be encrypted. */
    fun insert(message: ChatMessage): Boolean {
        val senderName = cipher.seal(
            message.senderName,
            HistoryCipher.aad("name", message.id, message.roomTag, message.senderId, message.sentAt),
        ) ?: return false
        val body = cipher.seal(
            message.text,
            HistoryCipher.aad("body", message.id, message.roomTag, message.senderId, message.sentAt),
        ) ?: return false
        val values = ContentValues().apply {
            put("id", message.id)
            put("room_tag", message.roomTag)
            put("sender_id", message.senderId)
            put("sender_name", senderName)
            put("body", body)
            put("sent_at", message.sentAt)
            put("is_mine", if (message.isMine) 1 else 0)
            put("sent_to", message.sentTo)
        }
        val rowId = writableDatabase.insertWithOnConflict(
            TABLE_MESSAGES,
            null,
            values,
            SQLiteDatabase.CONFLICT_IGNORE,
        )
        return rowId != -1L
    }

    fun updateSentTo(id: String, sentTo: Int) {
        val values = ContentValues().apply { put("sent_to", sentTo) }
        writableDatabase.update(TABLE_MESSAGES, values, "id = ?", arrayOf(id))
    }

    fun clearRoom(roomTag: String): Int =
        writableDatabase.delete(TABLE_MESSAGES, "room_tag = ?", arrayOf(roomTag))

    companion object {
        private const val DB_NAME = "star_local_room.db"
        private const val DB_VERSION = 2
        private const val TABLE_MESSAGES = "messages"
        private val COLUMNS = arrayOf(
            "id",
            "room_tag",
            "sender_id",
            "sender_name",
            "body",
            "sent_at",
            "is_mine",
            "sent_to",
        )
    }
}
