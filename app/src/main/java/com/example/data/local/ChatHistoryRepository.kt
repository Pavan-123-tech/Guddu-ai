package com.example.data.local

import com.example.data.local.ChatDao
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatSessionEntity
import kotlinx.coroutines.flow.Flow
import java.util.UUID

class ChatHistoryRepository(private val chatDao: ChatDao) {
    fun observeSessions(userId: String): Flow<List<ChatSessionEntity>> =
        chatDao.observeSessions(userId)

    fun searchSessions(userId: String, query: String): Flow<List<ChatSessionEntity>> =
        if (query.isBlank()) chatDao.observeSessions(userId)
        else chatDao.searchSessions(userId, query.trim())

    fun observeMessages(sessionId: String): Flow<List<ChatMessageEntity>> =
        chatDao.observeMessages(sessionId)

    suspend fun getMessagesOnce(sessionId: String): List<ChatMessageEntity> =
        chatDao.getMessagesOnce(sessionId)

    suspend fun createSession(
        userId: String,
        title: String,
        languageCode: String
    ): ChatSessionEntity {
        val now = System.currentTimeMillis()
        val session = ChatSessionEntity(
            id = UUID.randomUUID().toString(),
            userId = userId,
            title = title,
            languageCode = languageCode,
            lastMessagePreview = "",
            createdAtMillis = now,
            updatedAtMillis = now
        )
        chatDao.upsertSession(session)
        return session
    }

    suspend fun appendMessage(
        sessionId: String,
        userId: String,
        role: String,
        content: String,
        languageCode: String,
        actionType: String? = null,
        actionPayloadJson: String? = null
    ): ChatMessageEntity {
        val now = System.currentTimeMillis()
        val existingSession = chatDao.getSessionById(sessionId)
        val preview = content.replace('\n', ' ').trim().take(90)
        val updatedTitle = if (existingSession == null || existingSession.title == "New Conversation" || existingSession.title == "नई बातचीत") {
            if (role == "USER") content.replace('\n', ' ').trim().take(42).ifBlank { "Conversation" }
            else existingSession?.title ?: "Conversation"
        } else {
            existingSession.title
        }

        chatDao.upsertSession(
            ChatSessionEntity(
                id = sessionId,
                userId = userId,
                title = updatedTitle,
                languageCode = existingSession?.languageCode ?: languageCode,
                lastMessagePreview = preview,
                createdAtMillis = existingSession?.createdAtMillis ?: now,
                updatedAtMillis = now
            )
        )

        val message = ChatMessageEntity(
            id = UUID.randomUUID().toString(),
            sessionId = sessionId,
            role = role,
            content = content,
            actionType = actionType,
            actionPayloadJson = actionPayloadJson,
            actionExecuted = false,
            createdAtMillis = now
        )
        chatDao.upsertMessage(message)
        return message
    }

    suspend fun markActionExecuted(messageId: String) {
        chatDao.markActionExecuted(messageId, true)
    }

    suspend fun renameSession(sessionId: String, newTitle: String) {
        if (newTitle.isNotBlank()) {
            chatDao.updateSessionTitle(sessionId, newTitle.trim().take(60), System.currentTimeMillis())
        }
    }

    suspend fun deleteSession(sessionId: String) {
        chatDao.deleteSessionById(sessionId)
    }

    suspend fun deleteAllSessions(userId: String) {
        chatDao.deleteAllSessionsForUser(userId)
    }
}
