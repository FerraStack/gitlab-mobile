package com.cboyxd.gitlab

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.cboyxd.gitlab.data.model.GitLabBranch
import com.cboyxd.gitlab.ui.screens.IssuesScreen
import com.cboyxd.gitlab.ui.screens.MergeRequestsScreen
import com.cboyxd.gitlab.ui.theme.GitLabTheme
import com.cboyxd.gitlab.ui.viewmodel.FormSubmission
import com.cboyxd.gitlab.ui.viewmodel.Loadable
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The New issue and New merge request sheets keep their request in the view model, so recreating the
 * activity while a request is held neither offers a second submit nor loses a later failure.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [36])
class CreateSheetsRestorationTest {
  @get:Rule val rule = createComposeRule()
  private val restoration = StateRestorationTester(rule)
  private var submission by mutableStateOf<FormSubmission>(FormSubmission.Idle)
  private val requests = mutableListOf<String>()

  // The same contract as the view model: one request at a time, none after success.
  private fun accept(title: String): Boolean {
    if (submission == FormSubmission.Pending || submission == FormSubmission.Succeeded) return false
    requests += title
    submission = FormSubmission.Pending
    return true
  }

  private fun showIssues() = restoration.setContent {
    GitLabTheme(darkTheme = false, reducedMotion = true) {
      IssuesScreen(
        issues = Loadable(Fakes.issues, loaded = true),
        projects = Fakes.projects,
        onSelectIssue = {},
        onCreateIssue = { _, title, _, _ -> accept(title) },
        onRetry = {},
        onBack = {},
        createSubmission = submission,
        onClearCreateResult = { if (submission != FormSubmission.Pending) submission = FormSubmission.Idle },
      )
    }
  }

  private fun showMergeRequests() = restoration.setContent {
    GitLabTheme(darkTheme = false, reducedMotion = true) {
      MergeRequestsScreen(
        mergeRequests = Loadable(Fakes.mergeRequests, loaded = true),
        projects = Fakes.projects,
        onSelectMergeRequest = {},
        onCreateMergeRequest = { _, title, _, _, _ -> accept(title) },
        onLoadBranches = { _, _ -> Result.success(listOf(GitLabBranch("feat/launch"), GitLabBranch("main"))) },
        onRetry = {},
        onBack = {},
        createSubmission = submission,
        onClearCreateResult = { if (submission != FormSubmission.Pending) submission = FormSubmission.Idle },
        onClearCreateFailure = { if (submission is FormSubmission.Failed) submission = FormSubmission.Idle },
      )
    }
  }

  private fun submitIssueAndRestore() {
    showIssues()
    rule.onNodeWithContentDescription("More options").performClick()
    rule.onNodeWithText("New issue").performClick()
    rule.onNodeWithText("Title").performTextReplacement("Launch fails")
    rule.onNodeWithText("Create issue").performClick()
    assertEquals(listOf("Launch fails"), requests)
    restoration.emulateSavedInstanceStateRestore()
    rule.onNodeWithText("Launch fails").assertExists()
  }

  private fun submitMergeRequestAndRestore() {
    showMergeRequests()
    rule.onNodeWithContentDescription("New merge request").performClick()
    rule.onNodeWithText("Choose branch", substring = true).performClick()
    rule.onNodeWithText("feat/launch").performClick()
    rule.onNodeWithText("Create merge request").performClick()
    assertEquals(listOf("launch"), requests)
    restoration.emulateSavedInstanceStateRestore()
    rule.onNodeWithText("launch").assertExists()
  }

  @Test fun issue_sheet_offers_no_second_submit_after_rotation() {
    submitIssueAndRestore()
    // The button shows the request in flight; a tap on it, or on Cancel, does nothing.
    rule.onNodeWithText("Create issue").assertIsNotEnabled().performClick()
    rule.onNodeWithText("Cancel").assertIsNotEnabled()
    assertEquals(listOf("Launch fails"), requests)
  }

  @Test fun issue_sheet_keeps_a_failure_that_arrives_after_rotation() {
    submitIssueAndRestore()
    rule.runOnIdle { submission = FormSubmission.Failed("Title is too long") }
    rule.onNodeWithText("Title is too long").assertExists()
    rule.onNodeWithText("Cancel").assertIsEnabled()
    rule.onNodeWithText("Create issue").assertIsEnabled().performClick()
    assertEquals(listOf("Launch fails", "Launch fails"), requests)
  }

  @Test fun issue_sheet_closes_when_success_arrives_after_rotation() {
    submitIssueAndRestore()
    rule.runOnIdle { submission = FormSubmission.Succeeded }
    rule.onNodeWithText("New issue").assertDoesNotExist()
    assertEquals(listOf("Launch fails"), requests)
  }

  @Test @Config(qualifiers = DIALOG_FIELD_WINDOW) fun merge_request_sheet_offers_no_second_submit_after_rotation() {
    submitMergeRequestAndRestore()
    rule.onNodeWithText("Create merge request").assertIsNotEnabled().performClick()
    rule.onNodeWithText("Cancel").assertIsNotEnabled()
    assertEquals(listOf("launch"), requests)
  }

  @Test @Config(qualifiers = DIALOG_FIELD_WINDOW) fun merge_request_sheet_keeps_a_failure_that_arrives_after_rotation() {
    submitMergeRequestAndRestore()
    rule.runOnIdle { submission = FormSubmission.Failed("Another open merge request exists") }
    rule.onNodeWithText("Another open merge request exists").assertExists()
    rule.onNodeWithText("Cancel").assertIsEnabled()
    // An edit discards the failure; Submit is available again.
    rule.onNodeWithText("Title").assertIsEnabled().performTextReplacement("Launch fix")
    rule.onNodeWithText("Another open merge request exists").assertDoesNotExist()
    rule.onNodeWithText("Create merge request").assertIsEnabled().performClick()
    assertEquals(listOf("launch", "Launch fix"), requests)
  }

  @Test @Config(qualifiers = DIALOG_FIELD_WINDOW) fun merge_request_sheet_closes_when_success_arrives_after_rotation() {
    submitMergeRequestAndRestore()
    rule.runOnIdle { submission = FormSubmission.Succeeded }
    rule.onNodeWithText("New merge request", substring = false).assertDoesNotExist()
    assertEquals(listOf("launch"), requests)
  }
}
