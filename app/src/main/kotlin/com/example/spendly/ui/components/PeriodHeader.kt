package com.example.spendly.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.spendly.ui.theme.Motion
import com.example.spendly.ui.theme.SpaceGroteskFontFamily
import com.example.spendly.ui.theme.SpendlyTheme
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

/**
 * The month a screen shows, between arrows that step one at a time; tapping its name opens the
 * grid to jump further. The next arrow stops at the current month.
 */
@Composable
fun MonthHeader(
    month: YearMonth,
    onMonthSelected: (YearMonth) -> Unit,
    today: LocalDate,
    modifier: Modifier = Modifier
) {
    PeriodHeader(
        period = month,
        label = { it.format(DateTimeFormatter.ofPattern("MMMM yyyy")) },
        unit = "month",
        hasNext = month < YearMonth.from(today),
        onPrevious = { onMonthSelected(month.minusMonths(1)) },
        onNext = { onMonthSelected(month.plusMonths(1)) },
        modifier = modifier
    ) { expanded, close ->
        MonthPickerMenu(
            expanded = expanded,
            selected = month,
            onDismiss = close,
            onSelect = {
                onMonthSelected(it)
                close()
            }
        )
    }
}

/** A screen's title when it's a period of time: its [label] between two arrows, opening [picker] on a tap. */
@Composable
fun <T> PeriodHeader(
    period: T,
    label: (T) -> String,
    unit: String,
    hasNext: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    picker: @Composable (expanded: Boolean, close: () -> Unit) -> Unit
) {
    val colors = SpendlyTheme.colors
    var picking by remember { mutableStateOf(false) }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PeriodStepButton(Icons.Default.ChevronLeft, "Previous $unit", enabled = true, onClick = onPrevious)
        Box(Modifier.weight(1f, fill = false)) {
            AnimatedContent(
                targetState = period,
                transitionSpec = { fadeIn(Motion.fadeInAfter()) togetherWith fadeOut(Motion.fadeOutFirst()) },
                label = "periodTitle",
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClickLabel = "Choose $unit") { picking = true }
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            ) { shown ->
                Text(
                    text = label(shown),
                    modifier = Modifier.semantics { heading() },
                    fontFamily = SpaceGroteskFontFamily,
                    // A long range, or a large font size, shrinks to fit rather than being cut off
                    autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = 24.sp),
                    maxLines = 1,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    letterSpacing = (-0.2).sp
                )
            }
            picker(picking) { picking = false }
        }
        PeriodStepButton(Icons.Default.ChevronRight, "Next $unit", enabled = hasNext, onClick = onNext)
    }
}

/** A round arrow beside a period's name; dimmed when there's nowhere to go. */
@Composable
private fun PeriodStepButton(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    val colors = SpendlyTheme.colors
    Surface(
        modifier = Modifier.size(32.dp),
        shape = CircleShape,
        color = colors.container,
        border = BorderStroke(1.dp, colors.border),
        enabled = enabled,
        onClick = onClick
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                icon,
                contentDescription = label,
                tint = if (enabled) colors.textSecondary else colors.textMuted.copy(alpha = 0.4f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
