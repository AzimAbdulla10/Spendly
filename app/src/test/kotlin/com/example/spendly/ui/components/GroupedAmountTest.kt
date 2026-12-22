package com.example.spendly.ui.components

import androidx.compose.ui.text.AnnotatedString
import org.junit.Assert.assertEquals
import org.junit.Test

class GroupedAmountTest {
    @Test
    fun cursor_staysBesideTheSameDigit() {
        val shown = GroupedAmount("\u20B9").filter(AnnotatedString("123456"))
        assertEquals("1,23,456", shown.text.text)
        // Every place in the typed digits comes back to itself through the commas
        (0..6).forEach { assertEquals(it, shown.offsetMapping.transformedToOriginal(shown.offsetMapping.originalToTransformed(it))) }
        assertEquals(8, shown.offsetMapping.originalToTransformed(6))
        assertEquals(1, shown.offsetMapping.transformedToOriginal(2))
    }
}
