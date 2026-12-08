package com.example.spendly.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.example.spendly.ui.components.stitchCategoryColors
import com.example.spendly.ui.insights.heatRamp
import org.junit.Assert.assertTrue
import org.junit.Test

/** WCAG AA: 4.5:1 for text, 3:1 for bars and other shapes that carry meaning. */
class ContrastTest {
    private val themes = mapOf("Dark" to DarkSpendlyColors, "Black" to BlackSpendlyColors, "Light" to LightSpendlyColors)

    private fun ratio(fg: Color, bg: Color): Double {
        val a = fg.compositeOver(bg).luminance() + 0.05
        val b = bg.luminance() + 0.05
        return maxOf(a, b).toDouble() / minOf(a, b)
    }

    private fun check(what: String, fg: Color, bg: Color, needed: Double) {
        val r = ratio(fg, bg)
        assertTrue("$what is %.2f:1, needs %.1f:1".format(r, needed), r >= needed)
    }

    @Test
    fun mutedText_isReadableOnTilesAndTheBackground() = themes.forEach { (name, c) ->
        check("$name muted text on a tile", c.textMuted, c.cardBackground, 4.5)
        check("$name muted text on the background", c.textMuted, c.background, 4.5)
    }

    @Test
    fun mutedText_isReadableOnTheEmeraldTile() = themes.forEach { (name, c) ->
        val tint = c.tint(Emerald)
        check("$name muted text on the emerald tile", c.inTile(tint).textMuted, tint.background, 4.5)
    }

    @Test
    fun colouredText_isReadableOnItsOwnTile() = themes.forEach { (name, c) ->
        (stitchCategoryColors.mapKeys { it.key.name } + ("Emerald" to Emerald)).forEach { (hue, colour) ->
            val tint = c.tint(colour)
            check("$name $hue text on its tile", c.textHue(tint), tint.background, 4.5)
        }
    }

    @Test
    fun calendarNumbers_areReadableOnTheTwoStrongestHeatSteps() = themes.forEach { (name, c) ->
        val tile = c.inTile(c.tint(Emerald))
        heatRamp(tile.primary, tile.textPrimary).drop(3).forEachIndexed { i, step ->
            check("$name day number on heat step ${i + 3}", OnTintSafe, step.compositeOver(tile.cardBackground), 4.5)
        }
    }

    @Test
    fun restingBars_standOutFromTheTile() = themes.forEach { (name, c) ->
        check("$name unselected bar", c.restingBar, c.cardBackground, 3.0)
    }

    @Test
    fun dockLabels_areReadableAndTheSelectedTabStandsOut() = themes.forEach { (name, c) ->
        check("$name dock label", c.dockContent, c.dockBackground, 4.5)
        check("$name selected tab against the others", c.dockContentSelected, c.dockContent, 3.0)
    }
}
