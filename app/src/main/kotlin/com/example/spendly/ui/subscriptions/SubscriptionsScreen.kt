package com.example.spendly.ui.subscriptions

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.spendly.data.Fx
import com.example.spendly.data.currencySymbol
import com.example.spendly.data.foreignSymbol
import com.example.spendly.data.formatMoney
import com.example.spendly.subscriptions.PlanRow
import com.example.spendly.subscriptions.SubscriptionSuggestion
import com.example.spendly.subscriptions.SubscriptionSummary
import com.example.spendly.subscriptions.approx
import com.example.spendly.subscriptions.cycleWord
import com.example.spendly.subscriptions.dayMonth
import com.example.spendly.subscriptions.symbolFor
import com.example.spendly.subscriptions.weekdayDay
import com.example.spendly.ui.components.DockClearance
import com.example.spendly.ui.components.ScreenHeader
import com.example.spendly.ui.components.SpendlyCard
import com.example.spendly.ui.components.TintedTile
import com.example.spendly.ui.components.animateAmountAsState
import com.example.spendly.ui.components.stitchCategoryColors
import com.example.spendly.ui.theme.Emerald
import com.example.spendly.ui.theme.OnTintSafe
import com.example.spendly.ui.theme.SpaceGroteskFontFamily
import com.example.spendly.ui.theme.SpendlyTheme
import com.example.spendly.ui.theme.TintSafe
import com.example.spendly.ui.theme.getIcon
import com.example.spendly.ui.theme.quiet
import com.example.spendly.ui.theme.tint
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Why reminders might not reach the phone, shown at the top of the screen. */
enum class ReminderTrouble { OFF, LATE }

/**
 * Subscriptions: what the plans cost a month, what renews next and what needs you, plans that
 * were cancelled, and payees that look like subscriptions. None of it is added to Spent.
 */
@Composable
fun SubscriptionsScreen(
    summary: SubscriptionSummary,
    today: LocalDate,
    fx: Fx,
    trouble: ReminderTrouble?,
    lastCheck: Long?,
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onOpen: (Long) -> Unit,
    onAddRenewal: (PlanRow) -> Unit,
    onTrackSuggestion: (SubscriptionSuggestion) -> Unit,
    onDismissSuggestion: (SubscriptionSuggestion) -> Unit,
    onAllowNotifications: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SpendlyTheme.colors
    val context = LocalContext.current
    val display = fx.display

    Scaffold(modifier = modifier, containerColor = Color.Transparent, contentWindowInsets = WindowInsets(0.dp)) { _ ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                ScreenHeader(title = "Subscriptions", onBack = onBack) {
                    Surface(modifier = Modifier.size(40.dp), shape = CircleShape, color = colors.container, onClick = onAdd) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Add, contentDescription = "Add subscription", tint = colors.textPrimary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            if (trouble != null && summary.plans.isNotEmpty()) {
                item {
                    val (title, body, button) = when (trouble) {
                        ReminderTrouble.OFF -> Triple(
                            "Reminders are off",
                            "Android isn't letting Spendly show notifications, so trial and renewal reminders only appear here and on Home.",
                            "Allow"
                        )
                        ReminderTrouble.LATE -> Triple(
                            "Reminders may be late",
                            "Spendly last checked for reminders on ${lastCheck?.let { weekdayDay(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate()) } ?: "an earlier day"}. " +
                                "Your phone may be putting it to sleep: in Settings > Apps > Spendly > Battery, choose Unrestricted.",
                            "Open settings"
                        )
                    }
                    SpendlyCard(backgroundColor = colors.quiet.background) {
                        Column(Modifier.padding(20.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
                            Text(body, fontSize = 13.sp, lineHeight = 20.sp, color = colors.textSecondary)
                            Pill(button) {
                                if (trouble == ReminderTrouble.OFF) onAllowNotifications()
                                else context.startActivity(
                                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        }
                    }
                }
            }

            // The screen's one emerald tile: what the plans cost
            item {
                TintedTile(tint = colors.tint(Emerald)) {
                    val tile = SpendlyTheme.colors
                    val shown by animateAmountAsState(summary.monthly)
                    Column(
                        Modifier.padding(20.dp).clearAndSetSemantics {
                            contentDescription = if (summary.isEmpty) "No subscriptions yet"
                            else "Subscriptions cost about ${approx(display, summary.monthly)} a month, ${approx(display, summary.yearly)} a year, ${summary.activeCount} active"
                        }
                    ) {
                        Text("Every month", fontSize = 13.sp, color = tile.textSecondary)
                        Text(
                            text = formatMoney(currencySymbol(display), shown),
                            fontFamily = SpaceGroteskFontFamily,
                            fontSize = 40.sp,
                            fontWeight = FontWeight.Bold,
                            color = tile.textPrimary,
                            maxLines = 1,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                        Text(
                            text = if (summary.isEmpty) "No subscriptions yet" else "${approx(display, summary.yearly)} a year \u00B7 ${summary.activeCount} active",
                            fontSize = 13.sp,
                            color = tile.textMuted
                        )
                        if (summary.abroad.isNotEmpty() || summary.trialLines.isNotEmpty()) {
                            Spacer(Modifier.height(12.dp))
                            HorizontalDivider(color = tile.divider)
                            Spacer(Modifier.height(6.dp))
                            summary.abroad.forEach { line ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "${formatMoney(foreignSymbol(line.currency), line.own, 2)} a month",
                                        fontFamily = SpaceGroteskFontFamily, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = tile.textPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text("\u2248 ${approx(display, line.converted)}", fontSize = 13.sp, color = tile.textSecondary)
                                }
                            }
                            summary.trialLines.forEach { Text(it, fontSize = 13.sp, color = tile.textSecondary, modifier = Modifier.padding(vertical = 2.dp)) }
                        }
                    }
                }
            }

            if (summary.suggestions.isNotEmpty()) {
                item { SuggestionsCard(summary.suggestions, display, onTrackSuggestion, onDismissSuggestion) }
            }

            if (summary.isEmpty) {
                item {
                    SpendlyCard(backgroundColor = colors.quiet.background) {
                        Column(Modifier.padding(20.dp)) {
                            Text("Track a subscription", fontFamily = SpaceGroteskFontFamily, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Add the plans you pay for. Spendly shows what they cost each month and reminds you before a renewal or a free trial ends, so you can cancel in time.",
                                fontSize = 14.sp, lineHeight = 20.sp, color = colors.textSecondary
                            )
                            Spacer(Modifier.height(12.dp))
                            Pill("Add subscription", onClick = onAdd)
                            Spacer(Modifier.height(8.dp))
                            Text("Or open an expense and tap the repeat button at the top.", fontSize = 12.sp, color = colors.textMuted)
                        }
                    }
                }
            }

            if (summary.rows.isNotEmpty()) {
                item {
                    PlanTile("Next renewals", summary.rows, today, onOpen, onAddRenewal)
                }
            }
            if (summary.cancelled.isNotEmpty()) {
                item {
                    PlanTile("Cancelled", summary.cancelled, today, onOpen, null, dimAmounts = true)
                }
            }

            if (!summary.isEmpty) {
                item {
                    Text(
                        text = "These amounts aren't added to Spent. A renewal counts once it's an expense: from your bank's SMS, in your card bill, or when you tap Add.",
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = colors.textMuted,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }

            item { Spacer(Modifier.navigationBarsPadding().height(DockClearance)) }
        }
    }
}

@Composable
private fun PlanTile(
    title: String,
    rows: List<PlanRow>,
    today: LocalDate,
    onOpen: (Long) -> Unit,
    onAddRenewal: ((PlanRow) -> Unit)?,
    dimAmounts: Boolean = false
) {
    val colors = SpendlyTheme.colors
    TintedTile(tint = colors.quiet) {
        val tile = SpendlyTheme.colors
        Column(Modifier.padding(20.dp)) {
            Text(
                title,
                fontFamily = SpaceGroteskFontFamily, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = tile.textPrimary,
                modifier = Modifier.semantics { heading() }
            )
            Spacer(Modifier.height(8.dp))
            rows.forEachIndexed { index, row ->
                if (index > 0) HorizontalDivider(color = tile.divider, modifier = Modifier.padding(start = 56.dp))
                SubscriptionRow(row, onClick = { onOpen(row.plan.id) }, onAdd = onAddRenewal?.let { add -> { add(row) } }, dimAmount = dimAmounts)
            }
        }
    }
}

/**
 * One plan: its category's icon, the name over a caption that says what it needs (amber when it
 * needs you), and the price as billed. [onAdd] shows the green Add pill when a renewal waits.
 */
@Composable
fun SubscriptionRow(row: PlanRow, onClick: () -> Unit, onAdd: (() -> Unit)? = null, dimAmount: Boolean = false) {
    val colors = SpendlyTheme.colors
    val plan = row.plan
    val canAdd = onAdd != null && row.addCharge != null
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) {
                contentDescription = "${plan.name}, ${row.price} ${row.per}, ${row.caption}"
                if (canAdd) customActions = listOf(CustomAccessibilityAction("Add expense") { onAdd!!(); true })
            }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(Modifier.size(40.dp).background(colors.containerHigh, CircleShape), contentAlignment = Alignment.Center) {
            Icon(plan.category.getIcon(), contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(18.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(plan.name, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                // Level with the caption's first line when it wraps
                Box(Modifier.padding(top = 6.dp).size(6.dp).background(stitchCategoryColors[plan.category] ?: colors.textMuted, CircleShape))
                Text(
                    row.caption,
                    fontSize = 12.sp,
                    color = if (row.amber) colors.tertiary else colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        // Narrow enough that the caption beside it keeps a line to itself; a long note wraps instead
        Column(horizontalAlignment = Alignment.End, modifier = Modifier.widthIn(max = 104.dp)) {
            Text(
                row.price,
                fontFamily = SpaceGroteskFontFamily,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = if (dimAmount) colors.textSecondary else colors.textPrimary,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(row.per, fontSize = 12.sp, color = colors.textSecondary, textAlign = TextAlign.End, modifier = Modifier.weight(1f, fill = false))
                if (canAdd) {
                    Text(
                        "Add",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = OnTintSafe,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClick = onAdd!!)
                            .background(TintSafe)
                            .padding(horizontal = 10.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

/** Payees that look like subscriptions: Track opens the sheet filled in, the cross says it isn't one. */
@Composable
private fun SuggestionsCard(
    suggestions: List<SubscriptionSuggestion>,
    display: String,
    onTrack: (SubscriptionSuggestion) -> Unit,
    onDismiss: (SubscriptionSuggestion) -> Unit
) {
    val colors = SpendlyTheme.colors
    TintedTile(tint = colors.quiet) {
        val tile = SpendlyTheme.colors
        Column(Modifier.padding(20.dp)) {
            Text(
                if (suggestions.size == 1) "Looks like a subscription" else "These look like subscriptions",
                fontFamily = SpaceGroteskFontFamily, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = tile.textPrimary,
                modifier = Modifier.semantics { heading() }
            )
            Spacer(Modifier.height(4.dp))
            Text("Spendly noticed these in your expenses. Nothing is tracked until you tap Track.", fontSize = 12.sp, color = tile.textSecondary)
            Spacer(Modifier.height(8.dp))
            suggestions.forEachIndexed { index, s ->
                if (index > 0) HorizontalDivider(color = tile.divider)
                val price = formatMoney(symbolFor(s.currency, display), s.amount, 2)
                val caption = "$price ${cycleWord(s.cycle, s.cycleDays)} \u00B7 ${s.count} payments since ${dayMonth(s.firstDate)}".let {
                    // Wraps between phrases, never inside a date
                    it.replace("since ${dayMonth(s.firstDate)}", "since\u00A0" + dayMonth(s.firstDate).replace(' ', '\u00A0'))
                }
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(Modifier.weight(1f).semantics(mergeDescendants = true) { }) {
                        Text(s.name, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = tile.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(caption, fontSize = 12.sp, color = tile.textSecondary)
                    }
                    Text(
                        "Track",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = OnTintSafe,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(role = Role.Button) { onTrack(s) }
                            .semantics { contentDescription = "Track ${s.name}" }
                            .background(TintSafe)
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                    Box(
                        Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button) { onDismiss(s) }
                            .semantics { contentDescription = "${s.name} isn't a subscription" },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null, tint = tile.textSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

/** A primary pill: near-white on dark, the screen's one bright control. */
@Composable
internal fun Pill(text: String, onClick: () -> Unit) {
    val colors = SpendlyTheme.colors
    Text(
        text = text,
        fontSize = 14.sp,
        fontWeight = FontWeight.Medium,
        color = colors.onPrimary,
        modifier = Modifier
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .background(colors.primary)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    )
}
