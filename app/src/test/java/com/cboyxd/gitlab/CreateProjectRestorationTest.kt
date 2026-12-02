package com.cboyxd.gitlab

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.cboyxd.gitlab.ui.screens.NewProjectDialog
import com.cboyxd.gitlab.ui.theme.GitLabTheme
import com.cboyxd.gitlab.ui.viewmodel.FormSubmission
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [36])
class CreateProjectRestorationTest {
  @get:Rule val rule = createComposeRule()
  private val restoration = StateRestorationTester(rule)
  private var submission by mutableStateOf<FormSubmission>(FormSubmission.Idle)
  private val requests = mutableListOf<String>()

  private fun submitAndRestore() {
    restoration.setContent {
      GitLabTheme(reducedMotion = true) {
        var open by rememberSaveable { mutableStateOf(true) }
        if (open) NewProjectDialog(
          submission = submission,
          onDismiss = { open = false },
          onCreate = { name, _, _ ->
            requests += name
            submission = FormSubmission.Pending
          },
          onClearResult = { submission = FormSubmission.Idle },
        )
      }
    }
    rule.onNodeWithText("Name").performTextReplacement("rocket")
    rule.onNodeWithText("Create project").performClick()
    restoration.emulateSavedInstanceStateRestore()
    rule.onNodeWithText("rocket").assertExists()
    rule.onNodeWithText("Create project").assertIsNotEnabled()
    rule.onNodeWithText("Cancel").assertIsNotEnabled()
    assertEquals(listOf("rocket"), requests)
  }

  @Test fun success_closes_the_restored_dialog() {
    submitAndRestore()
    rule.runOnIdle { submission = FormSubmission.Succeeded }
    rule.onNodeWithText("New project").assertDoesNotExist()
    assertEquals(listOf("rocket"), requests)
  }

  @Test fun failure_leaves_the_restored_dialog_editable_and_allows_retry() {
    submitAndRestore()
    rule.runOnIdle { submission = FormSubmission.Failed("Name is already taken") }
    rule.onNodeWithText("Name is already taken").assertExists()
    rule.onNodeWithText("Cancel").assertIsEnabled()
    rule.onNodeWithText("Name").assertIsEnabled().performTextReplacement("new-rocket")
    rule.onNodeWithText("Name is already taken").assertDoesNotExist()
    rule.onNodeWithText("Create project").assertIsEnabled().performClick()
    assertEquals(listOf("rocket", "new-rocket"), requests)
  }
}
