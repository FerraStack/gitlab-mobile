package com.cboyxd.gitlab

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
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

  private fun checkIn(content: @androidx.compose.runtime.Composable () -> Unit) {
    rule.setContent { MaterialTheme { content() } }
    rule.onNodeWithText("Name").assertExists()
  }

  @Test fun r01_alert_not_platform_width() = checkIn {
    AlertDialog(
      onDismissRequest = {}, confirmButton = {},
      properties = DialogProperties(usePlatformDefaultWidth = false),
      text = { OutlinedTextField("", {}, label = { Text("Name") }) },
    )
  }

  @Test fun r02_dialog_wide_box_no_field() = checkIn {
    Dialog(onDismissRequest = {}) { Surface { Box(Modifier.width(500.dp).height(60.dp)) { Text("Name") } } }
  }

  @Test fun r03_dialog_narrow_field() = checkIn {
    Dialog(onDismissRequest = {}) { Surface { Box(Modifier.width(150.dp)) { OutlinedTextField("", {}, label = { Text("Name") }, modifier = Modifier.fillMaxWidth()) } } }
  }

  @Test fun r04_dialog_basic_field_narrow() = checkIn {
    Dialog(onDismissRequest = {}) { Surface { Box(Modifier.width(100.dp)) { BasicTextField("Name", {}) } } }
  }

  @Test fun r05_dialog_small_content() = checkIn {
    Dialog(onDismissRequest = {}) { Surface { Box(Modifier.width(100.dp).height(40.dp)) { Text("Name") } } }
  }

  @Test fun r06_dialog_tall_box() = checkIn {
    Dialog(onDismissRequest = {}) { Surface { Box(Modifier.width(100.dp).height(1200.dp)) { Text("Name") } } }
  }

  @Test @Config(qualifiers = "w500dp-h900dp-xxhdpi", sdk = [36])
  fun r07_w500() = checkIn {
    AlertDialog(onDismissRequest = {}, confirmButton = {}, text = { OutlinedTextField("", {}, label = { Text("Name") }) })
  }

  @Test @Config(qualifiers = "w560dp-h900dp-xxhdpi", sdk = [36])
  fun r08_w560() = checkIn {
    AlertDialog(onDismissRequest = {}, confirmButton = {}, text = { OutlinedTextField("", {}, label = { Text("Name") }) })
  }

  @Test fun r09_plain_dialog_column_field_in_scroll_free_surface() = checkIn {
    Dialog(onDismissRequest = {}) { Surface { Column { OutlinedTextField("", {}, label = { Text("Name") }, modifier = Modifier.width(200.dp)) } } }
  }

  @Test fun r10_alert_text_only_wide_phone() = checkIn {
    AlertDialog(onDismissRequest = {}, confirmButton = {}, text = { Text("Name") })
  }

  @Test fun r11_alert_not_platform_width_wrapped() = checkIn {
    AlertDialog(
      onDismissRequest = {}, confirmButton = {},
      properties = DialogProperties(usePlatformDefaultWidth = false),
      modifier = Modifier.width(300.dp),
      text = { OutlinedTextField("", {}, label = { Text("Name") }) },
    )
  }
}
