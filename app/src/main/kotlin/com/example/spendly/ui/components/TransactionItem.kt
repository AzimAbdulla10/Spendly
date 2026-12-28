package com.example.spendly.ui.components

import com.example.spendly.data.formatMoney
import com.example.spendly.data.foreignSymbol
import com.example.spendly.data.model.converted
import com.example.spendly.data.model.isForeign
import com.example.spendly.data.model.ownOwed
import com.example.spendly.data.model.ownSpend
import com.example.spendly.data.model.spend
import com.example.spendly.data.model.owedAmount
import com.example.spendly.ui.theme.OnTintSafe
import com.example.spendly.ui.theme.TintSafe
import com.example.spendly.data.currencySymbol
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.spendly.data.model.Transaction
import com.example.spendly.data.model.TransactionSource
import com.example.spendly.data.model.TransactionStatus
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.example.spendly.ui.theme.SpaceGroteskFontFamily
import com.example.spendly.ui.theme.SpendlyTheme
import com.example.spendly.ui.theme.getIcon
import java.time.format.DateTimeFormatter

/**
 * Today's date for labels such as "Today" and "Yesterday". Provided from the view model, which
 * refreshes it when the app returns to the front, so a screen left open past midnight moves on.
 */
val LocalToday = compositionLocalOf { java.time.LocalDate.now() }

// Made once rather than per row
private val DayMonth = DateTimeFormatter.ofPattern("d MMM")
private val DayMonthYear = DateTimeFormatter.ofPattern("d MMM yyyy")
private val Clock24 = DateTimeFormatter.ofPattern("HH:mm")
private val Clock12 = DateTimeFormatter.ofPattern("h:mm a")

@Composable
fun TransactionItem(
    transaction: Transaction,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    currencySymbol: String = "₹",
    // Off where a heading above already names the day, leaving just the time
    showDate: Boolean = true,
    // Given on lists where an SMS expense can be confirmed in place, without opening it
    onConfirm: (() -> Unit)? = null,
    // Given on lists where an owed expense can be marked paid in place
    onPaid: (() -> Unit)? = null
) {
    val colors = SpendlyTheme.colors
    val catColor = stitchCategoryColors[transaction.category] ?: colors.textMuted
    val today = LocalToday.current
    // Clock patterns go on transaction.time (a LocalTime), never on the LocalDate
    val is24Hour = android.text.format.DateFormat.is24HourFormat(LocalContext.current)
    val formattedTime = transaction.time?.format(if (is24Hour) Clock24 else Clock12)
    // Today's rows say when in the day; older ones just the day, and only where no heading names it
    val whenLabel = when {
        !showDate -> formattedTime
        transaction.date == today -> formattedTime ?: "Today"
        transaction.date == today.minusDays(1) -> "Yesterday"
        else -> transaction.date.format(if (transaction.date.year == today.year) DayMonth else DayMonthYear)
    }.orEmpty()
    // Always the amount as it was paid, in its own currency; totals do the converting
    val ownSymbol = if (transaction.isForeign) foreignSymbol(transaction.currency) else currencySymbol(transaction.currency)
    // What happens to the money, in one caption: owed is amber, settled is quiet
    val moneyCaption = if (transaction.status == TransactionStatus.NEEDS_REVIEW) null else when {
        transaction.owed && transaction.myShare != null -> "${formatMoney(ownSymbol, transaction.ownOwed)} owed"
        transaction.owed -> "Owed back"
        transaction.myShare != null -> "My share ${formatMoney(ownSymbol, transaction.ownSpend)}"
        transaction.paidBack -> "Paid back"
        // In another currency: what it comes to in the one totals are shown in
        transaction.isForeign -> "\u2248 ${formatMoney(currencySymbol, transaction.converted)}"
        else -> null
    }
    val hasMoneyCaption = moneyCaption != null || transaction.status == TransactionStatus.NEEDS_REVIEW

    Row(
        modifier = modifier
            .fillMaxWidth()
            // Grows past 56dp when the phone's font size is large, rather than clipping
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Leading category badge: the one mark of the category, in its own hue on a faint wash of it
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(catColor.copy(alpha = if (colors.isDark) 0.16f else 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = transaction.category.getIcon(),
                // The caption under the title already names the category
                contentDescription = null,
                // A shade darker on the light theme, where the bright hues lose contrast
                tint = if (colors.isDark) catColor else lerp(catColor, Color.Black, 0.25f),
                modifier = Modifier.size(18.dp)
            )
        }

        // Title & metadata
        Column(modifier = Modifier.weight(1f)) {
            val merchantLabel = transaction.merchant.takeIf {
                it.isNotBlank() && it != transaction.category.displayName && it != "Unknown Merchant"
            }
            // The item leads; without one (SMS imports) the payee does, and failing that the category
            val title = transaction.item.ifBlank { merchantLabel ?: transaction.category.displayName }
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val meta = listOfNotNull(
                transaction.category.displayName.takeIf { it != title },
                merchantLabel.takeIf { it != title }
            ).joinToString(" at ")
            // The time sits under the amount, unless a caption about the money needs that place
            val left = listOfNotNull(meta.takeIf { it.isNotEmpty() }, whenLabel.takeIf { hasMoneyCaption }).joinToString(", ")
            val fromSms = transaction.source == TransactionSource.SMS
            if (left.isNotEmpty() || fromSms) Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (left.isNotEmpty()) {
                    Text(
                        text = left,
                        fontSize = 13.sp,
                        color = colors.textSecondary,
                        fontWeight = FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
                // Signature: quiet mark on entries read from a bank SMS
                if (fromSms) {
                    Icon(
                        imageVector = Icons.Outlined.Sms,
                        contentDescription = "From bank SMS",
                        tint = colors.textMuted,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }

        // Trailing amount (Space Grotesk, tabular). Everything here is spending, so no minus sign
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = quietPaise(formatMoney(ownSymbol, transaction.amount, 2), colors.textSecondary),
                fontFamily = SpaceGroteskFontFamily,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                // Paid back: still on record, but dimmed because none of it counts
                color = if (transaction.spend == 0.0) colors.textSecondary else colors.textPrimary,
                style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
            )
            if (!hasMoneyCaption && whenLabel.isNotEmpty()) {
                Text(text = whenLabel, fontSize = 13.sp, color = colors.textSecondary, maxLines = 1)
            }
            if (transaction.status != TransactionStatus.NEEDS_REVIEW) {
                val caption = moneyCaption
                if (caption != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = caption,
                            fontSize = 13.sp,
                            color = if (transaction.owed) colors.tertiary else colors.textSecondary
                        )
                        if (transaction.owed && onPaid != null) {
                            Text(
                                text = "Paid",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = OnTintSafe,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .pillTouchArea(onClick = onPaid)
                                    .clip(CircleShape)
                                    .background(TintSafe)
                                    .padding(horizontal = 10.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
            if (transaction.status == TransactionStatus.NEEDS_REVIEW) {
                if (onConfirm != null) {
                    Text(
                        text = "Confirm",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = OnTintSafe,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .pillTouchArea(onClick = onConfirm)
                            .clip(CircleShape)
                            .background(TintSafe)
                            .padding(horizontal = 10.dp, vertical = 2.dp)
                    )
                } else {
                    Text(
                        text = "Needs review",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Normal,
                        color = colors.tertiary
                    )
                }
            }
        }
    }
}

/**
 * Lets a small pill inside a row take taps a little way around it, so a near-miss confirms
 * rather than opening the expense. The extra area is placed outside the pill's own bounds, so
 * the row keeps its height.
 */
private fun Modifier.pillTouchArea(onClick: () -> Unit): Modifier = this
    .layout { measurable, constraints ->
        val h = 10.dp.roundToPx()
        val v = 12.dp.roundToPx()
        val placeable = measurable.measure(constraints.offset(2 * h, 2 * v))
        layout(placeable.width - 2 * h, placeable.height - 2 * v) { placeable.place(-h, -v) }
    }
    .clickable(role = Role.Button, onClick = onClick)
    .padding(horizontal = 10.dp, vertical = 12.dp)

