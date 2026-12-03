package com.cboyxd.gitlab

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.cboyxd.gitlab.ui.screens.NewProjectDialog
import com.cboyxd.gitlab.ui.theme.GitLabTheme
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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [36])
class CreateProjectRestorationTest {
  @get:Rule val rule = createComposeRule()
  private val restoration = StateRestorationTester(rule)
  private var submission by mutableStateOf<FormSubmission>(FormSubmission.Idle)
  private val requests = mutableListOf<String>()

  private fun submitAndRestore(dark: Boolean = false) {
    restoration.setContent {
      GitLabTheme(darkTheme = dark, reducedMotion = true) {
        var open by rememberSaveable { mutableStateOf(true) }
        if (open) NewProjectDialog(
          submission = submission,
          onDismiss = { open = false },
          onCreate = { name, _, _ ->
            requests += name
            submission = FormSubmission.Pending
          },
          // Same contract as the view model: an edit discards a failure only, never a finished request.
          onClearFailure = { if (submission is FormSubmission.Failed) submission = FormSubmission.Idle },
        )
      }
    }
    rule.onNodeWithText("Name").performTextReplacement("rocket")
    rule.onNodeWithText("Public").performClick()
    rule.onNodeWithText("Create project").performClick()
    restoration.emulateSavedInstanceStateRestore()
    rule.onNodeWithText("rocket").assertExists()
    rule.onNodeWithText("Create project").assertIsNotEnabled()
    rule.onNodeWithText("Cancel").assertIsNotEnabled()
    assertEquals(listOf("rocket"), requests)
    rule.onNodeWithContentDescription("Public, selected").assertExists()
    // The visibility choices are exposed as disabled while the request is pending, not as live actions.
    rule.onNodeWithText("Private").assertIsNotEnabled()
    rule.onNodeWithText("Internal").assertIsNotEnabled()
    rule.onNodeWithContentDescription("Public, selected").assertIsNotEnabled()
  }

  @Test @Config(qualifiers = DIALOG_FIELD_WINDOW) fun success_closes_the_restored_dialog() {
    submitAndRestore()
    rule.runOnIdle { submission = FormSubmission.Succeeded }
    rule.onNodeWithText("New project").assertDoesNotExist()
    assertEquals(listOf("rocket"), requests)
  }

  @Test @Config(qualifiers = DIALOG_FIELD_WINDOW) fun failure_leaves_the_restored_dialog_editable_and_allows_retry() {
    submitAndRestore()
    rule.runOnIdle { submission = FormSubmission.Failed("Name is already taken") }
    rule.onNodeWithText("Name is already taken").assertExists()
    rule.onNodeWithText("Cancel").assertIsEnabled()
    // Operable again after the failure: a different visibility can be chosen.
    rule.onNodeWithText("Internal").assertIsEnabled().performClick()
    rule.onNodeWithContentDescription("Internal, selected").assertExists()
    rule.onNodeWithText("Name").assertIsEnabled().performTextReplacement("new-rocket")
    rule.onNodeWithText("Name is already taken").assertDoesNotExist()
    rule.onNodeWithText("Create project").assertIsEnabled().performClick()
    assertEquals(listOf("rocket", "new-rocket"), requests)
  }

  private fun shot(state: String, dark: Boolean) =
    captureScreenRoboImage(filePath = "src/test/screenshots/new_project_${state}_${if (dark) "dark" else "light"}.png")

  private fun capturePending(dark: Boolean) {
    submitAndRestore(dark)
    shot("restored_pending", dark)
  }

  private fun captureFailed(dark: Boolean) {
    submitAndRestore(dark)
    rule.runOnIdle { submission = FormSubmission.Failed("Name is already taken") }
    rule.onNodeWithText("Name is already taken").assertExists()
    rule.onNodeWithContentDescription("Public, selected").assertExists()
    shot("restored_failed", dark)
  }

  @Test @Config(qualifiers = DIALOG_FIELD_WINDOW) fun restored_pending_light() = capturePending(dark = false)
  @Test @Config(qualifiers = DIALOG_FIELD_WINDOW) fun restored_pending_dark() = capturePending(dark = true)
  @Test @Config(qualifiers = DIALOG_FIELD_WINDOW) fun restored_failed_light() = captureFailed(dark = false)
  @Test @Config(qualifiers = DIALOG_FIELD_WINDOW) fun restored_failed_dark() = captureFailed(dark = true)
}
