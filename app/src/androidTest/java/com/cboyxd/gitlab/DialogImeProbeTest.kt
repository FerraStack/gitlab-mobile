package com.cboyxd.gitlab

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import android.provider.Settings
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** TEMPORARY probe: where does a text-field dialog sit against the real keyboard in landscape? */
@RunWith(AndroidJUnit4::class)
class DialogImeProbeTest {
  @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
  private val instrumentation = InstrumentationRegistry.getInstrumentation()
  private val device = UiDevice.getInstance(instrumentation)

  @After fun unfreeze() = device.unfreezeRotation()

  @Composable
  private fun Form(properties: DialogProperties, modifier: Modifier, titleInScroll: Boolean) {
    val title: (@Composable () -> Unit)? = if (titleInScroll) null else {
      { Text("New project") }
    }
    AlertDialog(
      onDismissRequest = {},
      properties = properties,
      modifier = modifier,
      title = title,
      text = {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(0.dp)) {
          if (titleInScroll) Text("New project")
          OutlinedTextField("", {}, label = { Text("Name") }, singleLine = true)
          OutlinedTextField("", {}, label = { Text("Description (optional)") }, minLines = 2, maxLines = 4)
          Text("Visibility")
          Text("Private Internal Public")
          Text("Name is already taken")
        }
      },
      confirmButton = { Button(onClick = {}) { Text("Create project") } },
      dismissButton = { Button(onClick = {}) { Text("Cancel") } },
    )
  }

  private fun probe(variant: String, properties: DialogProperties, modifier: Modifier, titleInScroll: Boolean = false) {
    device.setOrientationLandscape()
    rule.waitUntil(10_000) { rule.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE }
    rule.runOnUiThread { rule.activity.enableEdgeToEdge() }
    rule.setContent { Form(properties, modifier, titleInScroll) }
    rule.waitForIdle()
    val ime = checkNotNull(Settings.Secure.getString(instrumentation.targetContext.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)).substringBefore('/')
    rule.onNodeWithText("Name").performClick()
    check(device.wait(Until.hasObject(By.pkg(ime)), 10_000)) { "no keyboard" }
    rule.waitForIdle()
    Thread.sleep(1500)
    val keyboard = device.findObjects(By.pkg(ime)).map { it.visibleBounds }.filter { it.height() >= 100 }.minOfOrNull { it.top }
    val lines = mutableListOf("variant $variant keyboardTop $keyboard screen ${device.displayWidth}x${device.displayHeight}")
    for (label in listOf("New project", "Name", "Description (optional)", "Name is already taken", "Cancel", "Create project")) {
      val node = device.findObject(By.textContains(label))
      lines += "  $label -> ${node?.visibleBounds}"
    }
    val folder = File(rule.activity.getExternalFilesDir(null), "ui-audit").apply { mkdirs() }
    File(folder, "probe_$variant.txt").writeText(lines.joinToString("\n"))
    device.takeScreenshot(File(folder, "probe_$variant.png"))
  }

  @Test fun v0_current() = probe("v0_current", DialogProperties(), Modifier)

  @Test fun v1_decor_false_ime_padding() =
    probe("v1_decor_false_ime_padding", DialogProperties(decorFitsSystemWindows = false), Modifier.imePadding())

  @Test fun v2_full_width_decor_false_ime_padding() =
    probe("v2_full_width_decor_false_ime_padding", DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false), Modifier.padding(horizontal = 24.dp).imePadding())

  @Test fun v3_decor_false_ime_padding_title_scrolls() =
    probe("v3_decor_false_ime_padding_title_scrolls", DialogProperties(decorFitsSystemWindows = false), Modifier.imePadding(), titleInScroll = true)

  @Test fun v4_ime_padding_only() = probe("v4_ime_padding_only", DialogProperties(), Modifier.imePadding())
}
