package com.cboyxd.gitlab

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.window.Dialog
import com.cboyxd.gitlab.ui.components.GlButton
import com.cboyxd.gitlab.ui.components.GlChip
import com.cboyxd.gitlab.ui.theme.GitLabTheme
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** TEMPORARY bisect probe for the dialog idle hang; removed before the final head. */
@OptIn(ExperimentalLayoutApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [36])
class DialogProbeTest {
  @get:Rule val rule = createComposeRule()

  @Test fun a_alert_dialog_text_field() {
    rule.setContent { GitLabTheme(reducedMotion = true) {
      AlertDialog(onDismissRequest = {}, confirmButton = {}, text = { OutlinedTextField("", {}, label = { Text("Name") }) })
    } }
    rule.onNodeWithText("Name").performTextReplacement("x")
  }

  @Test fun b_plain_dialog_text_field() {
    rule.setContent { GitLabTheme(reducedMotion = true) {
      Dialog(onDismissRequest = {}) { Surface { Column { OutlinedTextField("", {}, label = { Text("Name") }) } } }
    } }
    rule.onNodeWithText("Name").performTextReplacement("x")
  }

  @Test fun c_plain_dialog_stateful_text_field() {
    rule.setContent { GitLabTheme(reducedMotion = true) {
      var q by remember { mutableStateOf("") }
      Dialog(onDismissRequest = {}) { Surface { Column { OutlinedTextField(q, { q = it }, label = { Text("Name") }, singleLine = true) } } }
    } }
    rule.onNodeWithText("Name").performTextReplacement("x")
  }

  @Test fun d_dialog_button_only() {
    rule.setContent { GitLabTheme(reducedMotion = true) {
      Dialog(onDismissRequest = {}) { Surface { Column { GlButton("Cancel", onClick = {}, modifier = Modifier.fillMaxWidth()) } } }
    } }
    rule.onNodeWithText("Cancel").assertExists()
  }

  @Test fun e_alert_dialog_gl_buttons() {
    rule.setContent { GitLabTheme(reducedMotion = true) {
      AlertDialog(onDismissRequest = {}, confirmButton = { GlButton("Create project", onClick = {}) }, dismissButton = { GlButton("Cancel", onClick = {}) }, text = { Text("hi") })
    } }
    rule.onNodeWithText("Cancel").assertExists()
  }

  @Test fun f_alert_dialog_scroll_flow_chips() {
    rule.setContent { GitLabTheme(reducedMotion = true) {
      AlertDialog(onDismissRequest = {}, confirmButton = {}, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
          FlowRow { listOf("Private", "Internal", "Public").forEach { GlChip(it, selected = false, onClick = {}) } }
        }
      })
    } }
    rule.onNodeWithText("Public").assertExists()
  }

  @Test fun g_alert_dialog_multiline_field() {
    rule.setContent { GitLabTheme(reducedMotion = true) {
      AlertDialog(onDismissRequest = {}, confirmButton = {}, text = {
        Column { OutlinedTextField("", {}, label = { Text("Description") }, minLines = 2, maxLines = 4, modifier = Modifier.fillMaxWidth()) }
      })
    } }
    rule.onNodeWithText("Description").assertExists()
  }
}
