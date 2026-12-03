package com.cboyxd.gitlab

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.cboyxd.gitlab.ui.screens.NewProjectDialog
import com.cboyxd.gitlab.ui.viewmodel.FormSubmission
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The New project dialog after a refused request, with a non-default visibility, in the windows
 * where its content used to be cut: large text on a phone, and a landscape window with about
 * 200 dp left above the keyboard. Every control and the error must stay reachable.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [36])
class NewProjectDialogLayoutTest {
  @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
  private var submission by mutableStateOf<FormSubmission>(FormSubmission.Idle)
  private val requests = mutableListOf<Triple<String, String, String>>()

  private fun refusedForm(dark: Boolean, fontScale: Float, frame: String) {
    // A dialog is a window of its own and takes its density from that window, not from the
    // composition around it, so the font scale is set on the window's resources.
    val resources = rule.activity.resources
    resources.updateConfiguration(Configuration(resources.configuration).apply { this.fontScale = fontScale }, resources.displayMetrics)
    rule.setContent {
      AtFontScale(dark, fontScale) {
        NewProjectDialog(
          submission = submission,
          onDismiss = {},
          onCreate = { name, description, visibility -> requests += Triple(name, description, visibility) },
          onClearFailure = {},
        )
      }
    }
    assertEquals("the dialog is laid out at this font scale", fontScale, rule.onNodeWithText("New project").layoutDensity().fontScale, 0.01f)
    rule.onNodeWithText("Name").performTextReplacement("rocket")
    rule.onNodeWithText("Description (optional)").performScrollTo().performTextReplacement("Short note")
    rule.onNodeWithText("Public").performScrollTo().performClick()
    rule.runOnIdle { submission = FormSubmission.Failed("Name is already taken") }

    // Everything the dialog owns can be scrolled into view; nothing is clipped away for good.
    for (label in listOf("Private", "Internal", "Public")) {
      rule.onNodeWithText(label).performScrollTo().assertIsDisplayed()
    }
    rule.onNodeWithContentDescription("Public, selected").assertIsDisplayed()
    rule.onNodeWithText("Name is already taken").performScrollTo().assertIsDisplayed()
    val shot = "src/test/screenshots/new_project_failed_${frame}_${if (dark) "dark" else "light"}.png"
    captureScreenRoboImage(filePath = shot)
    // Both fields keep what was typed, and both actions stay pinned and whole without being scrolled to.
    rule.onNodeWithText("Short note").assertExists()
    rule.onNodeWithText("Cancel").assertIsDisplayed().assertIsEnabled()
    rule.onNodeWithText("Create project").assertIsDisplayed().assertIsEnabled().performClick()
    assertEquals(listOf(Triple("rocket", "Short note", "public")), requests)
  }

  @Test @Config(qualifiers = DIALOG_FIELD_WINDOW) fun large_text_light() = refusedForm(dark = false, fontScale = 2f, frame = "large_text")
  @Test @Config(qualifiers = DIALOG_FIELD_WINDOW) fun large_text_dark() = refusedForm(dark = true, fontScale = 2f, frame = "large_text")

  @Test
  @Config(qualifiers = "sw600dp-w800dp-h200dp-land-xxhdpi", sdk = [36])
  fun above_keyboard_light() = refusedForm(dark = false, fontScale = 1f, frame = "above_keyboard")

  @Test
  @Config(qualifiers = "sw600dp-w800dp-h200dp-land-xxhdpi", sdk = [36])
  fun above_keyboard_dark() = refusedForm(dark = true, fontScale = 1f, frame = "above_keyboard")

  @Test
  @Config(qualifiers = "w1280dp-h800dp-xhdpi", sdk = [36])
  fun tablet_light() = refusedForm(dark = false, fontScale = 1f, frame = "tablet")

  @Test
  @Config(qualifiers = "w1280dp-h800dp-xhdpi", sdk = [36])
  fun tablet_dark() = refusedForm(dark = true, fontScale = 1f, frame = "tablet")
}
