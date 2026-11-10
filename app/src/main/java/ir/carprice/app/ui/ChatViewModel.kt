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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
    private val interpreter = ConversationInterpreter(parser)
    private var navigationVersion = 0L

    private fun persist(block: suspend () -> Unit) {
        persistenceScope.launch(start = CoroutineStart.UNDISPATCHED) {
            writes.withLock { block() }
        }
    }

    init {
        viewModelScope.launch {
            writes.withLock {
                if (!preferences.getBoolean("conversation_history_migrated", false)) {
                    repository.preservePreviousConversation()
                    preferences.edit().putBoolean("conversation_history_migrated", true).apply()
                }
            }
            _state.update { it.copy(loaded = true) }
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
        navigationVersion++
        val session = _state.value.session
        val parsed = interpreter.parse(value, session)
        val response = when {
            parsed.spec.car == null -> "نام دقیق خودرو را بنویس؛ مثلاً «پژو ۲۰۷ مدل ۱۴۰۰ اتوماتیک»."
            parsed.spec.year == null -> "سال ساخت خودرو را هم بنویس."
            parsed.changed.isEmpty() -> "از پیام، مشخصات مشخصی استخراج نشد. نام تیپ، سال، کارکرد یا وضعیت دقیق قطعه را بنویس."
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
        persist { repository.save(updated) }
    }

    fun calculate() {
        val session = _state.value.session
        if (_state.value.calculating || !session.spec.ready || !_state.value.loaded) return
        navigationVersion++
        _state.update { it.copy(calculating = true) }
        viewModelScope.launch {
            val price = try {
                repository.priceClient.getBasePrice(session.spec, session.messages.filter { it.role == "user" }.map { it.text })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                PriceResult(status = "unavailable", detail = "استعلام انجام نشد: ${e.javaClass.simpleName}")
            }
            val text = if (price.available) {
                "بازه قیمت از همراه مکانیک دریافت شد. جزئیات شرایط محاسبه را بررسی کن."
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
            persist { repository.recordAttempt(updated, price) }
        }
    }

    fun newChat() {
        if (_state.value.calculating || !_state.value.loaded) return
        navigationVersion++
        val session = ChatSession(UUID.randomUUID().toString())
        _state.update { it.copy(session = session) }
        persist { repository.save(session) }
    }

    fun openHistory(id: String) {
        if (_state.value.calculating || !_state.value.loaded) return
        val version = ++navigationVersion
        viewModelScope.launch {
            val copy = repository.reopenHistory(id) ?: return@launch
            if (version != navigationVersion || _state.value.calculating) return@launch
            _state.update { it.copy(session = copy) }
        }
    }

    fun deleteHistory(id: String) {
        navigationVersion++
        persist { repository.deleteHistory(id) }
    }

    class Factory(
        private val repository: ChatRepository,
        private val preferences: SharedPreferences
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            ChatViewModel(repository, preferences) as T
    }

    private companion object {
        val writes = Mutex()
        val persistenceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
