package com.cboyxd.gitlab

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.cboyxd.gitlab.data.model.GitLabArtifactsFile
import com.cboyxd.gitlab.data.model.GitLabJob
import com.cboyxd.gitlab.data.model.GitLabRunner
import com.cboyxd.gitlab.data.repository.JobTrace
import com.cboyxd.gitlab.notifications.DataSaver
import com.cboyxd.gitlab.notifications.NotificationDiagnostics
import com.cboyxd.gitlab.notifications.StandbyBucket
import com.cboyxd.gitlab.ui.components.GlButton
import com.cboyxd.gitlab.ui.components.GlButtonKind
import com.cboyxd.gitlab.ui.screens.JobDetailScreen
import com.cboyxd.gitlab.ui.screens.NotificationDiagnosticsScreen
import com.cboyxd.gitlab.ui.screens.ReactionRow
import com.cboyxd.gitlab.ui.screens.ReactionSummary
import com.cboyxd.gitlab.ui.theme.GitLabTheme
import com.cboyxd.gitlab.ui.viewmodel.JobDetailState
import com.cboyxd.gitlab.ui.viewmodel.Loadable
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Regression tests for the interface audit in docs/ui-audit-2026-12.md: short (landscape) screens,
 * large font sizes and 48dp touch targets.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [36])
class UiAuditFixesTest {

  @get:Rule val rule = createComposeRule()

  // --- UI-02: the job log must stay visible on a phone in landscape ---------------------------

  private val failedJob = GitLabJob(
    id = 50,
    name = "assemble-release",
    stage = "build",
    status = "failed",
    duration = 312.0,
    failureReason = "script_failure",
    runner = GitLabRunner(id = 7, description = "shared-runner-1"),
    startedAt = "2026-11-14T12:30:00Z",
    finishedAt = "2026-11-14T12:35:12Z",
    coverage = 81.5,
    artifactsFile = GitLabArtifactsFile("artifacts.zip", 18_000_000),
  )

  private fun showFailedJob(dark: Boolean) = rule.setContent {
    GitLabTheme(darkTheme = dark, reducedMotion = true) {
      JobDetailScreen(
        state = JobDetailState(
          projectId = 1,
          jobId = failedJob.id,
          job = Loadable(failedJob, loaded = true),
          trace = Loadable(
            JobTrace("\$ ./gradlew assembleRelease\nCompiling 124 files\nBUILD FAILED in 5m 9s\n", truncated = false),
            loaded = true,
          ),
        ),
        canWrite = true,
        onBack = {},
        onRetryLoad = {},
        onRetryJob = {},
        onOpenInBrowser = {},
      )
    }
  }

  private fun assertLogVisible(dark: Boolean) {
    showFailedJob(dark)
    // The log is parsed off the main thread, so wait for its text rather than for compose to idle.
    rule.waitUntil(timeoutMillis = 5_000) {
      rule.onAllNodesWithText("BUILD FAILED", substring = true).fetchSemanticsNodes().isNotEmpty()
    }
    // Before the fix the status block took the whole 360dp-high window and the log had no room.
    rule.onNodeWithText("Job log").assertIsDisplayed()
    rule.onNodeWithText("BUILD FAILED", substring = true).assertIsDisplayed()
    rule.onRoot().captureRoboImage(filePath = "src/test/screenshots/job_failed_landscape_${if (dark) "dark" else "light"}.png")
  }

  @Config(qualifiers = "w800dp-h360dp-land-xxhdpi", sdk = [36])
  @Test fun failed_job_log_is_visible_in_landscape_light() = assertLogVisible(dark = false)

  @Config(qualifiers = "w800dp-h360dp-land-xxhdpi", sdk = [36])
  @Test fun failed_job_log_is_visible_in_landscape_dark() = assertLogVisible(dark = true)

  // --- UI-03: button labels wrap instead of being cut off at a large font -----------------------

  @Composable
  private fun At200PercentFontScale(dark: Boolean, content: @Composable () -> Unit) {
    val current = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(current.density, fontScale = 2f)) {
      GitLabTheme(darkTheme = dark, reducedMotion = true, content = content)
    }
  }

  /** The text's own layout says whether any of it was cut off; the box alone can't show that. */
  private fun SemanticsNodeInteraction.assertTextNotCut(): SemanticsNodeInteraction {
    val results = mutableListOf<TextLayoutResult>()
    val action = fetchSemanticsNode().config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action
    assertTrue("no text layout on the node", action != null && action(results))
    assertTrue("label is cut off: ${results.firstOrNull()?.layoutInput?.text}", results.isNotEmpty() && results.none { it.hasVisualOverflow })
    return this
  }

  private fun captureNarrowButtons(dark: Boolean) {
    rule.setContent {
      At200PercentFontScale(dark) {
        Box(Modifier.width(220.dp).padding(8.dp)) {
          GlButton(text = "Resolve thread", onClick = {}, kind = GlButtonKind.Secondary)
        }
      }
    }
    rule.waitForIdle()
    rule.onNodeWithText("Resolve thread", useUnmergedTree = true).assertIsDisplayed().assertTextNotCut()
    rule.onRoot().captureRoboImage(filePath = "src/test/screenshots/button_large_font_${if (dark) "dark" else "light"}.png")
  }

  @Test fun button_label_wraps_at_200_percent_light() = captureNarrowButtons(dark = false)
  @Test fun button_label_wraps_at_200_percent_dark() = captureNarrowButtons(dark = true)

  private fun emptyDiagnostics() = NotificationDiagnostics(
    now = 1_799_996_400_000L,
    permissionGranted = true,
    appNotificationsEnabled = true,
    channels = emptyList(),
    standbyBucket = StandbyBucket.ACTIVE,
    ignoringBatteryOptimizations = true,
    backgroundRestricted = false,
    dataSaver = DataSaver.OFF,
    powerSaveMode = false,
    scheduled = null,
    accounts = emptyList(),
    history = emptyList(),
  )

  private fun captureDiagnosticsAt200(dark: Boolean) {
    rule.setContent {
      At200PercentFontScale(dark) {
        NotificationDiagnosticsScreen(
          diagnostics = emptyDiagnostics(),
          checking = false,
          onBack = {},
          onCheckNow = {},
          onOpenSystemSettings = {},
        )
      }
    }
    rule.waitForIdle()
    rule.onNodeWithText("Check now", useUnmergedTree = true).assertIsDisplayed().assertTextNotCut()
    rule.onNodeWithText("Android settings", useUnmergedTree = true).assertIsDisplayed().assertTextNotCut()
    rule.onRoot().captureRoboImage(filePath = "src/test/screenshots/notification_diagnostics_large_font_${if (dark) "dark" else "light"}.png")
  }

  @Test fun diagnostics_buttons_fit_at_200_percent_light() = captureDiagnosticsAt200(dark = false)
  @Test fun diagnostics_buttons_fit_at_200_percent_dark() = captureDiagnosticsAt200(dark = true)

  // --- UI-04: reaction chips keep a 48dp touch target --------------------------------------------

  @Test
  fun reaction_chips_and_the_add_button_are_at_least_48dp() {
    rule.setContent {
      GitLabTheme(reducedMotion = true) {
        ReactionRow(
          reactions = listOf(ReactionSummary("thumbsup", "👍", 3, reactedByMe = true)),
          busyKeys = emptySet(),
          keyPrefix = "issue",
          canReact = true,
          onToggle = {},
        )
      }
    }
    rule.onNodeWithTag("issue_reaction_thumbsup").assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
    rule.onNodeWithTag("issue_add_reaction").assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
  }
}
