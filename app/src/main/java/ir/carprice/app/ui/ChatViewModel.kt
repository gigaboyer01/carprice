package ir.carprice.app.ui

import android.content.SharedPreferences
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import ir.carprice.app.data.ChatRepository
import ir.carprice.app.data.HistoryEntity
import ir.carprice.app.domain.*
import ir.carprice.app.nlp.PersianCarParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class ChatUiState(
    val session: ChatSession = ChatSession(UUID.randomUUID().toString()),
    val history: List<HistoryEntity> = emptyList(),
    val calculating: Boolean = false,
    val darkMode: Boolean = false,
    val loaded: Boolean = false
)

class ChatViewModel(
    private val repository: ChatRepository,
    private val preferences: SharedPreferences,
    private val parser: PersianCarParser = PersianCarParser()
) : ViewModel() {
    private val _state = MutableStateFlow(ChatUiState(darkMode = preferences.getBoolean("dark", false)))
    val state: StateFlow<ChatUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val latest = repository.restoreLatest()
            _state.update { s ->
                if (!s.loaded && latest != null) s.copy(session = latest, loaded = true)
                else s.copy(loaded = true)
            }
        }
        viewModelScope.launch {
            repository.observeHistory().collect { rows ->
                _state.update { it.copy(history = rows) }
            }
        }
    }

    fun toggleTheme() {
        val next = !_state.value.darkMode
        preferences.edit().putBoolean("dark", next).apply()
        _state.update { it.copy(darkMode = next) }
    }

    fun send(text: String) {
        val value = text.trim()
        if (value.isEmpty() || _state.value.calculating || !_state.value.loaded) return
        val session = _state.value.session
        val parsed = parser.parse(value, session.spec)
        val response = when {
            parsed.changed.isEmpty() -> "از پیام، مشخصات مشخصی استخراج نشد. مثلاً بنویس: «سراتو سایپا مدل ۹۷ اتومات آپشنال، ۸۰ هزار کار، سفید»."
            else -> "ثبت شد: ${parsed.changed.joinToString("، ")}. اطلاعات زیر را بررسی کن. برای تغییر هر بخش فقط یک پیام جدید بنویس."
        }
        val now = System.currentTimeMillis()
        val messages = session.messages + ChatMessage("user", value, now) +
            ChatMessage(
                role = if (parsed.changed.isEmpty()) "assistant" else "spec",
                text = response + if (parsed.warnings.isEmpty()) "" else "\n" + parsed.warnings.joinToString(" "),
                at = now + 1,
                spec = if (parsed.changed.isEmpty()) null else parsed.spec
            )
        val updated = session.copy(spec = parsed.spec, messages = messages)
        _state.update { it.copy(session = updated) }
        viewModelScope.launch { repository.save(updated) }
    }

    fun calculate() {
        val session = _state.value.session
        if (_state.value.calculating || !session.spec.ready || !_state.value.loaded) return
        _state.update { it.copy(calculating = true) }
        viewModelScope.launch {
            val price = try {
                repository.priceClient.getBasePrice(session.spec)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                PriceResult(status = "unavailable", detail = "استعلام انجام نشد: ${e.javaClass.simpleName}")
            }
            val text = if (price.available) {
                "بازه قیمت پایه دریافت شد. این عدد هنوز وضعیت بدنه، رنگ و کیلومتر را اعمال نمی‌کند."
            } else {
                "قیمت قابل ارائه نیست. ${price.detail}"
            }
            val message = ChatMessage(
                role = "estimate", text = text, at = System.currentTimeMillis(),
                spec = session.spec, result = price
            )
            val updated = session.copy(messages = session.messages + message)
            _state.update { it.copy(session = updated, calculating = false) }
            // Always snapshot each calculation attempt: even unsuccessful attempts are auditable.
            repository.save(updated)
            repository.recordAttempt(updated, price)
        }
    }

    fun newChat() {
        if (_state.value.calculating) return
        val session = ChatSession(UUID.randomUUID().toString())
        _state.update { it.copy(session = session) }
        viewModelScope.launch { repository.save(session) }
    }

    fun openHistory(id: String) {
        if (_state.value.calculating) return
        viewModelScope.launch {
            val copy = repository.reopenHistory(id) ?: return@launch
            _state.update { it.copy(session = copy) }
            repository.save(copy)
        }
    }

    fun deleteHistory(id: String) {
        viewModelScope.launch { repository.deleteHistory(id) }
    }

    class Factory(
        private val repository: ChatRepository,
        private val preferences: SharedPreferences
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            ChatViewModel(repository, preferences) as T
    }
}
