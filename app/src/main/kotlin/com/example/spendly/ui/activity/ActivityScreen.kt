package com.example.spendly.ui.activity

import java.time.YearMonth
import androidx.compose.foundation.layout.imePadding
import com.example.spendly.data.formatMoney
import com.example.spendly.data.sumMoney
import com.example.spendly.data.model.owedAmount
import com.example.spendly.data.model.spend
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.spendly.data.model.Category
import com.example.spendly.data.model.Transaction
import com.example.spendly.data.model.TransactionStatus
import com.example.spendly.ui.components.DockClearance
import com.example.spendly.ui.components.LocalToday
import com.example.spendly.ui.components.ScreenHeader
import com.example.spendly.ui.components.TransactionRows
import com.example.spendly.ui.components.rememberSeenIds
import com.example.spendly.ui.theme.GeistFontFamily
import com.example.spendly.ui.theme.SpaceGroteskFontFamily
import com.example.spendly.ui.theme.SpendlyTheme
import com.example.spendly.ui.theme.quiet
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading

enum class ActivityFilter { ALL, REVIEW, OWED }

/**
 * Every expense, newest first, a tile per day with the day's total. Search looks at the item,
 * payee, category and amount; the pills narrow it to what needs review or to one category.
 */
@Composable
fun ActivityScreen(
    transactions: List<Transaction>,
    onTransactionClick: (Long) -> Unit,
    onConfirm: (Long) -> Unit,
    onConfirmAll: () -> Unit,
    onPaid: (Long) -> Unit = {},
    modifier: Modifier = Modifier,
    currencySymbol: String = "\u20B9",
    initialFilter: ActivityFilter = ActivityFilter.ALL
) {
    val colors = SpendlyTheme.colors
    var reviewOnly by rememberSaveable { mutableStateOf(initialFilter == ActivityFilter.REVIEW) }
    var category by rememberSaveable { mutableStateOf<Category?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var paidBackOnly by rememberSaveable { mutableStateOf(false) }
    var owedOnly by rememberSaveable { mutableStateOf(initialFilter == ActivityFilter.OWED) }
    val owedTotal = remember(transactions) { transactions.sumMoney { it.owedAmount } }
    val anyPaidBack = remember(transactions) { transactions.any { it.paidBack } }

    val reviewCount = remember(transactions) { transactions.count { it.status == TransactionStatus.NEEDS_REVIEW } }
    val usedCategories = remember(transactions) {
        transactions.groupingBy { it.category }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
    }
    // The list arrives newest first, so filtering and grouping keep that order. Worked out again
    // only when the list or a filter changes, not on every recomposition
    val days = remember(transactions, reviewOnly, category, paidBackOnly, owedOnly, query) {
        val words = query.trim().lowercase().split(" ").filter { it.isNotEmpty() }
        transactions.filter { tx ->
            (!reviewOnly || tx.status == TransactionStatus.NEEDS_REVIEW) &&
                (category == null || tx.category == category) &&
                (!paidBackOnly || tx.paidBack) &&
                (!owedOnly || tx.owed) &&
                words.all { word ->
                    tx.item.lowercase().contains(word) || tx.merchant.lowercase().contains(word) ||
                        tx.category.displayName.lowercase().contains(word) || String.format("%.2f", tx.amount).contains(word)
                }
        }.groupBy { it.date }.entries.toList()
    }
    val monthTotals = remember(days) {
        days.groupBy { YearMonth.from(it.key) }.mapValues { (_, list) -> list.flatMap { it.value }.sumMoney { it.spend } }
    }
    val today = LocalToday.current
    // Tracked across every day's tile, so an expense that starts a new day still arrives in green
    val seen = rememberSeenIds(transactions.map { it.id })

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0.dp)
    ) { _ ->
        Column(
            modifier = modifier
                .fillMaxSize()
                .statusBarsPadding()
                // The results end above the keyboard, so the last one can always be reached
                .imePadding()
        ) {
            ScreenHeader(title = "Activity", modifier = Modifier.padding(horizontal = 16.dp))

            // Search
            Row(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .padding(top = 12.dp)
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(CircleShape)
                    .background(colors.container)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Search, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    textStyle = TextStyle(fontFamily = GeistFontFamily, fontSize = 14.sp, color = colors.textPrimary),
                    cursorBrush = SolidColor(colors.primary),
                    modifier = Modifier.weight(1f).semantics { contentDescription = "Search expenses" },
                    decorationBox = { field ->
                        if (query.isEmpty()) {
                            Text("Search expenses", fontSize = 14.sp, color = colors.textSecondary)
                        }
                        field()
                    }
                )
                if (query.isNotEmpty()) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Clear search",
                        tint = colors.textSecondary,
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable { query = "" }
                            .padding(5.dp)
                    )
                }
            }

            // Filters: all, what needs a check, then each category in use
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterPill("All", selected = !reviewOnly && !paidBackOnly && !owedOnly && category == null) {
                        reviewOnly = false
                        paidBackOnly = false
                        owedOnly = false
                        category = null
                    }
                }
                if (reviewCount > 0 || reviewOnly) {
                    item {
                        FilterPill("Needs review", selected = reviewOnly, detail = "$reviewCount") { reviewOnly = !reviewOnly }
                    }
                }
                if (owedTotal > 0 || owedOnly) {
                    item {
                        FilterPill(
                            "Owed",
                            selected = owedOnly,
                            detail = formatMoney(currencySymbol, owedTotal).takeIf { owedTotal > 0 }
                        ) { owedOnly = !owedOnly }
                    }
                }
                if (anyPaidBack || paidBackOnly) {
                    item {
                        FilterPill("Paid back", selected = paidBackOnly) { paidBackOnly = !paidBackOnly }
                    }
                }
                items(usedCategories) { cat ->
                    FilterPill(cat.displayName, selected = category == cat) { category = if (category == cat) null else cat }
                }
            }

            if (days.isEmpty()) {
                val searching = query.isNotBlank() || category != null || paidBackOnly
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
                ) {
                    Text(
                        text = when {
                            searching -> "No matching expenses"
                            reviewOnly -> "Nothing to review"
                            owedOnly -> "Nothing owed to you"
                            else -> "No expenses yet"
                        },
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.textPrimary
                    )
                    Text(
                        text = when {
                            searching -> "Try another word, or clear the filters"
                            reviewOnly -> "Every SMS expense has been checked"
                            owedOnly -> "Everyone has paid you back"
                            else -> "Tap + to add your first expense"
                        },
                        fontSize = 14.sp,
                        color = colors.textSecondary
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // While narrowed down: how many are shown and what they come to
                    if (reviewOnly || paidBackOnly || owedOnly || category != null || query.isNotBlank()) {
                        item(key = "results") {
                            val shown = days.flatMap { it.value }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${shown.size} ${if (shown.size == 1) "expense" else "expenses"}, " +
                                        formatMoney(currencySymbol, shown.sumMoney { it.spend }),
                                    fontSize = 13.sp,
                                    color = colors.textSecondary
                                )
                                if (reviewOnly && reviewCount > 1) {
                                    Text(
                                        text = "Confirm all $reviewCount",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = colors.textPrimary,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .clickable(role = Role.Button, onClick = onConfirmAll)
                                            .background(colors.container)
                                            .padding(horizontal = 14.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                    days.forEachIndexed { index, (date, dayTransactions) ->
                        // Each earlier month opens with its name and total; this month's is on Home
                        val month = YearMonth.from(date)
                        if (month != YearMonth.from(today) && (index == 0 || YearMonth.from(days[index - 1].key) != month)) {
                            item(key = "month_$month") {
                                // The month's name and its total, read together as one heading
                                Row(
                                    modifier = Modifier
                                        .animateItem()
                                        .fillMaxWidth()
                                        .padding(top = if (index == 0) 4.dp else 24.dp)
                                        .semantics(mergeDescendants = true) { heading() },
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Bottom
                                ) {
                                    Text(
                                        text = month.format(DateTimeFormatter.ofPattern(if (month.year == today.year) "MMMM" else "MMMM yyyy")),
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = formatMoney(currencySymbol, monthTotals[month] ?: 0.0),
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = colors.textPrimary
                                    )
                                }
                            }
                        }
                        item(key = date.toString()) {
                            Row(
                                modifier = Modifier
                                    .animateItem()
                                    .fillMaxWidth()
                                    .padding(top = 16.dp)
                                    // One heading per day, read with its total: "Today, ₹1,234"
                                    .semantics(mergeDescendants = true) { heading() },
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = when (date) {
                                        today -> "Today"
                                        today.minusDays(1) -> "Yesterday"
                                        else -> date.format(DateTimeFormatter.ofPattern(if (date.year == today.year) "EEEE, d MMM" else "d MMM yyyy"))
                                    },
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.textSecondary
                                )
                                Text(
                                    text = formatMoney(currencySymbol, dayTransactions.sumMoney { it.spend }),
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.textSecondary
                                )
                            }
                        }
                        item(key = "${date}_card") {
                            // The day's expenses sit on the page under their heading, not in a tile
                            TransactionRows(
                                transactions = dayTransactions,
                                onTransactionClick = onTransactionClick,
                                currencySymbol = currencySymbol,
                                onConfirm = onConfirm,
                                onPaid = onPaid,
                                screenSeen = seen,
                                showDate = false,
                                modifier = Modifier.animateItem()
                            )
                        }
                    }
                    // Room to scroll the last day clear of the dock
                    item { Spacer(Modifier.navigationBarsPadding().height(DockClearance)) }
                }
            }
        }
    }
}

@Composable
private fun FilterPill(label: String, selected: Boolean, detail: String? = null, onClick: () -> Unit) {
    val colors = SpendlyTheme.colors
    val muted = if (selected) colors.onPrimary.copy(alpha = 0.6f) else colors.textMuted
    Text(
        // A count or amount follows the name, quieter, instead of a dot between them
        text = if (detail == null) AnnotatedString(label) else buildAnnotatedString {
            append(label)
            withStyle(SpanStyle(color = muted, fontWeight = FontWeight.Normal)) { append("  $detail") }
        },
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        color = if (selected) colors.onPrimary else colors.textSecondary,
        modifier = Modifier
            .clip(CircleShape)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .background(if (selected) colors.primary else colors.container)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    )
}
