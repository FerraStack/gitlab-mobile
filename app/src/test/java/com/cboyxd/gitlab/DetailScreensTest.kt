package com.cboyxd.gitlab

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.cboyxd.gitlab.data.model.GitLabDiscussion
import com.cboyxd.gitlab.data.model.GitLabNote
import com.cboyxd.gitlab.ui.screens.IssueDetailScreen
import com.cboyxd.gitlab.ui.screens.MergeRequestDetailScreen
import com.cboyxd.gitlab.ui.theme.GitLabTheme
import com.cboyxd.gitlab.ui.viewmodel.IssueDetailState
import com.cboyxd.gitlab.ui.viewmodel.Loadable
import com.cboyxd.gitlab.ui.viewmodel.MergeRequestDetailState
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [36])
class DetailScreensTest {

  @get:Rule val rule = createComposeRule()

  private fun showIssue(state: IssueDetailState, canWrite: Boolean) = rule.setContent {
    GitLabTheme(darkTheme = true, reducedMotion = true) {
      IssueDetailScreen(
        state = state,
        labels = Fakes.labels,
        canWrite = canWrite,
        onLink = { false },
        onRetry = {},
        onComment = { _, _ -> },
        onSetClosed = {},
        onEdit = { _, _, _ -> },
        onOpenUser = {},
        onOpenInBrowser = {},
        onBack = {},
      )
    }
  }

  private fun showMr(state: MergeRequestDetailState = Fakes.mergeRequestDetail(), canWrite: Boolean = true) = rule.setContent {
    GitLabTheme(darkTheme = true, reducedMotion = true) {
      MergeRequestDetailScreen(
        state = state,
        labels = Fakes.labels,
        canWrite = canWrite,
        onLink = { false },
        onRetry = {},
        onMerge = {},
        onSetClosed = {},
        onComment = { _, _ -> },
        onOpenPipeline = {},
        onOpenCommit = {},
        onOpenUser = {},
        onOpenInBrowser = {},
        onBack = {},
      )
    }
  }

  private fun scrollTo(text: String) {
    rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text, substring = true))
  }

  @Test
  fun `issue shows reference, title and the open pill`() {
    showIssue(Fakes.issueDetail(), canWrite = true)
    assertTrue(rule.onAllNodesWithText("example-org / rocket #7", substring = true).fetchSemanticsNodes().isNotEmpty())
    rule.onAllNodesWithText("Launch button does nothing on tablets").onFirst().assertExists()
    rule.onNodeWithText("Open").assertIsDisplayed()
  }

  @Test
  fun `signed-in viewers get the comment button and see comments`() {
    showIssue(Fakes.issueDetail(), canWrite = true)
    rule.onNodeWithText("Comment").assertIsDisplayed()
    scrollTo("I can reproduce this.")
    rule.onNodeWithText("I can reproduce this.", substring = true).assertExists()
  }

  @Test
  fun `guests see a sign-in hint instead of an error when comments are hidden`() {
    showIssue(Fakes.issueDetail(notesFailed = true), canWrite = false)
    rule.onNodeWithText("Comment").assertDoesNotExist()
    scrollTo("Sign in to see comments and activity.")
    rule.onNodeWithText("Sign in to see comments and activity.").assertExists()
    rule.onNodeWithText("403 Forbidden", substring = true).assertDoesNotExist()
    rule.onNodeWithText("Unable to load").assertDoesNotExist()
  }

  @Test
  fun `signed-in viewers still see the real error when comments fail`() {
    showIssue(Fakes.issueDetail(notesFailed = true), canWrite = true)
    rule.onNodeWithText("Sign in to see comments and activity.").assertDoesNotExist()
  }

  @Test
  fun `merge request page has changes, status and conversation`() {
    showMr()
    rule.onNodeWithText("fix-launch").assertExists()
    listOf("Changes", "2 files changed", "1 commit", "Status", "Ready to merge", "Conversation").forEach {
      scrollTo(it)
      rule.onNodeWithText(it, substring = true).assertExists()
    }
    rule.onNodeWithText("Merge").assertExists()
  }

  @Test
  fun `guests see the merge request's comment count when discussions are hidden`() {
    val base = Fakes.mergeRequestDetail()
    showMr(
      base.copy(
        mergeRequest = base.mergeRequest.copy(data = base.mergeRequest.data!!.copy(userNotesCount = 5)),
        discussions = Loadable(emptyList(), loaded = true, error = "401 Unauthorized"),
      ),
      canWrite = false,
    )
    rule.onNodeWithText("5 comments").assertExists()
  }

  @Test
  fun `a fallback timeline counts its comments without system activity`() {
    val base = Fakes.mergeRequestDetail()
    val activity = GitLabNote(id = 27, body = "Renamed", system = true)
    showMr(base.copy(notes = base.notes.copy(data = base.notes.data + activity)))
    rule.onNodeWithText("1 comment").assertIsDisplayed().performClick()
    rule.onNodeWithText("Conversation · 1").assertIsDisplayed()
    rule.onNodeWithText("Looks good to me.", substring = true).assertIsDisplayed()
  }

  @Test
  fun `a single comment reads in the singular`() {
    val base = Fakes.mergeRequestDetail()
    val note = GitLabNote(id = 3, body = "Ship it.", author = Fakes.user, createdAt = "1h ago")
    showMr(base.copy(discussions = Loadable(listOf(GitLabDiscussion("d1", individualNote = true, notes = listOf(note))), loaded = true)))
    rule.onNodeWithText("1 comment").assertExists()
  }

  @Test
  fun `guests get no merge button`() {
    showMr(canWrite = false)
    scrollTo("Status")
    rule.onNodeWithText("Merge").assertDoesNotExist()
    rule.onNodeWithText("Comment").assertDoesNotExist()
  }

  @Test
  fun `truncated diffs distinguish the file total from the partial line counts`() {
    showMr(Fakes.mergeRequestDetail().copy(diffsTruncated = true, diffsTotalCount = 120))
    rule.onNodeWithText("120 files changed").assertIsDisplayed()
    rule.onNodeWithText("Partial diff").assertIsDisplayed()
    rule.onNodeWithText("2 files changed").assertDoesNotExist()
  }

  @Test
  fun `files changed opens the diff view`() {
    showMr()
    scrollTo("2 files changed")
    rule.onNodeWithText("2 files changed").performClick()
    rule.waitForIdle()

    rule.onNodeWithText("Files changed").assertIsDisplayed()
    rule.onNodeWithText("+2 −1", substring = true).assertExists()
    rule.onNodeWithText("src/launch.kt", substring = true).assertExists()
    // Diff lines are parsed on Dispatchers.Default, which waitForIdle() doesn't wait for: wait
    // for the parsed line itself instead of racing it.
    rule.waitUntil(timeoutMillis = 5_000) {
      rule.onAllNodesWithText("ignite()", substring = true).fetchSemanticsNodes().isNotEmpty()
    }
    rule.onNodeWithText("ignite()", substring = true).assertExists()
  }
}
