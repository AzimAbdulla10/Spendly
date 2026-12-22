package com.example.spendly.widget

import com.example.spendly.data.formatMoney
import com.example.spendly.data.sumMoney
import com.example.spendly.data.model.spend
import com.example.spendly.data.model.isForeign
import com.example.spendly.data.model.ownSpend
import com.example.spendly.data.foreignSymbol
import com.example.spendly.data.currencySymbol
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.glance.action.Action
import androidx.glance.appwidget.action.actionStartActivity
import com.example.spendly.MainActivity
import com.example.spendly.SpendlyApplication
import com.example.spendly.data.model.Category
import com.example.spendly.data.model.Transaction
import com.example.spendly.data.model.TransactionSource
import com.example.spendly.data.model.TransactionStatus
import com.example.spendly.sms.SmsNotifier
import com.example.spendly.ui.components.stitchCategoryColors
import com.example.spendly.ui.theme.DarkSpendlyColors
import com.example.spendly.ui.theme.LightSpendlyColors
import com.example.spendly.ui.theme.TileTint
import com.example.spendly.ui.theme.TintList
import com.example.spendly.ui.theme.TintMoney
import com.example.spendly.ui.theme.TintSafe
import com.example.spendly.ui.theme.TintTime
import com.example.spendly.ui.theme.tint
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/** What the widgets show, read fresh from the database on every update. */
internal data class WidgetData(
    val monthName: String,
    val monthTotal: Double,                 // everything, converted to the display currency
    val homeTotal: Double,                  // the part paid in the display currency itself
    val homeCount: Int,
    val homeDaily: Double,
    val abroad: List<Pair<String, Double>>, // other currencies this month, as paid, biggest first
    val abroadConverted: Double,            // what those come to in the display currency
    val monthCount: Int,
    val dailyAverage: Double,
    val split: List<Pair<Category, Double>>, // this month, largest first
    val week: List<Double>,                 // last 7 days, today last
    val weekLabels: List<String>,
    val weekDays: List<String>,             // the same days by name, for the spoken summary
    val recent: List<Transaction>,
    val reviewCount: Int,
    val lastWeekTotal: Double,              // the 7 days before those
    val todayList: List<Transaction>,       // today's latest expenses
    val payees: List<String>                // who recent bank SMS expenses went to
) {
    val today get() = week.last()
    val weekTotal get() = week.sum()
}

/** How the widgets use colour, picked in the widget settings. */
object WidgetColour {
    /** Each widget gets a wash of its own colour. */
    const val TINTED = "TINTED"
    /** Neutral backgrounds; colour only in the bars, ring and dots, brighter on dark. */
    const val DATA = "DATA"
    /** Neutral backgrounds; each widget's big figure and label take its colour too. */
    const val FIGURES = "FIGURES"
}

/** Colours and amounts as the widget settings ask: the app's tile tints on a dark or light base. */
internal class WidgetStyle(
    private val light: Boolean,
    transparency: Int,
    colour: String,
    private val hideAmounts: Boolean,
    private val symbol: String
) {
    private val tinted = colour == WidgetColour.TINTED
    private val figures = colour == WidgetColour.FIGURES

    private val base = if (light) LightSpendlyColors else DarkSpendlyColors
    private val opacity = 1f - transparency.coerceIn(0, 100) / 100f

    val text = base.textPrimary
    val money: TileTint = base.tint(TintMoney)
    val time: TileTint = base.tint(TintTime)
    val list: TileTint = base.tint(TintList)
    val today: TileTint = base.tint(TintSafe)
    val close: TileTint = base.tint(TintTime)
    val over: TileTint = base.tint(Color(0xFFE2605C))
    val quickFill = base.cardBackground
    val quickSecondary = base.textSecondary
    val review = base.tertiary
    val muted = base.textSecondary
    // Seen on a see-through widget too: a divider line, green for good news and today, amber for the peak
    val outline = (if (light) Color.Black else Color.White).copy(alpha = 0.12f)
    val positive = bright(base.tint(TintSafe).accent)
    val highlight = bright(base.tint(TintTime).accent)
    // The same two as text: a darker shade on light widgets, where the bar colours are too pale to read
    val positiveText = if (light) base.tint(TintSafe).secondary else positive
    val highlightText = if (light) base.tint(TintTime).secondary else highlight
    val neutralBar = if (light) Color(0xFFDFE3EA) else Color(0xFF2A2F3A)
    val plusFill = base.primary
    val onPlus = base.onPrimary

    /** A widget's background: its own colour's wash when tinted, plain otherwise. */
    fun tileFill(tint: TileTint) = fill(if (tinted) tint.background else base.cardBackground)

    /** A tint's colour for a bar or a line of text, lifted like the rest on plain dark widgets. */
    fun accent(tint: TileTint) = bright(tint.accent)

    /** [accent] for text: a darker shade on light widgets so it stays readable. */
    fun accentText(tint: TileTint) = if (light) tint.secondary else accent(tint)

    /** A widget's header label. */
    fun label(tint: TileTint) = when {
        figures -> bright(tint.accent)
        tinted -> tint.secondary
        else -> muted
    }

    /** Secondary text under a figure. */
    fun sub(tint: TileTint) = if (tinted) tint.secondary else muted

    /** A widget's big figure. */
    fun figure(tint: TileTint) = if (figures) bright(tint.accent) else text

    /** A category's colour in bars, rings and dots. */
    fun cat(category: Category) = bright(stitchCategoryColors[category] ?: base.textMuted)

    // Without a coloured wash behind it, colour has to carry more on its own, so it's lifted on dark
    private fun bright(color: Color) = if (light || tinted) color else lerp(color, Color.White, 0.2f)

    fun category(category: Category): TileTint = base.tint(stitchCategoryColors[category] ?: base.textMuted)

    /** A widget's background with the chosen transparency; content stays fully opaque. */
    // Every widget keeps a soft wash even at full transparency, so its text never sits straight on the wallpaper
    fun fill(color: Color) = color.copy(alpha = color.alpha * maxOf(opacity, 0.45f))

    /** An amount for the spoken summary, or null when amounts are hidden, so nothing reads out as dots. */
    fun spoken(value: Double): String? = if (hideAmounts) null else amount(value)

    /** An amount in another currency, as paid: "AED 150". */
    fun foreign(code: String, value: Double): String =
        if (hideAmounts) "${foreignSymbol(code)}••" else formatMoney(foreignSymbol(code), value, if (value % 1.0 == 0.0) 0 else 2)

    /** A short figure for tight spots: ₹850, ₹4.6k, and lakhs for rupees, ₹1.2L. */
    fun compact(value: Double): String = when {
        hideAmounts -> "$symbol ••"
        symbol == "\u20B9" && value >= 100_000 -> "$symbol${String.format("%.1f", value / 100_000)}L"
        value >= 1000 -> "$symbol${String.format("%.1f", value / 1000)}k"
        else -> formatMoney(symbol, value)
    }

    fun amount(value: Double, decimals: Boolean = false): String =
        if (hideAmounts) "$symbol ••••" else formatMoney(symbol, value, if (decimals) 2 else 0)

    /** The big figure split so the decimals can be set smaller; blank decimals when amounts are hidden. */
    fun bigAmount(value: Double): Pair<String, String> {
        if (hideAmounts) return "$symbol ••••" to ""
        // Split on the phone's own decimal mark: "1.234,50" in German is 1,234 and 50 cents
        val point = java.text.DecimalFormatSymbols.getInstance().decimalSeparator
        val text = formatMoney(symbol, value, 2)
        return text.substringBeforeLast(point) to "$point${text.substringAfterLast(point, "00")}"
    }
}

internal suspend fun loadWidget(context: Context): Pair<WidgetData, WidgetStyle> {
    val app = context.applicationContext as SpendlyApplication
    val prefs = app.preferences
    val all = app.repository.getAllTransactions().first() // newest first
    val today = LocalDate.now()
    val month = YearMonth.from(today)
    val inMonth = all.filter { YearMonth.from(it.date) == month }
    val monthTotal = inMonth.sumMoney { it.spend }
    // As on Home: the big figure is what was paid in the display currency; the rest gets a line
    val (foreign, home) = inMonth.partition { it.isForeign }
    val homeTotal = home.sumMoney { it.spend }
    val days = (6 downTo 0).map { today.minusDays(it.toLong()) }
    val data = WidgetData(
        monthName = month.format(DateTimeFormatter.ofPattern("MMMM")),
        monthTotal = monthTotal,
        homeTotal = homeTotal,
        homeCount = home.count { it.spend > 0 },
        homeDaily = homeTotal / today.dayOfMonth,
        abroad = foreign.groupBy { it.currency }
            .map { (code, txs) -> Triple(code, txs.sumMoney { it.ownSpend }, txs.sumMoney { it.spend }) }
            .filter { it.second > 0 }
            .sortedByDescending { it.third }
            .map { it.first to it.second },
        abroadConverted = foreign.sumMoney { it.spend },
        monthCount = inMonth.count { it.spend > 0 },
        dailyAverage = monthTotal / today.dayOfMonth,
        split = inMonth.groupBy { it.category }
            .mapValues { (_, txs) -> txs.sumMoney { it.spend } }
            // A category whose expenses were all paid back has nothing to show, and a month of
            // only those would make the ring's share 0/0
            .filterValues { it > 0 }
            .entries.sortedByDescending { it.value }
            .map { it.key to it.value },
        week = days.map { day -> all.filter { it.date == day }.sumMoney { it.spend } },
        weekLabels = days.map { it.format(DateTimeFormatter.ofPattern("EEEEE")) },
        weekDays = days.mapIndexed { i, day ->
            when (i) {
                days.lastIndex -> "today"
                days.lastIndex - 1 -> "yesterday"
                else -> day.format(DateTimeFormatter.ofPattern("EEEE"))
            }
        },
        recent = all.take(3),
        reviewCount = all.count { it.status == TransactionStatus.NEEDS_REVIEW },
        lastWeekTotal = (13 downTo 7).map { today.minusDays(it.toLong()) }
            .sumOf { day -> all.filter { it.date == day }.sumMoney { it.spend } },
        todayList = all.filter { it.date == today }.take(3),
        payees = all.take(10)
            .filter { it.source == TransactionSource.SMS && it.merchant.isNotBlank() && it.merchant != "Unknown Merchant" }
            .map { it.merchant.substringBefore(' ') }
            .distinct()
            .take(2)
    )
    val style = WidgetStyle(
        light = prefs.widgetLightBackground,
        transparency = prefs.widgetTransparency,
        colour = prefs.widgetColour,
        hideAmounts = prefs.widgetHideAmounts,
        symbol = currencySymbol(prefs.defaultCurrency)
    )
    return data to style
}

/** Where a widget tap lands; MainActivity reads it from the launch intent. */
data class WidgetTarget(val screen: String, val category: String?)

object WidgetLaunch {
    const val EXTRA_SCREEN = "com.example.spendly.WIDGET_SCREEN"
    const val EXTRA_CATEGORY = "com.example.spendly.WIDGET_CATEGORY"
    const val HOME = "home"
    const val WEEK = "week"
    const val REVIEW = "review"
    const val ACTIVITY = "activity"
    const val ADD = "add"
}

/** Ignores the extras when Android replays the launching intent from Recents. */
fun Intent.widgetTarget(): WidgetTarget? {
    if (flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return null
    val screen = getStringExtra(WidgetLaunch.EXTRA_SCREEN) ?: return null
    return WidgetTarget(screen, getStringExtra(WidgetLaunch.EXTRA_CATEGORY))
}

private fun launch(context: Context, path: String) = Intent(context, MainActivity::class.java)
    // A distinct data URI per target keeps each tap's PendingIntent separate
    .setData(Uri.parse("spendly://widget/$path"))
    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

internal fun openScreen(context: Context, screen: String, category: Category? = null): Action =
    actionStartActivity(
        launch(context, listOfNotNull(screen, category?.name).joinToString("/"))
            .putExtra(WidgetLaunch.EXTRA_SCREEN, screen)
            .apply { category?.let { putExtra(WidgetLaunch.EXTRA_CATEGORY, it.name) } }
    )

internal fun openExpense(context: Context, id: Long): Action =
    actionStartActivity(launch(context, "expense/$id").putExtra(SmsNotifier.EXTRA_TRANSACTION_ID, id))

// What TalkBack reads for each widget: one sentence or two instead of scattered fragments.
// Amounts are left out when "Hide amounts" is on.

internal fun overviewSummary(data: WidgetData, style: WidgetStyle): String {
    val top = data.split.firstOrNull()
    val parts = buildList {
        add("Spendly, ${data.monthName}")
        if (top == null && data.abroad.isEmpty()) {
            add("No expenses yet")
        } else {
            style.spoken(data.homeTotal)?.let { total ->
                val also = if (data.abroad.isEmpty()) "" else " plus " +
                    data.abroad.joinToString(" and ") { (code, own) -> style.foreign(code, own) } +
                    ", about ${style.amount(data.abroadConverted)}"
                add("$total spent$also")
            }
            if (top != null && data.monthTotal > 0) {
                add("${top.first.displayName} leads at ${(top.second / data.monthTotal * 100).roundToInt()}%")
            }
        }
    }
    return parts.joinToString(". ") + "."
}

internal fun weekSummary(data: WidgetData, style: WidgetStyle): String {
    val change = if (data.lastWeekTotal > 0) ((data.weekTotal - data.lastWeekTotal) / data.lastWeekTotal * 100).roundToInt() else null
    val against = when {
        change == null -> null
        change > 0 -> "$change% more than last week"
        change < 0 -> "${-change}% less than last week"
        else -> "the same as last week"
    }
    val peak = data.week.indices.maxByOrNull { data.week[it] }?.takeIf { data.week[it] > 0 }
    val parts = buildList {
        add(listOfNotNull("This week", style.spoken(data.weekTotal), against).joinToString(", "))
        if (peak != null) {
            val day = data.weekDays[peak].let { if (it == "today" || it == "yesterday") it else "on $it" }
            add(listOfNotNull("Most $day", style.spoken(data.week[peak])).joinToString(", "))
        }
        if (peak != data.week.lastIndex) style.spoken(data.today)?.let { add("Today $it") }
    }
    return parts.joinToString(". ") + "."
}

internal fun todaySummary(data: WidgetData, style: WidgetStyle): String {
    val today = style.spoken(data.today)
    val average = style.spoken(data.dailyAverage)
    val parts = buildList {
        add(if (today == null) "Today" else "Today, $today spent")
        if (data.monthCount > 0) {
            val over = data.today > data.dailyAverage
            add(
                when {
                    average == null -> if (over) "Over your daily average" else "Within your daily average"
                    over -> "${style.amount(data.today - data.dailyAverage)} over your $average daily average"
                    else -> "${style.amount(data.dailyAverage - data.today)} left of your $average daily average"
                }
            )
        }
    }
    return parts.joinToString(". ") + "."
}

internal fun recentSummary(data: WidgetData): String =
    if (data.reviewCount > 0) "Recent expenses, ${data.reviewCount} to review" else "Recent expenses"
