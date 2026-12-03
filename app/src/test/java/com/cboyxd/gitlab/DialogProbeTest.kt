package com.cboyxd.gitlab

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** TEMPORARY bisect probe for the dialog idle hang; removed before the final head. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [36])
class DialogProbeTest {
  @get:Rule val rule = createComposeRule()

  private fun check(width: Int? = null) {
    var seen = ""
    rule.setContent { MaterialTheme {
      val c = LocalConfiguration.current
      seen = "w=${c.screenWidthDp} h=${c.screenHeightDp} sw=${c.smallestScreenWidthDp}"
      AlertDialog(onDismissRequest = {}, confirmButton = {}, text = { OutlinedTextField("", {}, label = { Text("Name") }) })
    } }
    rule.onNodeWithText("Name").assertExists()
    println("probe configuration $seen")
    if (width != null) assertEquals(width, seen.substringAfter("w=").substringBefore(' ').toInt())
  }

  @Test @Config(qualifiers = "+sw600dp")
  fun s1_plus_sw600() = check(width = 411)

  @Test @Config(qualifiers = "sw600dp-w411dp-h914dp-xxhdpi")
  fun s2_explicit_sw600() = check(width = 411)

  @Test @Config(qualifiers = "sw600dp-w800dp-h200dp-land-xxhdpi")
  fun s3_landscape_short_sw600() = check(width = 800)

  @Test fun s4_default_pixel8_reference() = check()
}
