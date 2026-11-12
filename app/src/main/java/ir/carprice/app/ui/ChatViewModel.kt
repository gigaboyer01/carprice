package ir.carprice.app.ui

import android.content.SharedPreferences
import android.icu.util.Calendar as IcuCalendar
import android.icu.util.ULocale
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
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import java.util.Calendar

enum class YearCheck { IDLE, CHECKING, VALID, INVALID, UNAVAILABLE, CHOICE }

data class ChatUiState(
    val session: ChatSession = ChatSession(UUID.randomUUID().toString()),
    val history: List<HistoryEntity> = emptyList(),
    val calculating: Boolean = false,
    val parsing: Boolean = false,
    val yearCheck: YearCheck = YearCheck.IDLE,
    val darkMode: Boolean = false,
    val loaded: Boolean = false
) {
    val canCalculate: Boolean get() = loaded && !parsing && !calculating && session.spec.ready && yearCheck == YearCheck.VALID
}

class ChatViewModel(
    private val repository: ChatRepository,
    private val preferences: SharedPreferences,
    private val parser: PersianCarParser = PersianCarParser()
) : ViewModel() {
    private val _state = MutableStateFlow(ChatUiState(darkMode = preferences.getBoolean("dark", false)))
    val state: StateFlow<ChatUiState> = _state.asStateFlow()
    private val interpreter = ConversationInterpreter(parser)
    private var navigationVersion = 0L
    private var yearCheckVersion = 0L

    private fun applyDefaultMileage(spec: VehicleSpec): VehicleSpec = withDefaultMileage(
        spec,
        IcuCalendar.getInstance(ULocale.forLanguageTag("fa-IR-u-ca-persian")).get(IcuCalendar.YEAR),
        Calendar.getInstance().get(Calendar.YEAR)
    )

    private fun checkYear(session: ChatSession) {
        val spec = session.spec
        val version = ++yearCheckVersion
        if (!spec.ready) { _state.update { it.copy(yearCheck = YearCheck.IDLE) }; return }
        _state.update { state ->
            state.copy(yearCheck = YearCheck.CHECKING,
                session = state.session.copy(messages = state.session.messages.filterNot { it.role == "year_check" }))
        }
        viewModelScope.launch {
            val result = repository.priceClient.checkModelYear(spec, requireTrimChoice = true)
            val current = _state.value.session
            if (version != yearCheckVersion || current.id != session.id || current.spec.carKey != spec.carKey ||
                current.spec.year != spec.year || current.spec.modelId != spec.modelId ||
                current.spec.typeId != spec.typeId || current.spec.trim != spec.trim) return@launch
            if (result == null) { _state.update { it.copy(yearCheck = YearCheck.VALID) }; return@launch }
            _state.update { it.copy(yearCheck = when {
                result.choices.isNotEmpty() -> YearCheck.CHOICE
                result.status == "model_year_missing" -> YearCheck.INVALID
                else -> YearCheck.UNAVAILABLE
            }) }
            val message = ChatMessage("year_check", "", spec = current.spec, result = result)
            val updated = current.copy(messages = current.messages + message)
            _state.update { it.copy(session = updated) }
            persist { repository.save(updated) }
        }
    }

    fun retryYearCheck() {
        val current = _state.value.session
        val updated = current.copy(messages = current.messages.filterNot { it.role == "year_check" && it.spec == current.spec })
        _state.update { it.copy(session = updated) }
        checkYear(updated)
    }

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
        if (value.isEmpty() || _state.value.calculating || _state.value.parsing || !_state.value.loaded) return
        navigationVersion++
        val session = _state.value.session
        val previousCheck = _state.value.yearCheck
        if (previousCheck == YearCheck.CHECKING) yearCheckVersion++
        val now = System.currentTimeMillis()
        val pending = session.copy(messages = session.messages + ChatMessage("user", value, now))
        _state.update { it.copy(session = pending, parsing = true, yearCheck = if (previousCheck == YearCheck.CHECKING) YearCheck.IDLE else previousCheck) }
        persist { repository.save(pending) }
        viewModelScope.launch {
        val parsed = try {
            withContext(Dispatchers.Default) { interpreter.parse(value, session) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            val failed = pending.copy(messages = pending.messages + ChatMessage("assistant", "بررسی پیام انجام نشد؛ لطفاً دوباره تلاش کن."))
            _state.update { it.copy(session = failed, parsing = false) }
            persist { repository.save(failed) }
            if (previousCheck == YearCheck.CHECKING) checkYear(failed)
            return@launch
        }
        val invalidMileage = parsed.warnings.any { it.startsWith("کارکرد نامعتبر") }
        val spec = if (invalidMileage) {
            if (parsed.spec.mileageIsDefault) parsed.spec.copy(mileage = null, mileageIsDefault = false) else parsed.spec
        } else applyDefaultMileage(parsed.spec)
        val response = when {
            parsed.choices.any { it.kind == "part" || it.kind == "clearpart" || it.kind == "count_part" } ->
                "محل دقیق قطعه را از گزینه‌ها انتخاب کن:"
            parsed.choices.isNotEmpty() -> "مدل دقیق خودرو را از گزینه‌ها انتخاب کن:"
            parsed.spec.car == null -> "نام دقیق خودرو را بنویس؛ مثلاً «پژو ۲۰۷ مدل ۱۴۰۰ اتوماتیک»."
            parsed.spec.trim.isNullOrBlank() && parsed.spec.typeId == null && parsed.spec.year == null ->
                "ابتدا تیپ خودرو را بنویس (مثلاً «تیپ: LX»)؛ سپس سال ساخت را مشخص کن."
            parsed.spec.year == null -> "سال ساخت خودرو را بنویس."
            parsed.changed.contains("وضعیت بدنه") && spec.parts == session.spec.parts &&
                spec.overall == session.spec.overall ->
                "این قطعه وضعیت آسیب ثبت‌شده‌ای ندارد؛ آیتم جدیدی به فهرست بدنه اضافه نشد."
            parsed.changed.isEmpty() -> "از پیام، مشخصات مشخصی استخراج نشد. نام تیپ، سال، کارکرد یا وضعیت دقیق قطعه را بنویس."
            else -> "ثبت شد: ${parsed.changed.joinToString("، ")}. اطلاعات زیر را بررسی کن. برای تغییر هر بخش فقط یک پیام جدید بنویس."
        }
        val messages = pending.messages +
            ChatMessage(
                role = if (parsed.choices.isNotEmpty()) "choice" else if (parsed.changed.isEmpty()) "assistant" else "spec",
                text = response + (if (parsed.warnings.isEmpty()) "" else "\n" + parsed.warnings.joinToString(" ")) +
                    (if (spec.mileageIsDefault && (spec.mileage != session.spec.mileage || !session.spec.mileageIsDefault))
                        "\nکارکرد پیش‌فرض ${formatMoney(spec.mileage!!)} کیلومتر، بر اساس سالانه ۳۰ هزار کیلومتر در نظر گرفته شد." else ""),
                at = now + 1,
                spec = if (parsed.changed.isEmpty() && parsed.choices.isEmpty()) null else spec,
                result = if (parsed.choices.isEmpty()) null else PriceResult(
                    status = "needs_choice", detail = "برای ادامه، مدل دقیق را انتخاب کن.",
                    choices = parsed.choices
                )
            )
        val updated = pending.copy(spec = spec, messages = messages)
        _state.update { it.copy(session = updated, parsing = false) }
        persist { repository.save(updated) }
        if (session.spec.carKey != updated.spec.carKey || session.spec.year != updated.spec.year ||
            session.spec.modelId != updated.spec.modelId || session.spec.trim != updated.spec.trim ||
            session.spec.typeId != updated.spec.typeId || previousCheck == YearCheck.CHECKING) checkYear(updated)
        }
    }

    /** Applies a single explicitly selected, validated option and then retries pricing. */
    fun chooseOption(choice: PriceChoice) {
        if (_state.value.calculating || _state.value.parsing || !_state.value.loaded) return
        val current = _state.value.session
        val before = current.spec
        val selected: VehicleSpec = when (choice.kind) {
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
            "year" -> before.copy(year = choice.value?.toIntOrNull() ?: return, typeId = null)
            "color" -> before.copy(color = choice.value ?: return)
            "overall" -> before.copy(overall = choice.value ?: return)
            "clearpart" -> before.copy(
                parts = before.parts - (choice.part ?: return),
                chassisSeverities = before.chassisSeverities - choice.part,
                notes = before.notes.filterNot { it.startsWith("برای حذف وضعیت قبلی") }
            )
            "chassis_severity" -> {
                val part = choice.part ?: return
                if (before.parts[part] != PartState.HIT) return
                val severity = runCatching { ChassisDamageSeverity.valueOf(choice.value ?: "") }.getOrNull() ?: return
                before.copy(chassisSeverities = before.chassisSeverities + (part to severity))
            }
            "count_part" -> BodyDamageResolver.select(before, choice) ?: return
            "part" -> {
                val old = choice.part ?: return
                val state = before.parts[old] ?: return
                val newName = choice.value ?: return
                before.copy(
                    parts = (before.parts - old) + (newName to state),
                    chassisSeverities = (before.chassisSeverities - old) + listOfNotNull(before.chassisSeverities[old]?.let { newName to it }),
                    notes = before.notes.filterNot { it.startsWith("محل دقیق") }
                )
            }
            else -> return
        }
        val next = applyDefaultMileage(selected)
        val nextChoices = BodyDamageResolver.choices(next)
        navigationVersion++
        val now = System.currentTimeMillis()
        val updated = current.copy(
            spec = next,
            messages = current.messages + ChatMessage("user", choice.label, now) +
                ChatMessage(
                    role = if (nextChoices.isEmpty()) "spec" else "choice",
                    text = "انتخاب شد: ${choice.label}" +
                        if (nextChoices.isNotEmpty()) "؛ محل قطعه بعدی را مشخص کن."
                        else if (next.ready) "" else "؛ سال ساخت را هم بنویس.",
                    at = now + 1,
                    spec = next,
                    result = if (nextChoices.isEmpty()) null else PriceResult(
                        status = "needs_choice", detail = "محل قطعه بعدی را انتخاب کن.", choices = nextChoices
                    )
                )
        )
        _state.update { it.copy(session = updated) }
        persist { repository.save(updated) }
        if (before.carKey != next.carKey || before.year != next.year || before.modelId != next.modelId ||
            before.trim != next.trim || before.typeId != next.typeId) checkYear(updated)
    }

    fun calculate() {
        val session = _state.value.session
        if (!_state.value.canCalculate) return
        navigationVersion++
        val last = session.messages.lastOrNull()
        val retrying = last?.role == "estimate" && last.spec == session.spec &&
            last.result?.let { !it.available && it.status != "needs_choice" } == true
        val activeSession = if (retrying) session.copy(messages = session.messages.dropLast(1)) else session
        _state.update { it.copy(session = activeSession, calculating = true) }
        viewModelScope.launch {
            val price = try {
                repository.priceClient.getBasePrice(session.spec, session.messages.filter { it.role == "user" }.map { it.text })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                PriceResult(status = "unavailable", detail = "استعلام انجام نشد: ${e.javaClass.simpleName}")
            }
            val text = when {
                price.available -> ""
                price.status == "needs_choice" -> "برای محاسبه، انتخاب دقیق‌تری لازم است."
                else -> "قیمت قابل ارائه نیست. ${price.detail}"
            }
            val message = ChatMessage(
                role = "estimate", text = text, at = System.currentTimeMillis(),
                spec = session.spec, result = price
            )
            val current = _state.value.session
            val updated = current.copy(messages = current.messages + message)
            _state.update { it.copy(session = updated, calculating = false) }
            // Always snapshot each calculation attempt: even unsuccessful attempts are auditable.
            persist { repository.recordAttempt(updated, price) }
        }
    }

    fun newChat() {
        if (_state.value.calculating || _state.value.parsing || !_state.value.loaded) return
        navigationVersion++
        val session = ChatSession(UUID.randomUUID().toString())
        yearCheckVersion++
        _state.update { it.copy(session = session, yearCheck = YearCheck.IDLE) }
        persist { repository.save(session) }
    }

    fun openHistory(id: String) {
        if (_state.value.calculating || _state.value.parsing || !_state.value.loaded) return
        val version = ++navigationVersion
        viewModelScope.launch {
            val copy = repository.reopenHistory(id) ?: return@launch
            if (version != navigationVersion || _state.value.calculating) return@launch
            _state.update { it.copy(session = copy, yearCheck = YearCheck.IDLE) }
            checkYear(copy)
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
