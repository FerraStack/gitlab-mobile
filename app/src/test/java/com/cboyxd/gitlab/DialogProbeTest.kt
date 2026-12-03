package com.cboyxd.gitlab

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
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

  private fun fieldInAlert() {
    rule.setContent { MaterialTheme {
      AlertDialog(onDismissRequest = {}, confirmButton = {}, text = { OutlinedTextField("", {}, label = { Text("Name") }) })
    } }
    rule.onNodeWithText("Name").assertExists()
  }

  @Test fun p01_pixel8_material_alert_field() = fieldInAlert()

  @Test fun p02_basic_text_field_in_dialog() {
    rule.setContent { MaterialTheme { Dialog(onDismissRequest = {}) { Surface { Column { BasicTextField("hello", {}) } } } } }
    rule.onNodeWithText("hello").assertExists()
  }

  @Test fun p03_disabled_field_in_dialog() {
    rule.setContent { MaterialTheme { Dialog(onDismissRequest = {}) { Surface { Column {
      OutlinedTextField("", {}, label = { Text("Name") }, enabled = false)
    } } } } }
    rule.onNodeWithText("Name").assertExists()
  }

  @Test @Config(qualifiers = "w411dp-h914dp-xhdpi", sdk = [36])
  fun p04_phone_xhdpi() = fieldInAlert()

  @Test @Config(qualifiers = "w800dp-h900dp-xxhdpi", sdk = [36])
  fun p05_wide_portrait_xxhdpi() = fieldInAlert()

  @Test @Config(qualifiers = "w1280dp-h800dp-xhdpi", sdk = [36])
  fun p06_tablet_control() = fieldInAlert()

  @Test fun p07_no_dialog_control() {
    rule.setContent { MaterialTheme { OutlinedTextField("", {}, label = { Text("Name") }) } }
    rule.onNodeWithText("Name").assertExists()
  }

  @Test fun p08_not_platform_width() {
    rule.setContent { MaterialTheme {
      Dialog(onDismissRequest = {}, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface { Column { OutlinedTextField("", {}, label = { Text("Name") }) } }
      }
    } }
    rule.onNodeWithText("Name").assertExists()
  }

  @Test @Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [35])
  fun p09_sdk35() = fieldInAlert()

  @Test fun p10_paused_clock() {
    rule.mainClock.autoAdvance = false
    rule.setContent { MaterialTheme {
      AlertDialog(onDismissRequest = {}, confirmButton = {}, text = { OutlinedTextField("", {}, label = { Text("Name") }) })
    } }
    rule.mainClock.advanceTimeBy(500)
    rule.onNodeWithText("Name").assertExists()
  }

  @Test @Config(qualifiers = "w411dp-h914dp-xxhdpi", sdk = [36])
  fun p11_phone_xxhdpi_explicit() = fieldInAlert()

  @Test @Config(qualifiers = "w600dp-h900dp-xxhdpi", sdk = [36])
  fun p12_w600_xxhdpi() = fieldInAlert()
}
