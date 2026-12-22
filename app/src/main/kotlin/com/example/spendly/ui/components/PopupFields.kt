package com.example.spendly.ui.components

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import com.example.spendly.data.groupTyped
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import com.example.spendly.ui.theme.SpendlyTheme

/**
 * Colours for a text field in a dialog or sheet: a well a step away from the popup, with a
 * hairline edge at rest and a clear one while typing. The theme's own outline is transparent, so
 * without these the field looks like loose text until it's tapped.
 */
@Composable
fun popupFieldColors(): TextFieldColors {
    val colors = SpendlyTheme.colors
    return OutlinedTextFieldDefaults.colors(
        focusedContainerColor = colors.background,
        unfocusedContainerColor = colors.background,
        focusedBorderColor = colors.primary,
        unfocusedBorderColor = colors.textMuted.copy(alpha = 0.5f)
    )
}

/** Shows an amount field's digits with their commas; the text itself stays plain digits. */
data class GroupedAmount(private val symbol: String) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val shown = groupTyped(symbol, text.text)
        val cursor = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                var digits = 0
                shown.forEachIndexed { index, char ->
                    if (digits == offset) return index
                    if (char != ',') digits++
                }
                return shown.length
            }

            override fun transformedToOriginal(offset: Int): Int = shown.take(offset).count { it != ',' }
        }
        return TransformedText(AnnotatedString(shown), cursor)
    }
}
