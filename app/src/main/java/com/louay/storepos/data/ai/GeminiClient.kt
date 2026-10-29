package com.louay.storepos.data.ai

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Minimal Google Gemini client (AI assistant Wave 1, spec 2026-10-30)
 * over HttpURLConnection + org.json — zero new dependencies, the same
 * discipline as data.cloud.TelegramClient. Every call uses the OWNER's
 * own Gemini API key (BYOK: he creates it free in Google AI Studio and
 * pastes it in Settings); the app ships with NO embedded key, and the
 * key is sent only to generativelanguage.googleapis.com.
 *
 * Wave 1 surface: [testConnection] (one real minimal generateContent
 * call) and [runConversation] — a multi-step function-calling loop
 * (max [MAX_STEPS] HTTP rounds per user command) where the caller
 * supplies the read-tool executor. Write tools do not exist yet.
 */
class GeminiClient {

    /** Failure kinds the UI maps to specific Arabic guidance. */
    enum class Kind { INVALID_KEY, QUOTA, NETWORK, HTTP, BAD_RESPONSE }

    class GeminiException(val kind: Kind, message: String) : Exception(message)

    /** One conversation turn kept by the chat ViewModel (session only, never persisted). */
    data class Turn(val role: String, val text: String) {
        companion object {
            const val ROLE_USER = "user"
            const val ROLE_MODEL = "model"
        }
    }

    companion object {
        /** Hard cap on HTTP rounds for ONE user command (spec §2). */
        const val MAX_STEPS = 6

        private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
    }

    private fun endpoint(model: String): String =
        "$BASE_URL/${model.trim()}:generateContent"

    /** Reads a connection's body on success or error, never throwing on the read itself. */
    private fun readBody(conn: HttpURLConnection): String {
        val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
        return runCatching { stream?.bufferedReader(Charsets.UTF_8)?.readText() }.getOrNull() ?: ""
    }

    /**
     * ONE raw generateContent POST. [onRequest] fires immediately before
     * the network write so the caller can count the request against the
     * daily quota display (failed attempts count too — Google counts
     * them). Throws [GeminiException] with an Arabic, owner-facing
     * message for every failure mode.
     */
    private suspend fun postGenerate(
        apiKey: String,
        model: String,
        body: JSONObject,
        onRequest: suspend () -> Unit
    ): JSONObject = withContext(Dispatchers.IO) {
        onRequest()
        val conn = (URL(endpoint(model)).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 60_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("x-goog-api-key", apiKey)
        }
        try {
            try {
                conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            } catch (e: IOException) {
                throw GeminiException(
                    Kind.NETWORK,
                    "تعذّر الاتصال بخوادم Google — تحقق من الإنترنت وحاول مجددًا"
                )
            }
            val code = conn.responseCode
            val text = readBody(conn)
            if (code !in 200..299) throw mapHttpError(code, text)
            runCatching { JSONObject(text) }.getOrElse {
                throw GeminiException(Kind.BAD_RESPONSE, "وصل ردّ غير مفهوم من Gemini — حاول مجددًا")
            }
        } finally {
            conn.disconnect()
        }
    }

    /** Maps an HTTP failure to the Arabic guidance the owner can act on. */
    private fun mapHttpError(code: Int, body: String): GeminiException {
        val apiMessage = runCatching {
            JSONObject(body).optJSONObject("error")?.optString("message").orEmpty()
        }.getOrDefault("")
        val apiStatus = runCatching {
            JSONObject(body).optJSONObject("error")?.optString("status").orEmpty()
        }.getOrDefault("")
        return when {
            code == 429 || apiStatus == "RESOURCE_EXHAUSTED" -> GeminiException(
                Kind.QUOTA,
                "تم تجاوز حصة Gemini المجانية لهذا اليوم (429). تعود الحصة تلقائيًا في اليوم التالي — أو بدّل النموذج من الإعدادات المتقدمة."
            )
            code == 400 && (apiMessage.contains("API key not valid", ignoreCase = true) ||
                apiStatus == "INVALID_ARGUMENT" && apiMessage.contains("key", ignoreCase = true)) ->
                GeminiException(
                    Kind.INVALID_KEY,
                    "المفتاح غير صالح — غالبًا نُسخ ناقصًا أو فيه فراغ. أعد نسخه من Google AI Studio والصقه من جديد."
                )
            code == 401 || code == 403 || apiStatus == "PERMISSION_DENIED" -> GeminiException(
                Kind.INVALID_KEY,
                "المفتاح مرفوض من Google (صلاحيات). تأكد أن المفتاح من Google AI Studio وأنه مفعّل."
            )
            code == 404 -> GeminiException(
                Kind.HTTP,
                "النموذج المحدد غير موجود أو غير متاح لهذا المفتاح — جرّب النموذج الافتراضي من الإعدادات."
            )
            else -> GeminiException(
                Kind.HTTP,
                "خطأ من Gemini (HTTP $code)${if (apiMessage.isNotBlank()) ": $apiMessage" else ""}"
            )
        }
    }

    /**
     * The Settings «اختبار الاتصال» proof: a REAL minimal generateContent
     * round-trip with the given key/model. Returns the model's short
     * reply on success; throws [GeminiException] otherwise.
     */
    suspend fun testConnection(
        apiKey: String,
        model: String,
        onRequest: suspend () -> Unit = {}
    ): String {
        val body = JSONObject().apply {
            put("contents", JSONArray().put(
                JSONObject()
                    .put("role", "user")
                    .put("parts", JSONArray().put(JSONObject().put("text", "قل: جاهز")))
            ))
            put("generationConfig", JSONObject().put("maxOutputTokens", 32))
        }
        val root = postGenerate(apiKey, model, body, onRequest)
        return extractText(root).ifBlank { "جاهز" }
    }

    /** Concatenated text parts of the first candidate ("" when none). */
    private fun extractText(root: JSONObject): String {
        val parts = root.optJSONArray("candidates")
            ?.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts") ?: return ""
        val out = StringBuilder()
        for (i in 0 until parts.length()) {
            val part = parts.optJSONObject(i) ?: continue
            if (part.has("text")) {
                if (out.isNotEmpty()) out.append('\n')
                out.append(part.optString("text"))
            }
        }
        return out.toString().trim()
    }

    /**
     * Runs one user command through the function-calling loop:
     * the model may call read tools (executed locally by [toolExecutor],
     * whose JSON result is fed back verbatim) up to [MAX_STEPS] rounds,
     * then must answer in text. [history] is the prior chat (oldest
     * first, user/model turns); [userText] is the new command. Returns
     * the final Arabic answer text.
     */
    suspend fun runConversation(
        apiKey: String,
        model: String,
        systemInstruction: String,
        history: List<Turn>,
        userText: String,
        tools: JSONArray,
        onRequest: suspend () -> Unit = {},
        toolExecutor: suspend (name: String, args: JSONObject) -> JSONObject
    ): String {
        val contents = JSONArray()
        for (turn in history) {
            contents.put(
                JSONObject()
                    .put("role", turn.role)
                    .put("parts", JSONArray().put(JSONObject().put("text", turn.text)))
            )
        }
        contents.put(
            JSONObject()
                .put("role", Turn.ROLE_USER)
                .put("parts", JSONArray().put(JSONObject().put("text", userText)))
        )

        var step = 0
        while (true) {
            step++
            val body = JSONObject().apply {
                put("systemInstruction", JSONObject().put(
                    "parts", JSONArray().put(JSONObject().put("text", systemInstruction))
                ))
                put("contents", contents)
                put("tools", JSONArray().put(JSONObject().put("functionDeclarations", tools)))
            }
            val root = postGenerate(apiKey, model, body, onRequest)
            val candidate = root.optJSONArray("candidates")?.optJSONObject(0)
                ?: throw GeminiException(Kind.BAD_RESPONSE, "ردّ فارغ من Gemini — حاول مجددًا")
            val content = candidate.optJSONObject("content")
                ?: throw GeminiException(Kind.BAD_RESPONSE, "ردّ غير مكتمل من Gemini — حاول مجددًا")
            val parts = content.optJSONArray("parts") ?: JSONArray()

            // Collect this round's function calls (if any).
            val calls = ArrayList<Pair<String, JSONObject>>()
            for (i in 0 until parts.length()) {
                val call = parts.optJSONObject(i)?.optJSONObject("functionCall") ?: continue
                val name = call.optString("name")
                if (name.isNotBlank()) calls.add(name to (call.optJSONObject("args") ?: JSONObject()))
            }

            if (calls.isEmpty()) {
                val text = extractText(root)
                if (text.isBlank()) {
                    throw GeminiException(Kind.BAD_RESPONSE, "لم يصل نصّ في ردّ Gemini — حاول مجددًا")
                }
                return text
            }
            if (step >= MAX_STEPS) {
                throw GeminiException(
                    Kind.BAD_RESPONSE,
                    "الأمر احتاج خطوات أكثر من المسموح — قسّمه إلى سؤالين أبسط وحاول مجددًا"
                )
            }

            // Echo the model's function-call turn back, then answer every
            // call with a functionResponse part (role "user", the shape
            // the Gemini API expects from clients).
            contents.put(content)
            val responseParts = JSONArray()
            for ((name, args) in calls) {
                val result = runCatching { toolExecutor(name, args) }.getOrElse { e ->
                    JSONObject()
                        .put("error", e.message ?: "فشل تنفيذ الأداة")
                        .put("tool", name)
                }
                responseParts.put(
                    JSONObject().put(
                        "functionResponse",
                        JSONObject().put("name", name).put("response", result)
                    )
                )
            }
            contents.put(JSONObject().put("role", Turn.ROLE_USER).put("parts", responseParts))
        }
    }
}
