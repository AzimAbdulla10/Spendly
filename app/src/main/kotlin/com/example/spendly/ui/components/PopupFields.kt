package com.example.spendly.ui.components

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
