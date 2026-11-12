package ir.carprice.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.platform.LocalDensity
import ir.carprice.app.data.HistoryEntity
import ir.carprice.app.R
import ir.carprice.app.BuildConfig
import ir.carprice.app.domain.*
import ir.carprice.app.theme.ChatInputDark
import ir.carprice.app.theme.ChatInputLight
import kotlinx.coroutines.launch
import android.icu.util.Calendar as IcuCalendar
import android.icu.util.ULocale
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChatScreen(viewModel: ChatViewModel, state: ChatUiState) {
    val drawer = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val expandedResults = remember(state.session.id) { mutableStateMapOf<String, Boolean>() }
    val density = LocalDensity.current
    val imeBottom = WindowInsets.ime.getBottom(density)
    val imeSource = WindowInsets.imeAnimationSource.getBottom(density)
    val imeTarget = WindowInsets.imeAnimationTarget.getBottom(density)
    val measuredImePeak = maxOf(imeBottom, imeSource, imeTarget)
    val examplesProgress = if (measuredImePeak == 0) 1f else
        (1f - imeBottom.toFloat() / measuredImePeak).coerceIn(0f, 1f)
    val imeVisible = imeBottom > 0

    BackHandler(enabled = drawer.isOpen) { scope.launch { drawer.close() } }

    LaunchedEffect(state.session.id, state.session.messages.size, state.calculating, imeVisible) {
        if (state.session.messages.isNotEmpty()) {
            val hasLoading = state.calculating ||
                (state.parsing && state.session.messages.none { it.role == "spec" })
            val lastIndex = state.session.messages.lastIndex + if (hasLoading) 1 else 0
            withFrameNanos { }
            listState.animateScrollToItem(lastIndex, scrollOffset = -with(density) { 12.dp.roundToPx() })
        }
    }

    ModalNavigationDrawer(
        drawerState = drawer,
        gesturesEnabled = false,
        drawerContent = {
            ModalDrawerSheet(
                modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth(0.9f),
                drawerContainerColor = MaterialTheme.colorScheme.background
            ) {
                HistoryPanel(
                    rows = state.history,
                    onSelect = { id ->
                        viewModel.openHistory(id)
                        scope.launch { drawer.close() }
                    },
                    onDelete = viewModel::deleteHistoryGroup,
                    onNewChat = {
                        viewModel.newChat()
                        scope.launch { drawer.close() }
                    }
                )
            }
        }
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .imePadding()
                .safeDrawingPadding()
        ) {
            ChatHeader(
                inChat = state.session.messages.isNotEmpty(),
                darkMode = state.darkMode,
                onHistory = { scope.launch { drawer.open() } },
                onNewChat = viewModel::newChat,
                onTheme = viewModel::toggleTheme
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            if (state.session.messages.isNotEmpty() && state.session.spec.car != null) {
                PinnedVehicle(state.session.spec)
            }
            if (state.session.messages.isEmpty()) {
                WelcomePanel(
                    modifier = Modifier.weight(1f),
                    examplesProgress = examplesProgress,
                    onExample = viewModel::send
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    state.session.messages.forEachIndexed { index, message ->
                        val messageKey = "message:$index:${message.at}"
                        val expanded = expandedResults[messageKey] == true
                        item(key = messageKey) {
                        MessageItem(
                            message = message,
                            isLatestSpec = index == state.session.messages.indexOfLast { it.role == "spec" },
                            isCurrentResult = message.spec == state.session.spec && index == state.session.messages.indexOfLast { it.result != null },
                            calculating = state.calculating,
                            processing = state.parsing,
                            ready = state.canCalculate,
                            yearCheck = state.yearCheck,
                            onRetryYear = viewModel::retryYearCheck,
                            onCalculate = viewModel::calculate,
                            onChoose = viewModel::chooseOption,
                            detailsExpanded = expanded,
                            onToggleDetails = { expandedResults[messageKey] = !expanded }
                        )
                        }
                    }
                    if (state.calculating) item {
                        SpecificationCard(spec = state.session.spec, enabled = false, yearCheck = YearCheck.IDLE,
                            processing = true, onRetryYear = {}, onCalculate = {})
                    }
                    if (state.parsing && state.session.messages.none { it.role == "spec" }) item {
                        SpecificationCard(spec = VehicleSpec(), enabled = false, yearCheck = YearCheck.IDLE,
                            processing = true, onRetryYear = {}, onCalculate = {})
                    }
                }
            }
            MessageComposer(
                enabled = state.loaded && !state.calculating && !state.parsing,
                calculating = state.calculating,
                onSend = viewModel::send
            )
        }
    }
}

@Composable
private fun BrandMark(modifier: Modifier = Modifier) {
    val dark = MaterialTheme.colorScheme.background.red < 0.2f
    Image(painter = painterResource(if (dark) R.drawable.brand_logo_white else R.drawable.brand_logo_black),
        contentDescription = null, modifier = modifier, contentScale = ContentScale.Crop,
        colorFilter = ColorFilter.tint(if (dark) Color.White else Color.Black))
}

@Composable
private fun ChatHeader(
    inChat: Boolean,
    darkMode: Boolean,
    onHistory: () -> Unit,
    onNewChat: () -> Unit,
    onTheme: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(76.dp).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
            if (inChat) {
                Row(verticalAlignment = Alignment.Bottom) {
                    BrandMark(Modifier.width(72.dp).height(25.dp))
                    Spacer(Modifier.width(6.dp))
                    VersionHint(Modifier.offset(y = 3.dp))
                }
            }
        }
        if (inChat) {
            IconButton(onClick = onNewChat) {
                Icon(Icons.Outlined.AddComment, contentDescription = "گفتگوی جدید")
            }
        }
        IconButton(onClick = onTheme) {
            Icon(
                if (darkMode) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                contentDescription = "تغییر تم"
            )
        }
        IconButton(onClick = onHistory) {
            Icon(Icons.Outlined.History, contentDescription = "تاریخچه گفتگوها")
        }
    }
}

@Composable
private fun VersionHint(modifier: Modifier = Modifier) {
    Text(
        text = "v${BuildConfig.VERSION_NAME}",
        modifier = modifier,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
        textAlign = TextAlign.Center
    )
}

@Composable
private fun PinnedVehicle(spec: VehicleSpec) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.DirectionsCar, contentDescription = null, modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(spec.selectedModelName ?: spec.car?.title.orEmpty(),
                    style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                val details = listOfNotNull(spec.trim?.takeIf { it.isNotBlank() },
                    spec.year?.let { "مدل ${faDigits(it.toString())}" }).joinToString(" · ")
                if (details.isNotEmpty()) Text(details, style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(8.dp))
            Icon(Icons.Outlined.PushPin, contentDescription = "مشخصات پین‌شده",
                modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun WelcomePanel(modifier: Modifier, examplesProgress: Float, onExample: (String) -> Unit) {
    Column(
        modifier = modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 40.dp, bottom = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top
    ) {
        BrandMark(Modifier.widthIn(max = 190.dp).fillMaxWidth().height(64.dp))
        VersionHint()
        Spacer(Modifier.height(18.dp))
        Text(
            "خودروت رو توصیف کن",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "مدل، سال، کارکرد و وضعیت بدنه رو بنویس. مشخصات رو استخراج می‌کنم و برای بررسی نشون می‌دم.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (examplesProgress > 0f) Column(
            modifier = Modifier.fillMaxWidth().clipToBounds().layout { measurable, constraints ->
                val placeable = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
                val height = (placeable.height * examplesProgress).toInt().coerceIn(0, constraints.maxHeight)
                layout(placeable.width, height) { placeable.placeRelative(0, 0) }
            }.graphicsLayer {
                alpha = examplesProgress
            }
        ) {
            Spacer(Modifier.height(26.dp))
            listOf(
                "جک J7 مدل ۱۴۰۲، سفید، ۴۵ هزار کار، گلگیر جلو چپ رنگ",
                "سراتو سایپا مدل ۹۷ اتومات آپشنال، ۸۰ هزار کیلومتر، سفید",
                "پژو ۲۰۷ مدل ۱۴۰۰، ۷۵ هزار تا، کاپوت تعویض"
            ).forEach { sample ->
                Surface(
                    shape = RoundedCornerShape(17.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 9.dp)
                        .clickable { onExample(sample) }
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Outlined.DirectionsCar, null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(sample, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageItem(
    message: ChatMessage,
    isLatestSpec: Boolean,
    isCurrentResult: Boolean,
    calculating: Boolean,
    processing: Boolean,
    ready: Boolean,
    yearCheck: YearCheck,
    onRetryYear: () -> Unit,
    onCalculate: () -> Unit,
    onChoose: (PriceChoice) -> Unit,
    detailsExpanded: Boolean,
    onToggleDetails: () -> Unit
) {
    val user = message.role == "user"
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (user) Arrangement.Start else Arrangement.End
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(if (user) 0.88f else 0.95f),
            horizontalAlignment = if (user) Alignment.Start else Alignment.End
        ) {
            if (message.text.isNotBlank() && message.result == null) Surface(
                color = if (user) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(
                    topStart = 21.dp, topEnd = 21.dp,
                    bottomEnd = if (user) 21.dp else 7.dp,
                    bottomStart = if (user) 7.dp else 21.dp
                )
            ) {
                Text(
                    text = message.text,
                    modifier = Modifier.padding(horizontal = 15.dp, vertical = 12.dp),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            Spacer(Modifier.height(5.dp))
            Text(
                shortDate(message.at),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall
            )
            message.spec?.let { spec ->
                Spacer(Modifier.height(8.dp))
                if (message.role == "spec") {
                    SpecificationCard(
                        spec = spec,
                        enabled = isLatestSpec && ready && !calculating,
                        yearCheck = if (isLatestSpec) yearCheck else YearCheck.IDLE,
                        processing = isLatestSpec && (processing || yearCheck == YearCheck.CHECKING),
                        onRetryYear = onRetryYear,
                        onCalculate = onCalculate
                    )
                }
            }
            message.result?.let { result ->
                Spacer(Modifier.height(8.dp))
                ResultCard(result, spec = message.spec,
                    onRetry = if (message.role == "year_check") onRetryYear else onCalculate,
                    onChoose = onChoose, calculating = calculating || !isCurrentResult,
                    ready = if (message.role == "year_check") message.spec?.ready == true else ready,
                    detailsExpanded = detailsExpanded,
                    onToggleDetails = onToggleDetails)
            }
        }
    }
}

@Composable
private fun SpecificationCard(spec: VehicleSpec, enabled: Boolean, yearCheck: YearCheck, processing: Boolean, onRetryYear: () -> Unit, onCalculate: () -> Unit) {
    ElevatedCard(
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box {
        Column(Modifier.blur(if (processing) 6.dp else 0.dp).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Outlined.CheckCircle, null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text("مشخصات تشخیص‌داده‌شده", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(15.dp))
            DetailRow("خودرو", spec.car?.title ?: "نامشخص", "سال", spec.year?.let { faDigits(it.toString()) } ?: "نامشخص")
            Spacer(Modifier.height(8.dp))
            DetailRow(
                if (spec.mileageIsDefault) "کارکرد پیش‌فرض" else "کارکرد",
                spec.mileage?.let { formatMoney(it) + " کیلومتر" } ?: "نامشخص",
                "رنگ",
                spec.color ?: "نامشخص"
            )
            if (spec.mileageIsDefault) {
                Spacer(Modifier.height(6.dp))
                Text("برآورد بر اساس سالانه ۳۰ هزار کیلومتر است؛ می‌توانی کارکرد دقیق را وارد کنی.",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (!spec.trim.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                InfoLine("تیپ", spec.trim)
            }
            if (spec.parts.isNotEmpty() || spec.overall != null ||
                spec.pendingBodyGroups.any { it.remaining > 0 } || spec.bodyConflicts.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                Spacer(Modifier.height(10.dp))
                Text("وضعیت بدنه", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                spec.overall?.let { InfoLine("کلی", it) }
                spec.parts.forEach { (part, condition) ->
                    val severity = spec.chassisSeverities[part]
                    InfoLine(part, if (severity == null) condition.label else "${condition.label} · ${severity.label}")
                }
                spec.pendingBodyGroups.filter { it.remaining > 0 }.forEach { group ->
                    InfoLine("قطعات نیازمند تعیین محل", BodyDamageResolver.description(group))
                }
                if (spec.bodyConflicts.isNotEmpty()) {
                    InfoLine("وضعیت متناقض", spec.bodyConflicts.joinToString("، "))
                }
            } else {
                Spacer(Modifier.height(10.dp))
                Text(
                    "وضعیت بدنه نامشخص است؛ خودکار سالم فرض نمی‌شود.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!spec.ready) {
                Spacer(Modifier.height(9.dp))
                Text("برای محاسبه، نام خودرو و سال باید مشخص باشند.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
            }
            when (yearCheck) {
                YearCheck.INVALID, YearCheck.CHOICE, YearCheck.UNAVAILABLE -> Unit
                else -> Unit
            }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onCalculate,
                enabled = enabled,
                shape = RoundedCornerShape(15.dp),
                modifier = Modifier.fillMaxWidth().height(47.dp)
            ) {
                val nextStep = when {
                    spec.car == null -> "انتخاب خودرو"
                    spec.trim.isNullOrBlank() && spec.typeId == null -> "انتخاب تیپ"
                    spec.year == null -> "انتخاب سال ساخت"
                    spec.mileage == null -> "تعیین کارکرد"
                    spec.color == null -> "انتخاب رنگ"
                    (spec.parts.isEmpty() && spec.overall == null) ||
                        spec.pendingBodyGroups.any { it.remaining > 0 } || spec.bodyConflicts.isNotEmpty() -> "تعیین وضعیت بدنه"
                    else -> "محاسبه قیمت"
                }
                Text(nextStep, style = MaterialTheme.typography.labelLarge)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "برای اصلاح بنویس: «کارکردش ۶۰ هزار بود» یا «کاپوت سالمه».",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (processing) {
            Box(
                modifier = Modifier.matchParentSize()
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.62f))
                    .clickable { }
                    .semantics { contentDescription = "در حال تحلیل مشخصات" },
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(modifier = Modifier.size(36.dp), strokeWidth = 3.dp,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant)
            }
        }
        }
    }
}

@Composable
private fun DetailRow(k1: String, v1: String, k2: String, v2: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MiniDetail(k1, v1, Modifier.weight(1f))
        MiniDetail(k2, v2, Modifier.weight(1f))
    }
}

@Composable
private fun MiniDetail(key: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 11.dp, vertical = 9.dp)
    ) {
        Text(key, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, maxLines = 2)
    }
}

@Composable
private fun InfoLine(key: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(top = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(key, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun ResultCard(
    result: PriceResult,
    spec: VehicleSpec?,
    onRetry: () -> Unit,
    onChoose: (PriceChoice) -> Unit,
    calculating: Boolean,
    ready: Boolean,
    detailsExpanded: Boolean,
    onToggleDetails: () -> Unit
) {
    ElevatedCard(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(17.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(if (result.status == "needs_choice") "انتخاب مشخصات" else "نتیجه استعلام",
                    modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                if (result.available && result.detail.isNotBlank()) {
                    IconButton(onClick = onToggleDetails) {
                        Icon(if (detailsExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.MoreHoriz,
                            contentDescription = if (detailsExpanded) "بستن توضیحات استعلام" else "توضیحات بیشتر استعلام")
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            if (result.available) {
                result.midpoint?.let { midpoint ->
                    Text("قیمت کارشناسی (میانگین بازه) · تومان", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(formatMoney(midpoint), style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(12.dp))
                }
                Text(if (result.status == "estimate") "بازه قیمت تخمینی · تومان" else "بازه قیمت پایه · تومان", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                Text(
                    "${formatMoney(result.low!!)}  تا  ${formatMoney(result.high!!)}",
                    style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                spec?.let {
                    Spacer(Modifier.height(14.dp))
                    Text("خلاصه خودرو", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    InfoLine("خودرو", result.resolvedModel ?: it.selectedModelName ?: it.car?.title ?: "نامشخص")
                    InfoLine("سال", it.year?.let { year -> faDigits(year.toString()) } ?: "نامشخص")
                    InfoLine("تیپ", result.resolvedTrim ?: it.trim ?: "نامشخص")
                    InfoLine(if (it.mileageIsDefault) "کارکرد پیش‌فرض" else "کارکرد", it.mileage?.let { km -> formatMoney(km) + " کیلومتر" } ?: "نامشخص")
                    InfoLine("رنگ", it.color ?: "نامشخص")
                    it.overall?.let { condition -> InfoLine("بدنه", condition) }
                    it.parts.forEach { (part, condition) ->
                        val severity = it.chassisSeverities[part]
                        InfoLine(part, if (severity == null) condition.label else "${condition.label} · ${severity.label}")
                    }
                }
            } else if (result.status != "needs_choice") {
                Text("قیمت در دسترس نیست", style = MaterialTheme.typography.titleMedium)
            }
            if (!result.available || detailsExpanded) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        result.detail,
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (result.choices.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                result.choices.forEach { choice ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                            .clickable(enabled = !calculating) { onChoose(choice) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(choice.label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            Text("انتخاب", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            } else {
                if (!result.available && result.status != "needs_choice") {
                    Spacer(Modifier.height(10.dp))
                    TextButton(onClick = onRetry, enabled = !calculating && ready && spec?.ready == true) {
                        Text("استعلام مجدد")
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageComposer(
    enabled: Boolean, calculating: Boolean, onSend: (String) -> Unit
) {
    var value by rememberSaveable { mutableStateOf("") }
    val isDark = MaterialTheme.colorScheme.background.red < 0.2f
    val background = if (isDark) ChatInputDark else ChatInputLight
    val send = {
        val text = value.trim()
        if (text.isNotEmpty()) {
            onSend(text)
            value = ""
        }
    }
    Column(
        Modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(start = 13.dp, end = 13.dp, top = 8.dp, bottom = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(25.dp))
                .background(background).padding(start = 13.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            BasicTextField(
                value = value,
                onValueChange = { if (it.length <= 1000) value = it },
                enabled = enabled,
                minLines = 1, maxLines = 5,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default),
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier.weight(1f).padding(start = 8.dp, top = 10.dp, bottom = 10.dp),
                decorationBox = { inner ->
                    Box {
                        if (value.isEmpty()) Text(
                            "مشخصات خودرو را بنویس...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        inner()
                    }
                }
            )
            IconButton(
                onClick = send,
                enabled = enabled && value.isNotBlank(),
                modifier = Modifier.size(42.dp).clip(CircleShape)
                    .background(
                        if (value.isNotBlank() && enabled) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                    )
            ) {
                Icon(
                    Icons.Outlined.ArrowUpward, "ارسال پیام",
                    tint = if (value.isNotBlank() && enabled) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

private data class ConversationHistoryGroup(
    val key: String,
    val primary: HistoryEntity,
    val calculations: List<HistoryEntity>,
    val allRows: List<HistoryEntity>
) {
    val lastUpdated get() = allRows.maxOf { it.createdAt }
}

private fun historyGroupKey(row: HistoryEntity): String = when {
    row.id.startsWith("chat:") -> row.id.removePrefix("chat:")
    row.id.startsWith("calc:") -> row.id.removePrefix("calc:").substringBefore(":")
    else -> "legacy:${row.id}"
}

@Composable
private fun HistoryPanel(
    rows: List<HistoryEntity>,
    onSelect: (String) -> Unit,
    onDelete: (String) -> Unit,
    onNewChat: () -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    val groups = remember(rows, query) {
        rows.groupBy(::historyGroupKey).map { (key, values) ->
            ConversationHistoryGroup(
                key = key,
                primary = values.firstOrNull { it.status == "conversation" }
                    ?: values.maxBy { it.createdAt },
                calculations = values.filter { it.status != "conversation" }.sortedByDescending { it.createdAt },
                allRows = values
            )
        }.filter { group ->
            query.isBlank() || group.allRows.any {
                it.title.contains(query, ignoreCase = true) || it.summary.contains(query, ignoreCase = true)
            }
        }.sortedByDescending { it.lastUpdated }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("تاریخچه گفتگوها", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            IconButton(onClick = onNewChat) {
                Icon(Icons.Outlined.AddComment, contentDescription = "گفتگوی جدید")
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(17.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Outlined.Search, null, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(10.dp))
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                decorationBox = { inner -> Box {
                    if (query.isEmpty()) Text(
                        "جستجو در تاریخچه...",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                    inner()
                } }
            )
        }
        Spacer(Modifier.height(18.dp))
        Text(
            "${faDigits(groups.size.toString())} گفتگو",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))
        if (groups.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "هنوز گفتگویی ذخیره نشده است.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(groups, key = { _, group -> group.key }) { _, group ->
                HistoryGroupCard(
                    group = group,
                    onOpen = { onSelect(group.primary.id) },
                    onOpenCalculation = onSelect,
                    onDelete = { onDelete(group.key) }
                )
            }
        }
    }
}

@Composable
private fun HistoryGroupCard(
    group: ConversationHistoryGroup,
    onOpen: () -> Unit,
    onOpenCalculation: (String) -> Unit,
    onDelete: () -> Unit
) {
    var expanded by rememberSaveable(group.key) { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(17.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(35.dp).clip(RoundedCornerShape(11.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Outlined.History, null, modifier = Modifier.size(19.dp))
                }
                Spacer(Modifier.width(10.dp))
                Column(
                    Modifier.weight(1f).clickable { onOpen() }
                ) {
                    Text(group.primary.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text(
                        group.primary.summary,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Text(shortDate(group.lastUpdated), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "حذف گفتگو و محاسبه‌ها",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                }
            }
            if (group.calculations.isNotEmpty()) {
                TextButton(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth()) {
                    Text("${faDigits(group.calculations.size.toString())} محاسبه  ${if (expanded) "−" else "+"}")
                }
                if (expanded) {
                    group.calculations.forEachIndexed { index, item ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth().padding(top = 5.dp)
                                .clickable { onOpenCalculation(item.id) }
                        ) {
                            Column(Modifier.padding(10.dp)) {
                                Text("محاسبه ${faDigits((group.calculations.size - index).toString())}",
                                    style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
                                Text(
                                    item.summary + " · " + shortDate(item.createdAt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun shortDate(epoch: Long): String = runCatching {
    val calendar = IcuCalendar.getInstance(ULocale.forLanguageTag("fa-IR-u-ca-persian"))
    calendar.timeInMillis = epoch
    faDigits(String.format(Locale.ROOT, "%04d/%02d/%02d %02d:%02d",
        calendar.get(IcuCalendar.YEAR), calendar.get(IcuCalendar.MONTH) + 1,
        calendar.get(IcuCalendar.DAY_OF_MONTH), calendar.get(IcuCalendar.HOUR_OF_DAY),
        calendar.get(IcuCalendar.MINUTE)))
}.getOrDefault("")
