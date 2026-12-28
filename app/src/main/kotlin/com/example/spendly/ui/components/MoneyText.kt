package com.example.spendly.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em

/**
 * An amount with its paise drawn smaller and in [paise]'s colour: "₹1,420" leads and ".00" stays
 * readable without competing. Only a trailing two-digit fraction is styled.
 */
fun quietPaise(text: String, paise: Color): AnnotatedString {
    val dot = text.lastIndexOf('.')
    if (dot < 0 || text.length - dot != 3 || !text.substring(dot + 1).all { it.isDigit() }) return AnnotatedString(text)
    return buildAnnotatedString {
        append(text.substring(0, dot))
        withStyle(SpanStyle(fontSize = 0.74.em, color = paise, fontWeight = FontWeight.Normal)) { append(text.substring(dot)) }
    }
}

/**
 * A big total with its currency symbol at half size, raised to the top of the figures and in
 * [symbolColor], the way a price tag sets it, so the number itself carries the line.
 */
fun raisedSymbol(text: String, symbol: String, symbolColor: Color): AnnotatedString {
    if (symbol.isBlank() || !text.startsWith(symbol)) return AnnotatedString(text)
    return buildAnnotatedString {
        withStyle(
            SpanStyle(
                fontSize = 0.5.em,
                baselineShift = BaselineShift(0.36f),
                color = symbolColor,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.12.em
            )
        ) { append(symbol.trimEnd()) }
        append(text.substring(symbol.length).trimStart())
    }
}
