package com.cboyxd.gitlab

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.cboyxd.gitlab.data.model.GitLabAwardEmoji
import com.cboyxd.gitlab.data.model.GitLabUser
import com.cboyxd.gitlab.ui.components.ErrorState
import com.cboyxd.gitlab.ui.screens.IssueDetailScreen
import com.cboyxd.gitlab.ui.screens.MergeRequestDetailScreen
import com.cboyxd.gitlab.ui.screens.ProjectDetailScreen
import com.cboyxd.gitlab.ui.components.MarkdownContext
import com.cboyxd.gitlab.ui.screens.ProjectsScreen
import com.cboyxd.gitlab.ui.theme.GitLabTheme
import com.cboyxd.gitlab.ui.theme.Gl
import com.cboyxd.gitlab.ui.viewmodel.FormSubmission
import com.cboyxd.gitlab.ui.viewmodel.Loadable
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [36])
class UiAuditVisualStatesTest {
  @get:Rule val rule = createComposeRule()
  private val assignee = GitLabUser(
    id = 22,
    name = "Engineering Release Coordination and Accessibility Working Group",
    username = "release-coordination",
  )
  private val awards = listOf(
    GitLabAwardEmoji(id = 1, name = "thumbsup", user = Fakes.user),
    GitLabAwardEmoji(id = 2, name = "heart", user = assignee),
  )

  @Composable
  private fun Issue(onOpenUser: (GitLabUser) -> Unit = {}, onToggle: (String) -> Unit = {}) {
    val state = Fakes.issueDetail()
    IssueDetailScreen(
      state = state.copy(
        issue = Loadable(state.issue.data!!.copy(assignees = listOf(assignee)), loaded = true),
        awardEmojis = awards,
        awardEmojisLoaded = true,
      ),
      labels = Fakes.labels,
      canWrite = true,
      onLink = { false },
      onRetry = {},
      onComment = { _, _ -> },
      onSetClosed = {},
      onEdit = { _, _, _ -> },
      onOpenUser = onOpenUser,
      onOpenInBrowser = {},
      onBack = {},
      currentUserId = Fakes.user.id,
      onToggleReaction = onToggle,
    )
  }

  @Composable
  private fun MergeRequest(onToggle: (String) -> Unit) {
    MergeRequestDetailScreen(
      state = Fakes.mergeRequestDetail().copy(awardEmojis = awards, awardEmojisLoaded = true),
      labels = Fakes.labels,
      canWrite = true,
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
      currentUserId = Fakes.user.id,
      onToggleReaction = onToggle,
    )
  }

  private fun captureReactions(dark: Boolean, mergeRequest: Boolean) {
    val toggled = mutableListOf<String>()
    rule.setContent {
      GitLabTheme(darkTheme = dark, reducedMotion = true) {
        if (mergeRequest) MergeRequest { toggled += it } else Issue(onToggle = { toggled += it })
      }
    }
    val prefix = if (mergeRequest) "mr" else "issue"
    val chip = "${prefix}_reaction_thumbsup"
    rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag(chip))
    rule.onNodeWithTag(chip).assertHasClickAction().assertIsDisplayed()
    rule.onNodeWithTag("${prefix}_add_reaction").assertHasClickAction().assertIsDisplayed()
    capture("${prefix}_signed_in_reactions", dark)
    rule.onNodeWithTag(chip).performClick()
    assertEquals(listOf("thumbsup"), toggled)
  }

  private fun capturePeople(dark: Boolean) {
    val opened = mutableListOf<Long>()
    rule.setContent {
      GitLabTheme(darkTheme = dark, reducedMotion = true) { Issue(onOpenUser = { opened += it.id }) }
    }
    rule.onNodeWithContentDescription("Details").performClick()
    val name = rule.onNodeWithText(assignee.name).assertIsDisplayed().assertHasClickAction().assertHeightIsAtLeast(48.dp)
    captureScreenRoboImage(filePath = "src/test/screenshots/issue_details_long_assignee_${theme(dark)}.png")
    name.performClick()
    assertEquals(listOf(assignee.id), opened)
  }

  private fun captureError(dark: Boolean) {
    rule.setContent {
      AtFontScale(dark, 2f) {
        Box(Modifier.fillMaxSize().background(Gl.colors.bg), contentAlignment = Alignment.Center) {
          Box(Modifier.width(220.dp)) { ErrorState("Connection lost.", onRetry = {}) }
        }
      }
    }
    val title = rule.onNodeWithText("Unable to load").assertIsDisplayed().assertTextNotCut()
    val layouts = mutableListOf<TextLayoutResult>()
    title.fetchSemanticsNode().config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
    assertTrue("fixture must wrap the real title", layouts.single().lineCount > 1)
    capture("wrapped_error_title", dark)
  }

  private fun captureStar(dark: Boolean) {
    val toggled = mutableListOf<Long>()
    rule.setContent {
      GitLabTheme(darkTheme = dark, reducedMotion = true) {
        ProjectsScreen(
          title = "Projects",
          projects = Loadable(Fakes.projects, loaded = true),
          searchQuery = "",
          searchResults = null,
          pendingStars = emptySet(),
          canStar = true,
          canCreate = true,
          hasServer = true,
          onSearchChange = {},
          onRefresh = {},
          refreshing = false,
          onSelectProject = {},
          onToggleStar = { toggled += it },
          createProjectSubmission = FormSubmission.Idle,
          onCreateProject = { _, _, _ -> },
          onClearCreateProjectResult = {},
          onClearCreateProjectFailure = {},
          onAddServer = {},
          onBack = null,
        )
      }
    }
    val star = rule.onNodeWithContentDescription("Unstar rocket").assertIsDisplayed()
    capture("projects_starred_row", dark)
    star.performClick()
    assertEquals(listOf(1L), toggled)
  }

  private fun captureStarDetail(dark: Boolean, starred: Boolean) {
    val toggled = mutableListOf<Long>()
    val rocket = Fakes.projects.first().copy(isStarred = starred)
    rule.setContent {
      GitLabTheme(darkTheme = dark, reducedMotion = true) {
        ProjectDetailScreen(
          state = Fakes.projectState().copy(project = Loadable(rocket, loaded = true)),
          pendingStar = false,
          canWrite = true,
          markdown = MarkdownContext(),
          onBack = {},
          onRetry = {},
          onToggleStar = { toggled += it },
          onOpenSection = {},
          onOpenCode = {},
          onOpenRelease = {},
          onOpenInBrowser = {},
        )
      }
    }
    val star = rule.onNodeWithContentDescription(if (starred) "Unstar project" else "Star project").assertIsDisplayed()
    capture("project_star_${if (starred) "starred" else "unstarred"}", dark)
    star.performClick()
    assertEquals(listOf(rocket.id), toggled)
  }

  private fun theme(dark: Boolean) = if (dark) "dark" else "light"
  private fun capture(name: String, dark: Boolean) {
    rule.onRoot().captureRoboImage(filePath = "src/test/screenshots/${name}_${theme(dark)}.png")
  }

  @Test fun issue_reactions_light() = captureReactions(dark = false, mergeRequest = false)
  @Test fun issue_reactions_dark() = captureReactions(dark = true, mergeRequest = false)
  @Test fun merge_request_reactions_light() = captureReactions(dark = false, mergeRequest = true)
  @Test fun merge_request_reactions_dark() = captureReactions(dark = true, mergeRequest = true)
  @Test fun long_assignee_light() = capturePeople(dark = false)
  @Test fun long_assignee_dark() = capturePeople(dark = true)
  @Test fun wrapped_error_light() = captureError(dark = false)
  @Test fun wrapped_error_dark() = captureError(dark = true)
  @Test fun starred_list_row_light() = captureStar(dark = false)
  @Test fun starred_list_row_dark() = captureStar(dark = true)
  @Test fun project_star_starred_light() = captureStarDetail(dark = false, starred = true)
  @Test fun project_star_starred_dark() = captureStarDetail(dark = true, starred = true)
  @Test fun project_star_unstarred_light() = captureStarDetail(dark = false, starred = false)
  @Test fun project_star_unstarred_dark() = captureStarDetail(dark = true, starred = false)
}
