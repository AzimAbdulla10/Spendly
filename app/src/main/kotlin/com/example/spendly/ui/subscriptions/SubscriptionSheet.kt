package com.example.spendly.ui.subscriptions

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.spendly.data.Fx
import com.example.spendly.data.currencySymbol
import com.example.spendly.data.model.Category
import com.example.spendly.data.model.Cycle
import com.example.spendly.data.model.PaidBy
import com.example.spendly.data.model.Subscription
import com.example.spendly.data.model.SubscriptionStatus
import com.example.spendly.data.supportedCurrencies
import com.example.spendly.subscriptions.PlanRow
import com.example.spendly.subscriptions.SubscriptionDraft
import com.example.spendly.subscriptions.approx
import com.example.spendly.subscriptions.cancelBy
import com.example.spendly.subscriptions.cycleWord
import com.example.spendly.subscriptions.dayMonth
import com.example.spendly.subscriptions.isOnTrial
import com.example.spendly.subscriptions.nextCancellable
import com.example.spendly.subscriptions.nextCharge
import com.example.spendly.subscriptions.priceText
import com.example.spendly.subscriptions.recentBankNotice
import com.example.spendly.subscriptions.scheduleCaption
import com.example.spendly.subscriptions.toPlan
import com.example.spendly.subscriptions.weekdayDay
import com.example.spendly.ui.components.GroupedAmount
import com.example.spendly.ui.components.popupFieldColors
import com.example.spendly.ui.theme.OnTintSafe
import com.example.spendly.ui.theme.SpaceGroteskFontFamily
import com.example.spendly.ui.theme.SpendlyTheme
import com.example.spendly.ui.theme.TintSafe
import com.example.spendly.ui.theme.getIcon
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** What the sheet's buttons do with a saved plan. */
class SheetActions(
    val onSave: (plan: Subscription, recordedUpTo: LocalDate?) -> Unit,
    val onAddRenewal: (LocalDate) -> Unit = {},
    val onSkipRenewal: (LocalDate) -> Unit = {},
    val onRemindToCancel: () -> Unit = {},
    val onKeep: () -> Unit = {},
    val onCancelled: () -> Unit = {},
    val onDelete: () -> Unit = {}
)

private val QuickPicks = listOf("Netflix", "Spotify", "YouTube Premium", "JioHotstar", "Amazon Prime", "Google One")
private val RemindChoices = listOf(0 to "Off", 1 to "1 day", 3 to "3 days", 7 to "7 days")
private val PillDate = DateTimeFormatter.ofPattern("EEE, d MMM yyyy")

private fun typed(amount: Double): String =
    if (amount % 1.0 == 0.0) amount.toLong().toString() else String.format(java.util.Locale.US, "%.2f", amount).trimEnd('0').trimEnd('.')

/**
 * The subscription sheet: a new plan ([plan] null, filled in from [draft]: blank, from an expense
 * or from a suggestion), or a saved one with its renewal waiting ([row]) and what can be done
 * with it: remind me to cancel, cancelled, keep it, subscribed again, delete.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SubscriptionSheet(
    plan: Subscription?,
    draft: SubscriptionDraft,
    row: PlanRow?,
    today: LocalDate,
    fx: Fx,
    actions: SheetActions,
    onDismiss: () -> Unit
) {
    val colors = SpendlyTheme.colors
    val display = fx.display
    var name by rememberSaveable { mutableStateOf(draft.name) }
    var amountText by rememberSaveable { mutableStateOf(draft.amount?.let(::typed).orEmpty()) }
    var currency by rememberSaveable { mutableStateOf(draft.currency) }
    var cycle by rememberSaveable { mutableStateOf(draft.cycle) }
    var daysText by rememberSaveable { mutableStateOf(draft.cycleDays.toString()) }
    // A date chosen in the picker becomes the anchor; otherwise the stored one is kept
    var picked by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    var freeTrial by rememberSaveable { mutableStateOf(draft.freeTrial) }
    var paidBy by rememberSaveable { mutableStateOf(draft.paidBy) }
    var remindDays by rememberSaveable { mutableStateOf(draft.remindDays) }
    // Until a reminder pill is tapped, it follows the cycle and the trial switch
    var remindTouched by rememberSaveable { mutableStateOf(plan != null) }
    var category by rememberSaveable { mutableStateOf(draft.category) }
    var resubscribing by rememberSaveable { mutableStateOf(false) }
    var pickingDate by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    fun followReminder() {
        if (!remindTouched) remindDays = when {
            freeTrial -> 3
            cycle == Cycle.YEARLY || cycle == Cycle.QUARTERLY -> 7
            else -> 0
        }
    }

    val days = daysText.toIntOrNull()
    val amount = amountText.toDoubleOrNull()?.takeIf { it > 0 && it < 1e12 }
    val anchor = picked ?: draft.anchor
    val current = draft.copy(
        name = name, amount = amount, currency = currency, cycle = cycle, cycleDays = days ?: 28,
        freeTrial = freeTrial, paidBy = paidBy, remindDays = remindDays, category = category
    )
    // The schedule alone, so the date shows before a price is typed
    val schedule = anchor?.let { current.copy(amount = 1.0).toPlan(it) }
    // The next charge still to come: after one already in the expenses
    val recorded = listOfNotNull(draft.recordedUpTo, plan?.lastRecorded.takeIf { plan?.anchor == anchor }).maxOrNull()
    val shownDate = picked ?: schedule?.nextCharge(recorded?.let { maxOf(today, it.plusDays(1)) } ?: today)
    val built = anchor?.let { a ->
        current.toPlan(a, base = plan)?.let { if (resubscribing) it.copy(status = SubscriptionStatus.ACTIVE, cancelledOn = null) else it }
    }
    val daysOk = cycle != Cycle.DAYS || (days != null && days in 7..365)
    val cancelled = plan?.status == SubscriptionStatus.CANCELLED && !resubscribing
    val canSave = name.isNotBlank() && amount != null && shownDate != null && paidBy != null && daysOk && built != null &&
        (plan == null || resubscribing || built != plan)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.popup
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = when {
                        plan != null -> plan.name
                        draft.note != null -> "Track as a subscription"
                        else -> "New subscription"
                    },
                    fontFamily = SpaceGroteskFontFamily, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary
                )
                if (plan == null && draft.note != null) Text(draft.note, fontSize = 12.sp, color = colors.textSecondary)
                if (plan != null) StatusLines(plan, today, fx)
            }

            // A plan marked to cancel opens on the decision it was opened for
            if (plan?.status == SubscriptionStatus.TO_CANCEL) {
                WideButton("I've cancelled it", filled = true) { actions.onCancelled() }
                QuietButton("Keep it") { actions.onKeep() }
            }

            if (plan != null && row != null && plan.status != SubscriptionStatus.CANCELLED) RenewalBlock(plan, row, display, actions)

            if (cancelled) {
                Text("${plan!!.priceText(display)} ${cycleWordOf(plan)}", fontSize = 14.sp, color = colors.textSecondary)
                WideButton("I've subscribed again", filled = false) { resubscribing = true }
                QuietButton("Delete subscription", danger = true) { confirmDelete = true }
                Box(Modifier.padding(bottom = 4.dp))
            } else {
                // Name, with quick picks while it's empty
                val focus = remember { FocusRequester() }
                // Filled in from an expense with no name to go on: start typing one
                LaunchedEffect(Unit) { if (plan == null && draft.note != null && draft.name.isBlank()) focus.requestFocus() }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(60) },
                    label = { Text("Name") },
                    placeholder = { Text("e.g. Netflix") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    shape = RoundedCornerShape(14.dp),
                    colors = popupFieldColors(),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus)
                )
                if (name.isBlank()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        QuickPicks.forEach { pick -> Chip(pick, selected = false) { name = pick } }
                    }
                }

                // Price, in its own currency
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    var menu by remember { mutableStateOf(false) }
                    Box {
                        Row(
                            Modifier.clip(CircleShape).clickable(role = Role.Button) { menu = true }.background(colors.containerHigh)
                                .padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(currencyLabel(currency), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
                            Icon(Icons.Default.ArrowDropDown, contentDescription = "Currency", tint = colors.textSecondary)
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = colors.popup) {
                            supportedCurrencies.forEach { code ->
                                DropdownMenuItem(text = { Text(currencyLabel(code), color = colors.textPrimary) }, onClick = { currency = code; menu = false })
                            }
                        }
                    }
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { text ->
                            val clean = text.filter { it.isDigit() || it == '.' }
                            val whole = clean.substringBefore('.')
                            if (whole.length <= 9 && clean.count { it == '.' } <= 1 && clean.substringAfter('.', "").length <= 2) amountText = clean
                        },
                        label = { Text("Price") },
                        singleLine = true,
                        visualTransformation = GroupedAmount(currencySymbol(currency)),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(14.dp),
                        colors = popupFieldColors(),
                        modifier = Modifier.weight(1f)
                    )
                }
                val rate = fx.rate(currency)
                if (currency != display && amount != null && rate != null) {
                    Text("\u2248 ${approx(display, amount * rate)} at today's rate", fontSize = 12.sp, color = colors.textSecondary)
                }

                // How often
                Label("How often")
                FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(Cycle.WEEKLY to "Weekly", Cycle.MONTHLY to "Monthly", Cycle.QUARTERLY to "Every 3 months", Cycle.YEARLY to "Yearly", Cycle.DAYS to "Custom")
                        .forEach { (c, label) -> Chip(label, selected = cycle == c, radio = true) { cycle = c; followReminder() } }
                }
                if (cycle == Cycle.DAYS) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Every", fontSize = 14.sp, color = colors.textPrimary)
                        OutlinedTextField(
                            value = daysText,
                            onValueChange = { daysText = it.filter(Char::isDigit).take(3) },
                            singleLine = true,
                            isError = !daysOk,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = RoundedCornerShape(14.dp),
                            colors = popupFieldColors(),
                            modifier = Modifier.width(88.dp)
                        )
                        Text("days", fontSize = 14.sp, color = colors.textPrimary)
                    }
                    if (!daysOk) Text("Between 7 and 365 days", fontSize = 12.sp, color = colors.error)
                }

                // When it renews (or the trial ends)
                Label(if (freeTrial) "Free trial ends" else "Renews on")
                Row(
                    Modifier.clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button) { pickingDate = true }.background(colors.containerHigh)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Outlined.CalendarToday, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                    Text(shownDate?.format(PillDate) ?: "Choose a date", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
                }
                if (anchor != null && daysOk) {
                    Text(scheduleCaption(cycle, days ?: 28, anchor), fontSize = 12.sp, color = colors.textSecondary)
                }

                // Free trial
                Row(
                    Modifier.fillMaxWidth()
                        .toggleable(value = freeTrial, role = Role.Switch) { freeTrial = it; followReminder() },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Free trial", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
                        Text("Nothing to pay until the date above. Spendly reminds you before it ends and on the last day", fontSize = 12.sp, color = colors.textSecondary)
                    }
                    Switch(
                        checked = freeTrial,
                        onCheckedChange = null,
                        // As in Settings: the theme's outline is transparent, so an off switch needs a track of its own
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.onPrimary,
                            checkedTrackColor = colors.primary,
                            checkedBorderColor = Color.Transparent,
                            uncheckedThumbColor = Color.White,
                            uncheckedTrackColor = colors.containerHigh,
                            uncheckedBorderColor = if (colors.isDark) Color.Transparent else colors.textMuted
                        )
                    )
                }

                // Paid by: how each renewal gets counted
                Label("Paid by")
                FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(PaidBy.BANK to "UPI or bank", PaidBy.CREDIT_CARD to "Credit card", PaidBy.OTHER to "Other")
                        .forEach { (p, label) -> Chip(label, selected = paidBy == p, radio = true) { paidBy = p } }
                }
                Text(
                    when (paidBy) {
                        null -> "Choose one, so Spendly knows how each renewal gets counted"
                        PaidBy.BANK -> "Your bank's SMS adds each renewal to your expenses"
                        PaidBy.CREDIT_CARD -> "Counted when you pay the card bill from your bank, so Spendly adds nothing"
                        PaidBy.OTHER -> "Debit card, cash or anything else: Spendly asks you to add each renewal"
                    },
                    fontSize = 12.sp, color = colors.textSecondary
                )

                // Reminder before it renews
                Label("Remind me before it renews")
                FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    RemindChoices.forEach { (d, label) -> Chip(label, selected = remindDays == d, radio = true) { remindDays = d; remindTouched = true } }
                }
                if (freeTrial) Text("Plus a last reminder the day before", fontSize = 12.sp, color = colors.textSecondary)

                // Category of the renewal expense
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Category", fontSize = 14.sp, color = colors.textPrimary, modifier = Modifier.weight(1f))
                    var menu by remember { mutableStateOf(false) }
                    Box {
                        Row(
                            Modifier.clip(CircleShape).clickable(role = Role.Button) { menu = true }.background(colors.containerHigh)
                                .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(category.getIcon(), contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                            Text(category.displayName, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
                            Icon(Icons.Default.ArrowDropDown, contentDescription = "Category", tint = colors.textSecondary)
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = colors.popup) {
                            Category.entries.forEach { c ->
                                DropdownMenuItem(
                                    leadingIcon = { Icon(c.getIcon(), contentDescription = null, tint = colors.textSecondary) },
                                    text = { Text(c.displayName, color = colors.textPrimary) },
                                    onClick = { category = c; menu = false }
                                )
                            }
                        }
                    }
                }

                WideButton(
                    text = if (plan == null || resubscribing) "Save subscription" else "Save changes",
                    filled = true,
                    enabled = canSave
                ) { built?.let { actions.onSave(it, draft.recordedUpTo) } }

                if (plan != null && !resubscribing) {
                    when (plan.status) {
                        SubscriptionStatus.ACTIVE -> {
                            WideButton("Remind me to cancel", filled = false) { actions.onRemindToCancel() }
                            val next = plan.nextCancellable(today)
                            val last = dayMonth(cancelBy(next))
                            Text(
                                if (plan.remindDays > 0) "Spendly reminds you on ${dayMonth(next.minusDays(plan.remindDays.toLong()))} and on $last, the last day to cancel"
                                else "Spendly reminds you on $last, the last day to cancel",
                                fontSize = 12.sp, color = colors.textSecondary
                            )
                            QuietButton("I've cancelled it") { actions.onCancelled() }
                            QuietButton("Delete subscription", danger = true) { confirmDelete = true }
                        }
                        else -> QuietButton("Delete subscription", danger = true) { confirmDelete = true }
                    }
                }
            }
        }
    }

    if (pickingDate) {
        // The picker works in UTC days: today up to two years ahead
        val start = today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val end = today.plusYears(2).plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val state = rememberDatePickerState(
            initialSelectedDateMillis = (shownDate?.takeIf { !it.isBefore(today) } ?: today).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis in start until end
                override fun isSelectableYear(year: Int) = year in today.year..today.year + 2
            }
        )
        DatePickerDialog(
            onDismissRequest = { pickingDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { picked = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    pickingDate = false
                }) { Text("Done") }
            },
            dismissButton = { TextButton(onClick = { pickingDate = false }) { Text("Cancel") } }
        ) { DatePicker(state = state, showModeToggle = false) }
    }

    if (confirmDelete && plan != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = colors.popup,
            title = { Text("Delete ${plan.name}?", color = colors.textPrimary) },
            text = { Text("It's removed from your subscriptions. Expenses already recorded stay.", color = colors.textSecondary) },
            confirmButton = { TextButton(onClick = { confirmDelete = false; actions.onDelete() }) { Text("Delete", color = colors.error) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
        )
    }
}

private fun cycleWordOf(plan: Subscription) = cycleWord(plan.cycle, if (plan.cycleDays == 0) 28 else plan.cycleDays)

private fun currencyLabel(code: String): String = currencySymbol(code).trim().takeIf { it != code }?.let { "$it $code" } ?: code

/** Under the title: a plan you mean to cancel, a bank's AutoPay notice, a trial, or when it was cancelled. */
@Composable
private fun StatusLines(plan: Subscription, today: LocalDate, fx: Fx) {
    val colors = SpendlyTheme.colors
    val next = plan.nextCancellable(today)
    when (plan.status) {
        SubscriptionStatus.TO_CANCEL -> {
            Text("You plan to cancel this by ${weekdayDay(cancelBy(next))}", fontSize = 13.sp, color = colors.tertiary)
            if (plan.recentBankNotice(today)) Text("Your bank sent an AutoPay notice for it ${if (plan.bankNoticeOn == today) "today" else "on ${dayMonth(plan.bankNoticeOn!!)}"}", fontSize = 13.sp, color = colors.tertiary)
            if (plan.paidBy == PaidBy.BANK) Text("Cancelling in ${plan.name}, or stopping the AutoPay in your UPI app, both end it", fontSize = 12.sp, color = colors.textSecondary)
        }
        SubscriptionStatus.CANCELLED -> {
            val on = plan.cancelledOn
            val until = on?.let { plan.nextCharge(it.plusDays(1)) }
            Text(
                when {
                    on == null -> "Cancelled"
                    until != null && today.isBefore(until) -> "Cancelled ${dayMonth(on)} \u00B7 access until ${dayMonth(until)}"
                    else -> "Cancelled ${dayMonth(on)}"
                },
                fontSize = 13.sp, color = colors.textSecondary
            )
            if (plan.recentBankNotice(today)) Text("Your bank says AutoPay is still on. Stop it in your UPI app", fontSize = 13.sp, color = colors.tertiary)
        }
        SubscriptionStatus.ACTIVE -> Unit
    }
    if (plan.status != SubscriptionStatus.CANCELLED && plan.isOnTrial(today)) {
        Text("Free until ${dayMonth(plan.anchor)}, then ${plan.priceText(fx.display)} ${cycleWordOf(plan)}", fontSize = 13.sp, color = colors.textSecondary)
    }
}

/** A renewal waiting: add it with one tap, or say it wasn't charged. */
@Composable
private fun RenewalBlock(plan: Subscription, row: PlanRow, display: String, actions: SheetActions) {
    val colors = SpendlyTheme.colors
    val price = plan.priceText(display)
    row.addCharge?.let { charge ->
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (charge == LocalDate.now()) "Renews today" else "Renewed on ${dayMonth(charge)}", fontSize = 13.sp, color = colors.textSecondary)
            Text(
                "Add $price for ${dayMonth(charge)}",
                fontSize = 15.sp, fontWeight = FontWeight.Medium, color = OnTintSafe, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button) { actions.onAddRenewal(charge) }
                    .background(TintSafe).padding(vertical = 14.dp)
            )
            QuietButton("Skip, it wasn't charged") { actions.onSkipRenewal(charge) }
        }
    }
    row.missingCharge?.let { charge ->
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("No bank SMS seen for ${dayMonth(charge)}", fontSize = 13.sp, color = colors.textSecondary)
            QuietButton("Add $price yourself") { actions.onAddRenewal(charge) }
            QuietButton("Skip, it wasn't charged") { actions.onSkipRenewal(charge) }
        }
    }
}

@Composable
private fun Label(text: String) = Text(text, fontSize = 13.sp, color = SpendlyTheme.colors.textSecondary)

@Composable
private fun Chip(text: String, selected: Boolean, radio: Boolean = false, onClick: () -> Unit) {
    val colors = SpendlyTheme.colors
    Text(
        text = text,
        fontSize = 14.sp,
        fontWeight = FontWeight.Medium,
        color = if (selected) colors.onPrimary else colors.textPrimary,
        modifier = Modifier
            .clip(CircleShape)
            .then(
                if (radio) Modifier.selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
                else Modifier.clickable(role = Role.Button, onClick = onClick)
            )
            .background(if (selected) colors.primary else colors.containerHigh)
            .padding(horizontal = 14.dp, vertical = 9.dp)
    )
}

@Composable
private fun WideButton(text: String, filled: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val colors = SpendlyTheme.colors
    Text(
        text = text,
        fontSize = 15.sp,
        fontWeight = FontWeight.Medium,
        color = if (filled) colors.onPrimary else colors.textPrimary,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.4f)
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .background(if (filled) colors.primary else colors.containerHigh)
            .padding(vertical = 14.dp)
    )
}

@Composable
private fun QuietButton(text: String, danger: Boolean = false, onClick: () -> Unit) {
    val colors = SpendlyTheme.colors
    Text(
        text = text,
        fontSize = 14.sp,
        fontWeight = FontWeight.Medium,
        color = if (danger) colors.error else colors.textPrimary,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 10.dp)
    )
}
