package com.louay.storepos.ui.assistant

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.louay.storepos.data.ai.AiReadTools
import com.louay.storepos.data.ai.GeminiClient
import com.louay.storepos.data.session.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** One chat bubble. Session-scoped only — chat is NEVER persisted (spec §8 W1.5). */
data class ChatMessage(
    val fromUser: Boolean,
    val text: String,
    val isError: Boolean = false
)

/** Chat screen state: setup facts + the live conversation. */
data class AssistantUiState(
    val enabled: Boolean = false,
    val hasKey: Boolean = false,
    val model: String = SettingsRepository.DEFAULT_AI_MODEL,
    val requestsToday: Int = 0,
    val messages: List<ChatMessage> = emptyList(),
    val sending: Boolean = false,
    /**
     * 1.4-dev.2: the model that actually served the last answer when
     * it DIFFERS from the selected [model] (fallback chain stepped
     * in); null when the selected model answered — the screen shows
     * its «أجاب: …» caption only from this field, so a healthy
     * conversation is never spammed with it.
     */
    val servedModel: String? = null
)

/**
 * Chat state holder for the AI assistant (Wave 1). Holds the whole
 * conversation in memory for the screen's lifetime only; leaving the
 * screen (or process death) drops it — by spec, Wave 1 persists NO
 * chat anywhere. The send path builds the Gemini history from the
 * visible bubbles (errors excluded), runs the function-calling loop
 * with the read tools, and appends the answer or a mapped Arabic error.
 */
class AssistantViewModel(
    private val geminiClient: GeminiClient,
    private val tools: AiReadTools,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    private val _state = MutableStateFlow(AssistantUiState())
    val state: StateFlow<AssistantUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            settingsRepository.aiEnabled.collect { enabled ->
                _state.value = _state.value.copy(enabled = enabled)
            }
        }
        viewModelScope.launch {
            settingsRepository.aiApiKey.collect { key ->
                _state.value = _state.value.copy(hasKey = key.isNotBlank())
            }
        }
        viewModelScope.launch {
            settingsRepository.aiModel.collect { model ->
                _state.value = _state.value.copy(model = model)
            }
        }
        viewModelScope.launch {
            settingsRepository.aiRequestsToday.collect { count ->
                _state.value = _state.value.copy(requestsToday = count)
            }
        }
    }

    /** Sends one user command through the Gemini function-calling loop. */
    fun send(text: String) {
        val command = text.trim()
        if (command.isBlank() || _state.value.sending) return
        _state.value = _state.value.copy(
            messages = _state.value.messages + ChatMessage(fromUser = true, text = command),
            sending = true
        )
        viewModelScope.launch {
            try {
                val key = settingsRepository.aiApiKey.first()
                if (key.isBlank()) {
                    appendError("لم يُدخل مفتاح Gemini بعد — افتح الإعدادات ← المساعد الذكي وألصق مفتاحك.")
                    return@launch
                }
                val model = settingsRepository.aiModel.first()
                val history = _state.value.messages
                    .dropLast(1) // the just-added user bubble is sent as userText
                    .filter { !it.isError }
                    .takeLast(12)
                    .map {
                        GeminiClient.Turn(
                            role = if (it.fromUser) GeminiClient.Turn.ROLE_USER
                            else GeminiClient.Turn.ROLE_MODEL,
                            text = it.text
                        )
                    }
                val result = geminiClient.runConversation(
                    apiKey = key,
                    model = model,
                    systemInstruction = tools.systemInstruction(),
                    history = history,
                    userText = command,
                    tools = tools.declarations(),
                    onRequest = { settingsRepository.incrementAiRequestCount() },
                    toolExecutor = { name, args -> tools.execute(name, args) }
                )
                _state.value = _state.value.copy(
                    messages = _state.value.messages +
                        ChatMessage(fromUser = false, text = result.text),
                    sending = false,
                    // Caption-worthy only when a fallback model served.
                    servedModel = result.servedModel.takeIf { it != model }
                )
            } catch (e: GeminiClient.GeminiException) {
                appendError(e.message ?: "حدث خطأ — حاول مجددًا")
            } catch (e: Exception) {
                appendError("حدث خطأ غير متوقع — تحقق من الإنترنت وحاول مجددًا")
            }
        }
    }

    private fun appendError(message: String) {
        _state.value = _state.value.copy(
            messages = _state.value.messages + ChatMessage(
                fromUser = false, text = message, isError = true
            ),
            sending = false
        )
    }

    /** Clears the in-memory conversation (nothing was ever persisted). */
    fun clearChat() {
        if (_state.value.sending) return
        _state.value = _state.value.copy(messages = emptyList(), servedModel = null)
    }
}
