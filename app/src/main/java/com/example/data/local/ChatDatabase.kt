package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "chat_sessions",
    indices = [Index("userId"), Index("updatedAtMillis")]
)
data class ChatSessionEntity(
    @androidx.room.PrimaryKey val id: String,
    val userId: String,
    val title: String,
    val languageCode: String,
    val lastMessagePreview: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)

@Entity(
    tableName = "chat_messages",
    foreignKeys = [
        ForeignKey(
            entity = ChatSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId"), Index("createdAtMillis")]
)
data class ChatMessageEntity(
    @androidx.room.PrimaryKey val id: String,
    @ColumnInfo(name = "sessionId") val sessionId: String,
    val role: String, // "USER" or "MODEL"
    val content: String,
    val actionType: String? = null,
    val actionPayloadJson: String? = null,
    val actionExecuted: Boolean = false,
    val createdAtMillis: Long
)

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_sessions WHERE userId = :userId ORDER BY updatedAtMillis DESC")
    fun observeSessions(userId: String): Flow<List<ChatSessionEntity>>

    @Query(
        """
        SELECT DISTINCT s.* FROM chat_sessions s
        LEFT JOIN chat_messages m ON s.id = m.sessionId
        WHERE s.userId = :userId
          AND (s.title LIKE '%' || :query || '%'
               OR s.lastMessagePreview LIKE '%' || :query || '%'
               OR m.content LIKE '%' || :query || '%')
        ORDER BY s.updatedAtMillis DESC
        """
    )
    fun searchSessions(userId: String, query: String): Flow<List<ChatSessionEntity>>

    @Query("SELECT * FROM chat_sessions WHERE id = :sessionId LIMIT 1")
    suspend fun getSessionById(sessionId: String): ChatSessionEntity?

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY createdAtMillis ASC")
    fun observeMessages(sessionId: String): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY createdAtMillis ASC")
    suspend fun getMessagesOnce(sessionId: String): List<ChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSession(session: ChatSessionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(message: ChatMessageEntity)

    @Query("UPDATE chat_messages SET actionExecuted = :executed WHERE id = :messageId")
    suspend fun markActionExecuted(messageId: String, executed: Boolean)

    @Query("UPDATE chat_sessions SET title = :title, updatedAtMillis = :updatedAtMillis WHERE id = :sessionId")
    suspend fun updateSessionTitle(sessionId: String, title: String, updatedAtMillis: Long)

    @Query("DELETE FROM chat_sessions WHERE id = :sessionId")
    suspend fun deleteSessionById(sessionId: String)

    @Query("DELETE FROM chat_sessions WHERE userId = :userId")
    suspend fun deleteAllSessionsForUser(userId: String)
}

@Database(
    entities = [ChatSessionEntity::class, ChatMessageEntity::class],
    version = 1,
    exportSchema = false
)
abstract class GudduDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao
}
