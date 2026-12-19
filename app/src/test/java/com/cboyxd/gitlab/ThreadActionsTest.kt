package com.cboyxd.gitlab

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.cboyxd.gitlab.data.model.GitLabDiscussion
import com.cboyxd.gitlab.data.model.GitLabNote
import com.cboyxd.gitlab.data.model.GitLabUser
import com.cboyxd.gitlab.data.model.resolved
import com.cboyxd.gitlab.ui.screens.MergeRequestDetailScreen
import com.cboyxd.gitlab.ui.viewmodel.Loadable
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Reply to and resolve merge request threads. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [36])
class ThreadActionsTest {

  @get:Rule val rule = createComposeRule()
  private val restoration = StateRestorationTester(rule)
  private val resolves = mutableListOf<Pair<String, Boolean>>()
  private val replies = mutableListOf<Pair<String, String>>()

  private val reviewer = GitLabUser(id = 2, username = "pat", name = "Pat Reviewer")

  private fun thread(id: String, resolved: Boolean) = GitLabDiscussion(
    id = id,
    notes = listOf(
      GitLabNote(id = 10, body = "Should this handle tablets in landscape too?", author = reviewer, createdAt = "2h ago", resolvable = true, resolved = resolved),
      GitLabNote(id = 11, body = "Yes, added in the last commit.", author = Fakes.user, createdAt = "1h ago", resolvable = true, resolved = resolved),
    ),
  )

  private fun show(
    canWrite: Boolean = true, dark: Boolean = true, resolved: Boolean = false, fontScale: Float = 1f,
    threads: List<GitLabDiscussion> = listOf(thread("t1", resolved)),
  ) {
    val state = Fakes.mergeRequestDetail().copy(discussions = Loadable(threads, loaded = true))
    restoration.setContent {
      AtFontScale(dark, fontScale) {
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
          onReply = { id, body, done -> replies += id to body; done(null) },
          onSetResolved = { id, value -> resolves += id to value },
        )
      }
    }
  }

  private fun scrollTo(tag: String) = rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag(tag))

  @Test
  fun jump_skips_system_messages_and_resolved_threads_without_resolving_anything() {
    val activity = GitLabDiscussion("activity", notes = listOf(GitLabNote(id = 41, system = true)))
    val resolved = List(5) { thread("done-$it", resolved = true) }
    val open = List(6) { thread("open-$it", resolved = false) }
    show(threads = listOf(activity) + resolved + open)
    rule.onNodeWithText("First unresolved thread").assertIsDisplayed().performClick()
    rule.onNodeWithTag("resolve_open-0").assertIsDisplayed()
    assertTrue(resolves.isEmpty())
    assertTrue(replies.isEmpty())
  }

  @Test
  fun change_cards_stack_for_large_text() {
    show(fontScale = 2f)
    val files = rule.onNodeWithText("2 files changed", useUnmergedTree = true)
    val history = rule.onNodeWithText("1 commit", useUnmergedTree = true)
    files.assertIsDisplayed().assertTextNotCut()
    history.assertIsDisplayed().assertTextNotCut()
    assertTrue(files.fetchSemanticsNode().boundsInRoot.bottom < history.fetchSemanticsNode().boundsInRoot.top)
  }

  private fun captureSummary(dark: Boolean) {
    show(dark = dark)
    val theme = if (dark) "dark" else "light"
    rule.onRoot().captureRoboImage(filePath = "src/test/screenshots/merge_request_review_$theme.png")
    rule.onNodeWithText("2 comments").performClick()
    rule.onNodeWithText("Conversation · 2").assertIsDisplayed()
  }

  @Test fun review_shortcuts_light() = captureSummary(dark = false)
  @Test fun review_shortcuts_dark() = captureSummary(dark = true)

  @Test
  fun `a thread can be resolved and reopened`() {
    show()
    scrollTo("resolve_t1")
    rule.onNodeWithText("Resolve thread").assertExists()
    rule.onNodeWithTag("resolve_t1").performClick()
    assertEquals(listOf("t1" to true), resolves)
  }

  @Test
  fun `a resolved thread says so and offers to reopen`() {
    show(resolved = true)
    rule.onNodeWithText("First unresolved thread").assertDoesNotExist()
    scrollTo("resolve_t1")
    assertTrue(rule.onAllNodesWithText("Resolved").fetchSemanticsNodes().isNotEmpty())
    rule.onNodeWithText("Unresolve").assertExists()
    rule.onNodeWithTag("resolve_t1").performClick()
    assertEquals(listOf("t1" to false), resolves)
  }

  @Test
  fun `reply opens a sheet for that thread`() {
    show()
    scrollTo("reply_t1")
    val before = rule.onAllNodesWithText("Reply").fetchSemanticsNodes().size
    rule.onNodeWithTag("reply_t1").performClick()
    rule.waitForIdle()
    // The sheet adds its "Reply" title and send button.
    assertTrue(rule.onAllNodesWithText("Reply").fetchSemanticsNodes().size > before)
  }

  @Test
  fun `guests see no thread actions`() {
    show(canWrite = false)
    rule.onNodeWithTag("reply_t1").assertDoesNotExist()
    rule.onNodeWithTag("resolve_t1").assertDoesNotExist()
  }

  @Test
  fun `resolution follows the resolvable notes`() {
    assertTrue(thread("a", resolved = true).resolved)
    assertFalse(thread("b", resolved = false).resolved)
    assertFalse(GitLabDiscussion("c", individualNote = true, notes = listOf(GitLabNote(id = 1, body = "hi"))).resolved)
  }

  private fun openFiles() {
    rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("files changed", substring = true))
    rule.onNodeWithText("files changed", substring = true).performClick()
  }

  @Test fun code_options_sheet_is_restored() {
    show()
    openFiles()
    rule.onNodeWithContentDescription("Code options").performClick()
    rule.onNodeWithText("Wrap lines").assertIsDisplayed()
    restoration.emulateSavedInstanceStateRestore()
    rule.onNodeWithText("Wrap lines").assertIsDisplayed()
  }

  @Test @Config(qualifiers = DIALOG_FIELD_WINDOW) fun file_picker_and_query_are_restored() {
    show()
    openFiles()
    rule.onNodeWithContentDescription("Choose changed file").performClick()
    rule.onNodeWithText("Search files").performTextReplacement("README")
    restoration.emulateSavedInstanceStateRestore()
    rule.onNodeWithText("Changed files").assertIsDisplayed()
    rule.onNodeWithText("README").assertIsDisplayed()
  }

  private fun capture(name: String, dark: Boolean) {
    show(dark = dark)
    scrollTo("resolve_t1")
    rule.waitForIdle()
    rule.onRoot().captureRoboImage(filePath = "src/test/screenshots/${name}_${if (dark) "dark" else "light"}.png")
  }

  private fun captureLargeFont(dark: Boolean, resolved: Boolean) {
    show(dark = dark, resolved = resolved, fontScale = 2f)
    // The smallest matching lazy item has both actions. Scroll the lower action into view.
    scrollTo("resolve_t1")
    rule.onNodeWithText("Reply", useUnmergedTree = true).assertIsDisplayed().assertTextNotCut()
    rule.onNodeWithText(if (resolved) "Unresolve" else "Resolve thread", useUnmergedTree = true)
      .assertIsDisplayed().assertTextNotCut()
    val reply = rule.onNodeWithTag("reply_t1").fetchSemanticsNode().boundsInRoot
    val resolve = rule.onNodeWithTag("resolve_t1").fetchSemanticsNode().boundsInRoot
    assertTrue("the resolve action must be on a separate row at this font size", reply.bottom <= resolve.top)
    val theme = if (dark) "dark" else "light"
    val state = if (resolved) "resolved" else "open"
    rule.onRoot().captureRoboImage(filePath = "src/test/screenshots/merge_request_thread_actions_large_font_${state}_$theme.png")

    rule.onNodeWithTag("resolve_t1").performClick()
    assertEquals(listOf("t1" to !resolved), resolves)
    val before = rule.onAllNodesWithText("Reply").fetchSemanticsNodes().size
    rule.onNodeWithTag("reply_t1").performClick()
    assertTrue(rule.onAllNodesWithText("Reply").fetchSemanticsNodes().size > before)
  }

  @Test fun large_font_open_thread_light() = captureLargeFont(dark = false, resolved = false)
  @Test fun large_font_open_thread_dark() = captureLargeFont(dark = true, resolved = false)
  @Test fun large_font_resolved_thread_light() = captureLargeFont(dark = false, resolved = true)
  @Test fun large_font_resolved_thread_dark() = captureLargeFont(dark = true, resolved = true)

  @Test fun thread_light() = capture("merge_request_thread_actions", dark = false)
  @Test fun thread_dark() = capture("merge_request_thread_actions", dark = true)
}
