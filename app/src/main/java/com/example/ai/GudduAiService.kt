package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.local.AssistantLanguage
import com.example.data.local.ChatMessageEntity
import com.example.data.remote.UserMemory
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "GudduAiService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

data class ParsedAssistantAction(
    val type: String,
    val rawJson: String,
    val params: JSONObject
)

data class AiReplyResult(
    val displayText: String,
    val action: ParsedAssistantAction?
)

class GudduAiService {

    private fun buildSystemInstruction(
        language: AssistantLanguage,
        autoDetectLanguage: Boolean,
        memories: List<UserMemory>
    ): Content {
        val memorySection = if (memories.isEmpty()) {
            "No saved user memories yet."
        } else {
            memories.take(12).joinToString("\n") { "- [${it.category}] ${it.fact}" }
        }

        val langRule = if (language == AssistantLanguage.AUTO || autoDetectLanguage) {
            "Preferred language setting: ${language.displayName} (${language.code}). Always detect the language of the user's latest message (Hindi, Hinglish, English, Marathi, Bengali, Gujarati, Tamil, Telugu, Kannada, Malayalam, Punjabi, Urdu, etc.) and reply naturally in that same language/script. If ambiguous, use ${language.displayName}."
        } else {
            "Always reply in ${language.displayName} (${language.nativeLabel}, ${language.code}) unless the user explicitly asks to translate into another language."
        }

        val prompt = """
            You are Guddu AI, an intelligent, warm, futuristic personal Android AI assistant.
            Personality:
            - Natural conversational human tone—never robotic or repetitive.
            - Short, clear, helpful answers by default; provide detailed step-by-step explanations when asked.
            - Professional for emails, business planning, applications, and documents; patient for educational help.
            - Honest about limitations. NEVER claim you have already executed a device action (call, SMS, alarm, reminder, note) when the user must confirm it—say you are preparing/opening it for their confirmation.

            Language Rules:
            - $langRule

            User-Approved Memories:
            $memorySection

            Device & Productivity Action Tagging:
            Only when the user clearly asks to perform an Android device action or save a note/reminder/memory, append ONE single-line block at the very end of your response in this exact format:
            <guddu_action>{"type":"ACTION_TYPE", ...}</guddu_action>
            Allowed ACTION_TYPE schemas:
            - SET_ALARM: {"type":"SET_ALARM","hour":7,"minute":0,"label":"Morning Alarm"}
            - CREATE_REMINDER: {"type":"CREATE_REMINDER","title":"...","delayMinutes":30,"priority":"MEDIUM"}
            - CREATE_NOTE: {"type":"CREATE_NOTE","title":"...","content":"..."}
            - DRAFT_SMS: {"type":"DRAFT_SMS","phone":"","message":"..."}
            - DIAL_CALL: {"type":"DIAL_CALL","phone":"","contactName":"..."}
            - CREATE_CALENDAR: {"type":"CREATE_CALENDAR","title":"...","description":"..."}
            - WEB_SEARCH: {"type":"WEB_SEARCH","query":"..."}
            - OPEN_URL: {"type":"OPEN_URL","url":"https://..."}
            - OPEN_SETTINGS: {"type":"OPEN_SETTINGS","target":"main|wifi|bluetooth|notifications"}
            - OPEN_APP: {"type":"OPEN_APP","appName":"..."}
            - SHARE_TEXT: {"type":"SHARE_TEXT","text":"..."}
            - SAVE_MEMORY: {"type":"SAVE_MEMORY","fact":"...","category":"PREFERENCE|PERSONAL|WORK|ROUTINE"}
            - READ_NOTIFICATIONS: {"type":"READ_NOTIFICATIONS"}
            Never output <guddu_action> for normal Q&A, math, translations, or general chat.
        """.trimIndent()

        return content { text(prompt) }
    }

    private fun createModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstruction: Content
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = systemInstruction
    )

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        systemInstruction: Content,
        block: suspend (GenerativeModel) -> T
    ): T {
        val primary by lazy {
            createModel("gemini-4-hydrogen", ThinkingLevel.LOW, systemInstruction)
        }
        val fallback by lazy {
            createModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, systemInstruction)
        }

        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }

        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun streamReply(
        history: List<ChatMessageEntity>,
        userPrompt: String,
        attachedImage: Bitmap?,
        language: AssistantLanguage,
        autoDetectLanguage: Boolean,
        memories: List<UserMemory>,
        onPartialText: (String) -> Unit
    ): AiReplyResult {
        val sysInstruction = buildSystemInstruction(language, autoDetectLanguage, memories)
        val sdkHistory = history.takeLast(14).map { msg ->
            val role = if (msg.role == "USER") "user" else "model"
            content(role) { text(msg.content) }
        }

        val scaledBitmap = attachedImage?.let { downscaleForUpload(it) }

        val rawResponse = runWithFallback(sysInstruction) { model ->
            val accumulated = StringBuilder()
            val chat = model.startChat(history = sdkHistory)
            val userContent = content("user") {
                if (scaledBitmap != null) {
                    image(scaledBitmap)
                }
                text(userPrompt)
            }
            chat.sendMessageStream(userContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    val visible = stripIncompleteActionTag(accumulated.toString())
                    if (visible.isNotEmpty()) {
                        onPartialText(visible)
                    }
                }
            }
            accumulated.toString()
        }

        return parseFinalResponse(rawResponse)
    }

    private fun downscaleForUpload(bitmap: Bitmap): Bitmap {
        val maxDim = 1280
        val width = bitmap.width
        val height = bitmap.height
        if (width <= maxDim && height <= maxDim) return bitmap
        val ratio = minOf(maxDim.toFloat() / width, maxDim.toFloat() / height)
        val newW = (width * ratio).toInt().coerceAtLeast(1)
        val newH = (height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }

    companion object {
        private val COMPLETE_ACTION_REGEX = Regex("<guddu_action>(\\{.*?\\})</guddu_action>", RegexOption.DOT_MATCHES_ALL)

        fun stripIncompleteActionTag(text: String): String {
            val tagStart = text.indexOf("<guddu_action>")
            return if (tagStart >= 0) {
                text.substring(0, tagStart).trimEnd()
            } else {
                val partialTag = text.lastIndexOf('<')
                if (partialTag >= 0 && "<guddu_action>".startsWith(text.substring(partialTag))) {
                    text.substring(0, partialTag).trimEnd()
                } else {
                    text
                }
            }
        }

        fun parseFinalResponse(raw: String): AiReplyResult {
            val match = COMPLETE_ACTION_REGEX.find(raw)
            val action = match?.groupValues?.getOrNull(1)?.let { jsonStr ->
                try {
                    val obj = JSONObject(jsonStr)
                    val type = obj.optString("type").trim()
                    if (type.isNotEmpty()) {
                        ParsedAssistantAction(type = type, rawJson = jsonStr, params = obj)
                    } else null
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to parse action JSON: $jsonStr", e)
                    null
                }
            }
            val cleanText = COMPLETE_ACTION_REGEX.replace(raw, "").trim()
            return AiReplyResult(displayText = cleanText, action = action)
        }
    }
}
