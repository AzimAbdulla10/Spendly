package com.example.spendly.ui.home

import com.example.spendly.ui.components.screenHeaderRow
import androidx.compose.runtime.setValue
import com.example.spendly.ui.components.MonthHeader
import com.example.spendly.data.formatMoney
import com.example.spendly.data.sumMoney
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.offset
import com.example.spendly.data.foreignSymbol
import com.example.spendly.ui.CurrencySpend
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.draw.drawBehind
import com.example.spendly.data.currencySymbol
import com.example.spendly.ui.theme.Tune
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.spendly.data.SampleData
import com.example.spendly.data.model.Category
import com.example.spendly.data.model.Transaction
import com.example.spendly.ui.components.SpendlyCard
import com.example.spendly.ui.components.DockClearance
import com.example.spendly.ui.theme.ChevronRight
import com.example.spendly.ui.theme.SpaceGroteskFontFamily
import com.example.spendly.ui.theme.SpendlyTheme
import java.time.format.DateTimeFormatter
import androidx.compose.runtime.getValue
import com.example.spendly.ui.components.TransactionRows
import com.example.spendly.ui.components.animateAmountAsState
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.runtime.remember
import java.time.YearMonth
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxHeight
import com.example.spendly.ui.components.LaunchGate
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.input.pointer.pointerInput
import com.example.spendly.ui.theme.Motion
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import java.time.LocalDate
import kotlin.math.roundToInt
import com.example.spendly.ui.components.rememberAnimatedValues
import com.example.spendly.ui.components.TintedTile
import com.example.spendly.ui.components.rememberSquish
import com.example.spendly.ui.components.squish
import com.example.spendly.ui.theme.tint
import com.example.spendly.ui.theme.TileTint
import com.example.spendly.ui.theme.Emerald
import com.example.spendly.ui.theme.rankShade
import com.example.spendly.ui.theme.quiet
import com.example.spendly.ui.theme.restingBar
import com.example.spendly.ui.components.LocalToday
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.FlowRow
import com.example.spendly.subscriptions.HomeChip
import com.example.spendly.subscriptions.SubscriptionSummary
import com.example.spendly.ui.subscriptions.SubscriptionRow

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    onTransactionClick: (Long) -> Unit,
    onReviewClick: () -> Unit,
    onViewAllClick: () -> Unit = {},
    onCategoriesClick: () -> Unit = onViewAllClick,
    onCategoryClick: (Category) -> Unit = {},
    owedTotal: Double = 0.0,
    onOwedClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    modifier: Modifier = Modifier,
    // Everything spent in the month in the display currency, and the part of it paid in others
    monthlyTotal: Double = SampleData.monthlyTotal,
    monthAbroad: List<CurrencySpend> = emptyList(),
    monthlyBudget: Double = 0.0,
    transactionCount: Int = SampleData.transactions.size,
    hasAnyExpenses: Boolean = true,
    recentTransactions: List<Transaction> = SampleData.transactions.take(5),
    reviewCount: Int = SampleData.reviewCount,
    weeklySpending: List<Double> = SampleData.weeklySpending,
    today: LocalDate = LocalDate.now(),
    categoryTotals: Map<Category, Double> = SampleData.categoryTotals,
    defaultCurrency: String = "INR",
    selectedMonth: YearMonth = YearMonth.now(),
    onMonthSelected: (YearMonth) -> Unit = {},
    // Subscriptions: never part of Spent, shown in a tile of their own in the current month
    subscriptionSummary: SubscriptionSummary = SubscriptionSummary(),
    subscriptionChips: List<HomeChip> = emptyList(),
    onSubscriptionsClick: () -> Unit = {},
    onSubscriptionClick: (Long) -> Unit = {},
    onAddSubscription: () -> Unit = {},
) {
    val colors = SpendlyTheme.colors
    val currencySymbol = currencySymbol(defaultCurrency)
    val weekDayLabels = (6 downTo 0).map { today.minusDays(it.toLong()).format(DateTimeFormatter.ofPattern("EEE")) }
    val monthName = selectedMonth.format(DateTimeFormatter.ofPattern("MMMM"))
    // The tiles fade in and lift into place, one after another, once per app start
    val rise = rememberSoftRise(tiles = 5)

    Scaffold(
        modifier = modifier,
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0.dp)
    ) { _ ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header: the month between its arrows, and Settings
            item {
                Row(
                    modifier = Modifier
                        .screenHeaderRow()
                        .padding(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MonthHeader(
                        month = selectedMonth,
                        onMonthSelected = onMonthSelected,
                        today = today,
                        modifier = Modifier.weight(1f, fill = false)
                    )

                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(colors.container)
                            .clickable(onClick = onSettingsClick),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = "Settings",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // First run: nothing recorded yet, so say how expenses get in
            if (!hasAnyExpenses) {
                item {
                    SpendlyCard(backgroundColor = colors.quiet.background, shape = RoundedCornerShape(24.dp)) {
                        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Start tracking",
                                fontFamily = SpaceGroteskFontFamily,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.textPrimary
                            )
                            Text(
                                text = "Tap + to add an expense. Spendly can also add them for you from your bank's SMS alerts, read only on this phone.",
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                color = colors.textSecondary
                            )
                            Text(
                                text = "Set up bank SMS",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.onPrimary,
                                modifier = Modifier
                                    .padding(top = 4.dp)
                                    .clip(CircleShape)
                                    .clickable(role = Role.Button, onClick = onSettingsClick)
                                    .background(colors.primary)
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            }

            // Total tile: the month's spend, how many expenses, and the daily average
            item {
                // The headline is what was paid in the display currency itself; other currencies
                // get a line each below. The budget still counts all of it
                val homeTotal = monthlyTotal - monthAbroad.sumMoney { it.converted }
                val homeCount = transactionCount - monthAbroad.sumOf { it.count }
                val shownTotal by animateAmountAsState(homeTotal)
                // A finished month averages over all its days; the current one over the days so far
                val days = if (selectedMonth == YearMonth.from(today)) today.dayOfMonth else selectedMonth.lengthOfMonth()
                val dailyAverage = homeTotal / days.coerceAtLeast(1)
                val squish = rememberSquish()
                TintedTile(
                    tint = colors.tint(Emerald),
                    modifier = Modifier.softRise(rise[0]).squish(squish),
                    shape = RoundedCornerShape(squish.cornerRadius())
                ) {
                    val tile = SpendlyTheme.colors
                    Column(modifier = Modifier.padding(20.dp)) {
                        // The month is already in the header above
                        Text(
                            text = "Spent",
                            fontSize = 13.sp,
                            color = tile.textSecondary
                        )
                        Spacer(Modifier.height(4.dp))
                        // Whole rupees: paise are noise on a month's total
                        Text(
                            text = formatMoney(currencySymbol, shownTotal),
                            fontFamily = SpaceGroteskFontFamily,
                            // Shrinks to fit the tile's width at a large font size
                            autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = 40.sp),
                            maxLines = 1,
                            lineHeight = 44.sp,
                            fontWeight = FontWeight.Bold,
                            color = tile.textPrimary,
                            letterSpacing = (-0.8).sp,
                            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "$homeCount ${if (homeCount == 1) "expense" else "expenses"} · " +
                                "${formatMoney(currencySymbol, dailyAverage)} a day",
                            fontSize = 13.sp,
                            color = tile.textMuted
                        )
                        // Spent in other currencies: as paid, and what it comes to
                        if (monthAbroad.isNotEmpty()) {
                            Spacer(Modifier.height(12.dp))
                            Box(Modifier.fillMaxWidth().height(1.dp).background(tile.divider))
                            Spacer(Modifier.height(6.dp))
                            monthAbroad.forEach { spent ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = formatMoney(foreignSymbol(spent.currency), spent.own, 2),
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = tile.textPrimary
                                    )
                                    Text(
                                        text = "\u2248 ${formatMoney(currencySymbol, spent.converted)}",
                                        fontSize = 13.sp,
                                        color = tile.textSecondary
                                    )
                                }
                            }
                        }
                        // Against the monthly budget, when one is set in Settings. In the current month a
                        // white mark shows where spending evenly would have got to by today (the pace),
                        // and the line under the bar says how far over or under that you are
                        if (monthlyBudget > 0) {
                            val left = monthlyBudget - monthlyTotal
                            val used = rememberAnimatedValues(listOf((monthlyTotal / monthlyBudget).toFloat().coerceIn(0f, 1f)))
                            val over = left < 0
                            val current = selectedMonth == YearMonth.from(today)
                            val paceShare = today.dayOfMonth.toFloat() / selectedMonth.lengthOfMonth()
                            val pace = monthlyBudget * paceShare
                            Spacer(Modifier.height(if (current && !over) 10.dp else 16.dp))
                            BudgetBar(
                                used = { used[0].value },
                                pace = paceShare.takeIf { current && !over },
                                paceLabel = "Day ${today.dayOfMonth}",
                                fill = if (over) BudgetOver else tile.primary,
                                track = tile.containerHigh,
                                mark = tile.textPrimary,
                                labelColor = tile.textMuted
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = if (over) "${formatMoney(currencySymbol, -left)} over your budget"
                                        else "${formatMoney(currencySymbol, left)} left of ${formatMoney(currencySymbol, monthlyBudget)}",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (over) tile.error else tile.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                if (current && !over) {
                                    val ahead = monthlyTotal - pace
                                    Text(
                                        text = "${formatMoney(currencySymbol, kotlin.math.abs(ahead))} ${if (ahead > 0) "over" else "under"} pace",
                                        fontSize = 12.sp,
                                        color = if (ahead > 0) tile.tertiary else if (tile.isDark) tile.primary else tile.textSecondary
                                    )
                                }
                            }
                        }
                        // Reminders at the foot of the tile: SMS expenses to check, money owed back,
                        // subscriptions to cancel. Each opens what it's about; a third wraps
                        if (reviewCount > 0 || owedTotal > 0 || subscriptionChips.isNotEmpty()) {
                            Spacer(Modifier.height(16.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (reviewCount > 0) TileReminder("$reviewCount to check", onReviewClick)
                                if (owedTotal > 0) TileReminder("${formatMoney(currencySymbol, owedTotal)} owed to you", onOwedClick)
                                subscriptionChips.forEach { chip ->
                                    TileReminder(chip.text) { chip.planId?.let(onSubscriptionClick) ?: onSubscriptionsClick() }
                                }
                            }
                        }
                    }
                }
            }

            // Top category ring beside this week's bars
            item {
                // Taller at a large font size, so the week's bars keep their room under the text
                val fontScale = LocalDensity.current.fontScale
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(176.dp + 56.dp * (fontScale - 1f).coerceAtLeast(0f))
                        .softRise(rise[1]),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TopCategoryTile(
                        categoryTotals = categoryTotals,
                        onCategoryClick = onCategoryClick,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                    WeekTile(
                        weeklySpending = weeklySpending,
                        weekDayLabels = weekDayLabels,
                        currencySymbol = currencySymbol,
                        tint = colors.quiet.copy(accent = Emerald),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }

            // Spending by Category chart
            item {
                SpendlyCard(modifier = Modifier.softRise(rise[2]), backgroundColor = colors.quiet.background, shape = RoundedCornerShape(24.dp)) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "By category",
                                modifier = Modifier.semantics { heading() },
                                fontFamily = SpaceGroteskFontFamily,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.textPrimary
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    // Two links read "View all"; each says what it opens
                                    .semantics { contentDescription = "View all categories" }
                                    .clickable(role = Role.Button, onClick = onCategoriesClick)
                            ) {
                                Text(
                                    text = "View all",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Normal,
                                    color = colors.textSecondary
                                )
                                Icon(
                                    imageVector = Icons.Default.ChevronRight,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        Spacer(Modifier.height(12.dp))

                        // The three biggest; the full breakdown is one tap away
                        val total = categoryTotals.values.sum()
                        val leading = categoryTotals.entries.filter { it.value > 0 }.sortedByDescending { it.value }.take(3)
                        if (leading.isEmpty()) {
                            Text(text = "No expenses in $monthName", fontSize = 14.sp, color = colors.textSecondary)
                        }
                        val shares = rememberAnimatedValues(List(3) { leading.getOrNull(it)?.let { e -> (e.value / total).toFloat() } ?: 0f })
                        leading.forEachIndexed { index, (category, amount) ->
                            val hue = rankShade(index, leading.size)
                            Column(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(onClickLabel = "Show expenses", role = Role.Button) { onCategoryClick(category) }
                                    .padding(vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = category.displayName,
                                        fontSize = 14.sp,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = formatMoney(currencySymbol, amount),
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = "${(amount / total * 100).roundToInt()}%",
                                        fontSize = 12.sp,
                                        color = colors.textSecondary,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.End,
                                        maxLines = 1,
                                        // A column at normal size; wider rather than wrapping at a large font size
                                        modifier = Modifier.padding(start = 8.dp).widthIn(min = 32.dp)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(CircleShape)
                                        .background(colors.containerHigh)
                                        .drawBehind { drawRect(hue, size = Size(size.width * shares[index].value, size.height)) }
                                )
                            }
                        }
                    }
                }
            }

            // Subscriptions: what's coming, so only in the current month
            if (hasAnyExpenses && selectedMonth == YearMonth.from(today)) {
                item {
                    SubscriptionsTile(
                        summary = subscriptionSummary,
                        today = today,
                        display = defaultCurrency,
                        onViewAll = onSubscriptionsClick,
                        onOpen = onSubscriptionClick,
                        onAdd = onAddSubscription,
                        modifier = Modifier.softRise(rise[3])
                    )
                }
            }

            // Recent Expenses List
            item {
                TintedTile(tint = colors.quiet, modifier = Modifier.softRise(rise[4]), shape = RoundedCornerShape(24.dp)) {
                    val tile = SpendlyTheme.colors
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Recent expenses",
                                modifier = Modifier.semantics { heading() },
                                fontFamily = SpaceGroteskFontFamily,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium,
                                color = tile.textPrimary
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    // Two links read "View all"; each says what it opens
                                    .semantics { contentDescription = "View all expenses" }
                                    .clickable(role = Role.Button, onClick = onViewAllClick)
                            ) {
                                Text(
                                    text = "View all",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Normal,
                                    color = tile.textSecondary
                                )
                                Icon(
                                    imageVector = Icons.Default.ChevronRight,
                                    contentDescription = null,
                                    tint = tile.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        Spacer(Modifier.height(8.dp))

                        if (recentTransactions.isEmpty()) {
                            Text(
                                text = "No expenses in $monthName",
                                fontSize = 14.sp,
                                color = tile.textSecondary,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                        TransactionRows(
                            transactions = recentTransactions,
                            onTransactionClick = onTransactionClick,
                            currencySymbol = currencySymbol,
                            resetKey = selectedMonth
                        )
                    }
                }
            }

            // Bottom clearance for dock
            item {
                Spacer(Modifier.navigationBarsPadding().height(DockClearance))
            }
        }
    }
}

/** The month's biggest category as a ring closing to its share; a tap opens its expenses. */
@Composable
private fun TopCategoryTile(categoryTotals: Map<Category, Double>, onCategoryClick: (Category) -> Unit, modifier: Modifier) {
    val colors = SpendlyTheme.colors
    val total = categoryTotals.values.sum()
    val top = categoryTotals.maxByOrNull { it.value }?.takeIf { it.value > 0 }
    val share = if (top != null && total > 0) (top.value / total).toFloat() else 0f
    val shown = rememberAnimatedValues(listOf(share))
    val ringColor = if (top != null) Emerald else colors.textMuted
    val squish = rememberSquish()

    TintedTile(tint = colors.quiet, modifier = modifier.squish(squish), shape = RoundedCornerShape(squish.cornerRadius())) {
        val tile = SpendlyTheme.colors
        val track = tile.containerHigh
        Column(
            modifier = Modifier
                .fillMaxSize()
                .clickable(enabled = top != null, onClickLabel = "Show expenses", role = Role.Button) { top?.let { onCategoryClick(it.key) } }
                .padding(16.dp)
                // One stop for TalkBack: the ring alone means nothing
                .clearAndSetSemantics {
                    contentDescription = top?.let { "${it.key.displayName} leads, ${(share * 100).roundToInt()}% of this month" } ?: "Nothing spent yet"
                },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.weight(1f)) {
                Canvas(modifier = Modifier.size(96.dp)) {
                    val stroke = 11.dp.toPx()
                    val topLeft = Offset(stroke / 2, stroke / 2)
                    val arcSize = Size(size.width - stroke, size.height - stroke)
                    drawArc(track, -90f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
                    val sweep = 360f * shown[0].value
                    if (sweep > 0.5f) {
                        drawArc(ringColor, -90f, sweep, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                    }
                }
                Text(
                    text = "${(share * 100).roundToInt()}%",
                    fontFamily = SpaceGroteskFontFamily,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = tile.textPrimary
                )
            }
            Text(
                text = top?.let { "${it.key.shortName} leads" } ?: "Nothing spent yet",
                fontSize = 12.sp,
                color = tile.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Last 7 days as compact bars. Tap a day, or drag across the bars, to see what it cost in the
 * header, with the week's total underneath; it starts on today.
 */
@Composable
private fun WeekTile(
    weeklySpending: List<Double>,
    weekDayLabels: List<String>,
    currencySymbol: String,
    tint: TileTint,
    modifier: Modifier
) {
    val maxVal = (weeklySpending.maxOrNull() ?: 1.0).coerceAtLeast(1.0)
    // Bars grow from the baseline on first show, then move to new heights
    val shown = rememberAnimatedValues(weeklySpending.map { (it / maxVal).toFloat().coerceIn(0f, 1f) })
    val squish = rememberSquish()
    val lastIndex = weeklySpending.lastIndex
    var selected by remember { mutableIntStateOf(lastIndex) }
    val day = selected.coerceIn(0, lastIndex)
    val today = LocalToday.current
    val dayLabel = when (lastIndex - day) {
        0 -> "Today"
        1 -> "Yesterday"
        else -> today.minusDays((lastIndex - day).toLong()).format(DateTimeFormatter.ofPattern("EEEE"))
    }

    TintedTile(tint = tint, modifier = modifier.squish(squish), shape = RoundedCornerShape(squish.cornerRadius())) {
        val tile = SpendlyTheme.colors
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = dayLabel, fontSize = 13.sp, color = tile.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Text(
                    text = formatMoney(currencySymbol, weeklySpending.getOrElse(day) { 0.0 }),
                    fontFamily = SpaceGroteskFontFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = tile.textPrimary
                )
            }
            Text(
                text = "${formatMoney(currencySymbol, weeklySpending.sum())} \u00B7 last 7 days",
                fontSize = 11.sp,
                color = tile.textMuted,
                // One line, so the bars below keep their room
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            // The bars and their letters pick a day on a tap or a sideways drag; a vertical drag
            // still scrolls Home
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .pointerInput(lastIndex) {
                        detectTapGestures(onTap = { selected = dayAt(it.x, size.width, lastIndex) })
                    }
                    .pointerInput(lastIndex) {
                        detectHorizontalDragGestures(onDragStart = { selected = dayAt(it.x, size.width, lastIndex) }) { change, _ ->
                            selected = dayAt(change.position.x, size.width, lastIndex)
                        }
                    }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(top = 10.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    shown.forEachIndexed { index, fraction ->
                        val barColor by animateColorAsState(
                            if (index == day) tile.primary else tile.restingBar,
                            animationSpec = Motion.move(Motion.Short),
                            label = "weekBar"
                        )
                        val dayName = when (lastIndex - index) {
                            0 -> "Today"
                            1 -> "Yesterday"
                            else -> today.minusDays((lastIndex - index).toLong()).format(DateTimeFormatter.ofPattern("EEEE"))
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                // Height and colour are read while drawing, so a bar grows without
                                // recomposing the tile on every frame
                                .drawBehind {
                                    val h = size.height * fraction.value.coerceAtLeast(0.04f)
                                    drawRoundRect(barColor, Offset(0f, size.height - h), Size(size.width, h), CornerRadius(4.dp.toPx()))
                                }
                                // Each day can be reached and picked without dragging
                                .semantics {
                                    contentDescription = "$dayName, ${formatMoney(currencySymbol, weeklySpending.getOrElse(index) { 0.0 })}"
                                    this.selected = index == day
                                    onClick { selected = index; true }
                                }
                        )
                    }
                }
                // The bars carry each day's name for TalkBack
                Row(modifier = Modifier.fillMaxWidth().clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    weekDayLabels.forEachIndexed { index, label ->
                        Text(
                            text = label.take(1),
                            fontSize = 11.sp,
                            color = if (index == day) tile.textPrimary else tile.textMuted,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

/** Which of the week's days sits under [x] in a row [width] wide. */
private fun dayAt(x: Float, width: Int, lastIndex: Int): Int =
    (x / width * (lastIndex + 1)).toInt().coerceIn(0, lastIndex)

// Rising in is a hello when the app starts, not something to sit through on every tab switch
private var roseThisLaunch = false

/** Each tile's progress rising in: 0 hidden and a little low, 1 in place. Starts once the splash has gone. */
@Composable
private fun rememberSoftRise(tiles: Int): List<Animatable<Float, AnimationVector1D>> {
    val rise = remember { List(tiles) { Animatable(if (roseThisLaunch) 1f else 0f) } }
    LaunchedEffect(Unit) {
        if (roseThisLaunch) return@LaunchedEffect
        LaunchGate.await()
        roseThisLaunch = true
        rise.forEachIndexed { index, tile ->
            launch { tile.animateTo(1f, Motion.enter(Motion.Medium + 50, delayMillis = index * 50)) }
        }
    }
    return rise
}

private fun Modifier.softRise(progress: Animatable<Float, AnimationVector1D>): Modifier = graphicsLayer {
    alpha = progress.value
    translationY = 12.dp.toPx() * (1f - progress.value)
}

/** The budget bar once the month's spend has passed the budget. */
private val BudgetOver = Color(0xFFE2605C)

/**
 * The budget bar: [used] of the budget filled in, and in the current month a thin mark at [pace]
 * (the share of the month gone) with its day above it.
 */
@Composable
private fun BudgetBar(used: () -> Float, pace: Float?, paceLabel: String, fill: Color, track: Color, mark: Color, labelColor: Color) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val width = maxWidth
        val markX = width * (pace ?: 0f)
        // Room for "Day 22" at any font size
        val labelWidth = with(LocalDensity.current) { 11.sp.toDp() * 4 }
        Column {
            if (pace != null) {
                Text(
                    text = paceLabel,
                    fontSize = 11.sp,
                    color = labelColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .padding(bottom = 4.dp)
                        // Centred over the mark, kept inside the tile at either end
                        .offset { IntOffset((markX - labelWidth / 2).roundToPx().coerceIn(0, (width - labelWidth).roundToPx()), 0) }
                        .width(labelWidth),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
            Canvas(modifier = Modifier.fillMaxWidth().height(14.dp)) {
                val barTop = 3.dp.toPx()
                val barHeight = 8.dp.toPx()
                val radius = androidx.compose.ui.geometry.CornerRadius(barHeight / 2)
                drawRoundRect(track, Offset(0f, barTop), Size(size.width, barHeight), radius)
                // Read while drawing, so the fill animates without recomposing the tile
                val filled = used()
                if (filled > 0f) drawRoundRect(fill, Offset(0f, barTop), Size(size.width * filled, barHeight), radius)
                if (pace != null) {
                    val x = size.width * pace
                    drawRoundRect(mark, Offset(x - 1.dp.toPx(), 0f), Size(2.dp.toPx(), size.height), androidx.compose.ui.geometry.CornerRadius(1.dp.toPx()))
                }
            }
        }
    }
}

/**
 * Home's Subscriptions tile: the monthly cost, then up to three plans that need you or renew in
 * the next two weeks, and a line for payees that look like subscriptions.
 */
@Composable
private fun SubscriptionsTile(
    summary: SubscriptionSummary,
    today: LocalDate,
    display: String,
    onViewAll: () -> Unit,
    onOpen: (Long) -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier
) {
    val colors = SpendlyTheme.colors
    TintedTile(tint = colors.quiet, modifier = modifier, shape = RoundedCornerShape(24.dp)) {
        val tile = SpendlyTheme.colors
        Column(modifier = Modifier.padding(20.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Subscriptions",
                    modifier = Modifier.semantics { heading() },
                    fontFamily = SpaceGroteskFontFamily,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = tile.textPrimary
                )
                if (!summary.isEmpty) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .semantics { contentDescription = "View all subscriptions" }
                            .clickable(role = Role.Button, onClick = onViewAll)
                    ) {
                        Text("View all", fontSize = 14.sp, color = tile.textSecondary)
                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = tile.textSecondary, modifier = Modifier.size(16.dp))
                    }
                }
            }
            if (summary.isEmpty) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "Add the plans you pay for to see what they cost and get a reminder before they renew.",
                    fontSize = 14.sp, lineHeight = 20.sp, color = tile.textSecondary
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Add subscription",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = tile.onPrimary,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onAdd)
                        .background(tile.primary)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                )
            } else {
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        formatMoney(currencySymbol(display), summary.monthly),
                        fontFamily = SpaceGroteskFontFamily, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = tile.textPrimary,
                        style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
                        modifier = Modifier.alignByBaseline()
                    )
                    Text(" a month · ${summary.activeCount} active", fontSize = 13.sp, color = tile.textSecondary, modifier = Modifier.alignByBaseline())
                }
                Spacer(Modifier.height(8.dp))
                val upcoming = summary.upcoming(today)
                when {
                    summary.rows.isEmpty() -> Text("No active subscriptions · ${summary.cancelled.size} cancelled", fontSize = 14.sp, color = tile.textSecondary)
                    upcoming.isEmpty() -> Text("Nothing renews in the next 2 weeks", fontSize = 14.sp, color = tile.textSecondary)
                    else -> upcoming.forEachIndexed { index, row ->
                        if (index > 0) HorizontalDivider(color = tile.divider, modifier = Modifier.padding(start = 56.dp))
                        SubscriptionRow(row, onClick = { onOpen(row.plan.id) })
                    }
                }
            }
            if (summary.suggestions.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onViewAll).padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(Modifier.size(6.dp).background(tile.tertiary, CircleShape))
                    Text(
                        if (summary.suggestions.size == 1) "${summary.suggestions.single().name} looks like a subscription"
                        else "${summary.suggestions.size} payments look like subscriptions",
                        fontSize = 13.sp, color = tile.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                    )
                    Text("Review", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = tile.textSecondary)
                    Icon(Icons.Default.ChevronRight, contentDescription = null, tint = tile.textSecondary, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

/** A reminder at the foot of the total tile, with an amber dot, that opens the list it's about. */
@Composable
private fun TileReminder(text: String, onClick: () -> Unit) {
    val tile = SpendlyTheme.colors
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .background(tile.containerHigh)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(Modifier.size(6.dp).background(tile.tertiary, CircleShape))
        Text(text = text, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = tile.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
