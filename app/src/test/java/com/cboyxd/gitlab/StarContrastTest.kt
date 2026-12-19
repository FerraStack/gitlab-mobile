package com.cboyxd.gitlab

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.cboyxd.gitlab.ui.components.Tone
import com.cboyxd.gitlab.ui.components.stateColors
import com.cboyxd.gitlab.ui.theme.DarkGlColors
import com.cboyxd.gitlab.ui.theme.GlColors
import com.cboyxd.gitlab.ui.theme.LightGlColors
import org.junit.Assert.assertTrue
import org.junit.Test

/** The filled star is a graphical control state: it needs 3:1 on every surface that carries it. */
class StarContrastTest {
  private fun contrast(a: Color, b: Color): Double {
    val hi = maxOf(a.luminance(), b.luminance()).toDouble()
    val lo = minOf(a.luminance(), b.luminance()).toDouble()
    return (hi + 0.05) / (lo + 0.05)
  }

  private fun check(name: String, colors: GlColors) {
    // List rows sit on bg, the project page's star button on surface2, its header band on sunken.
    for ((surface, color) in listOf("bg" to colors.bg, "surface2" to colors.surface2, "sunken" to colors.sunken, "surface" to colors.surface)) {
      val ratio = contrast(colors.star, color)
      assertTrue("$name star on $surface is $ratio:1", ratio >= 3.0)
    }
  }

  @Test fun status_badges_hold_text_contrast_in_both_themes() {
    for (colors in listOf(LightGlColors, DarkGlColors)) {
      for (tone in Tone.entries) {
        val (bg, fg) = stateColors(colors, tone)
        assertTrue("$tone contrast is ${contrast(bg, fg)}:1", contrast(bg, fg) >= 4.5)
      }
      assertTrue(stateColors(colors, Tone.Info).first != colors.primarySolid)
    }
  }

  @Test fun light_star_holds_three_to_one() = check("light", LightGlColors)
  @Test fun dark_star_holds_three_to_one() = check("dark", DarkGlColors)
}
