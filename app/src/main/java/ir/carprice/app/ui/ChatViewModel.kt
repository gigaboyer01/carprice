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
            parsed.choices.isNotEmpty() -> "این نام برای چند خودرو استفاده می‌شود. خودرو را انتخاب کن:"
            parsed.spec.car == null -> "نام دقیق خودرو را بنویس؛ مثلاً «پژو ۲۰۷ مدل ۱۴۰۰ اتوماتیک»."
            parsed.spec.year == null -> "سال ساخت خودرو را هم بنویس."
            parsed.changed.isEmpty() -> "از پیام، مشخصات مشخصی استخراج نشد. نام تیپ، سال، کارکرد یا وضعیت دقیق قطعه را بنویس."
            else -> "ثبت شد: ${parsed.changed.joinToString("، ")}. اطلاعات زیر را بررسی کن. برای تغییر هر بخش فقط یک پیام جدید بنویس."
        }
        val now = System.currentTimeMillis()
        val messages = session.messages + ChatMessage("user", value, now) +
            ChatMessage(
                role = if (parsed.choices.isNotEmpty()) "choice" else if (parsed.changed.isEmpty()) "assistant" else "spec",
                text = response + if (parsed.warnings.isEmpty()) "" else "\n" + parsed.warnings.joinToString(" "),
                at = now + 1,
                spec = if (parsed.changed.isEmpty() && parsed.choices.isEmpty()) null else parsed.spec,
                result = if (parsed.choices.isEmpty()) null else PriceResult(
                    status = "needs_choice", detail = "برای ادامه، مدل دقیق را انتخاب کن.",
                    choices = parsed.choices
                )
            )
        val updated = session.copy(spec = parsed.spec, messages = messages)
        _state.update { it.copy(session = updated) }
        persist { repository.save(updated) }
    }

    /** Applies a single explicitly selected, validated option and then retries pricing. */
    fun chooseOption(choice: PriceChoice) {
        if (_state.value.calculating || !_state.value.loaded) return
        val current = _state.value.session
        val before = current.spec
        val next: VehicleSpec = when (choice.kind) {
            "catalog" -> {
                val key = choice.value ?: return
                val source = if (before.carKey != null && before.carKey != key)
                    VehicleSpec() else before
                source.copy(
                    carKey = key,
                    modelId = null, typeId = null, brandSlug = null, modelSlug = null,
                    selectedModelName = null,
                    selectedBrandName = CarCatalog.byKey(key)?.brand,
                    notes = source.notes.filterNot { "نام خودرو مشترک" in it }
                )
            }
            "model" -> before.copy(
                modelId = choice.modelId ?: choice.id.takeIf { it > 0 } ?: return,
                typeId = null,
                selectedModelName = choice.label,
                selectedBrandName = choice.brand,
                brandSlug = choice.brandSlug,
                modelSlug = choice.modelSlug
            )
            "trim" -> before.copy(
                typeId = choice.id.takeIf { it > 0 } ?: return,
                trim = choice.label
            )
            "color" -> before.copy(color = choice.value ?: return)
            "overall" -> before.copy(overall = choice.value ?: return)
            "part" -> {
                val old = choice.part ?: return
                val state = before.parts[old] ?: return
                val newName = choice.value ?: return
                before.copy(
                    parts = (before.parts - old) + (newName to state),
                    notes = before.notes.filterNot { it.startsWith("محل دقیق") }
                )
            }
            else -> return
        }
        navigationVersion++
        val now = System.currentTimeMillis()
        val updated = current.copy(
            spec = next,
            messages = current.messages + ChatMessage("user", choice.label, now) +
                ChatMessage("assistant", "انتخاب شد: ${choice.label}" +
                    if (next.ready) "" else "؛ سال ساخت را هم بنویس.", now + 1)
        )
        _state.update { it.copy(session = updated) }
        persist { repository.save(updated) }
        if (next.ready) calculate()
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
            val text = when {
                price.available -> "بازه قیمت از همراه مکانیک دریافت شد. جزئیات شرایط محاسبه را بررسی کن."
                price.status == "needs_choice" -> "برای محاسبه، انتخاب دقیق‌تری لازم است."
                else -> "قیمت قابل ارائه نیست. ${price.detail}"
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

    fun deleteHistoryGroup(groupId: String) {
        navigationVersion++
        persist { repository.deleteHistoryGroup(groupId) }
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
