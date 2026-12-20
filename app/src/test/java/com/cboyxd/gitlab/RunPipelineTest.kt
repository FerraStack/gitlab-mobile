package com.cboyxd.gitlab

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.cboyxd.gitlab.ui.screens.ProjectSectionScreen
import com.cboyxd.gitlab.ui.screens.RunPipelineScreen
import com.cboyxd.gitlab.ui.theme.GitLabTheme
import com.cboyxd.gitlab.ui.viewmodel.FormSubmission
import com.cboyxd.gitlab.ui.viewmodel.Loadable
import com.cboyxd.gitlab.ui.viewmodel.ProjectSection
import com.cboyxd.gitlab.ui.viewmodel.ScreenDestination
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The "Run pipeline" page and the action that opens it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [36])
class RunPipelineTest {

  @get:Rule val rule = createComposeRule()
  private val runs = mutableListOf<String>()
  private val destinations = mutableListOf<ScreenDestination>()

  /** A focused text field blinks its cursor forever; advance the clock by hand so tests can settle. */
  @Before fun manualClock() {
    rule.mainClock.autoAdvance = false
  }

  private fun settle() {
    // The callback can update submission outside a composition. Flush its invalidation
    // before advancing the paused clock so the frame renders the new form state.
    rule.runOnIdle { Snapshot.sendApplyNotifications() }
    rule.mainClock.advanceTimeBy(600)
    rule.waitForIdle()
  }

  private fun showSection(canWrite: Boolean = true) = rule.setContent {
    GitLabTheme(darkTheme = true, reducedMotion = true) {
      ProjectSectionScreen(
        section = ProjectSection.PIPELINES,
        state = Fakes.projectState().copy(pipelines = Loadable(emptyList(), loaded = true)),
        labels = emptyMap(),
        canWrite = canWrite,
        onBack = {},
        onRetry = {},
        onOpenIssue = {},
        onOpenMergeRequest = {},
        onCreateMergeRequest = { _, _, _, _, _ -> },
        onLoadBranches = { _, _ -> Result.success(emptyList()) },
        onOpenPipeline = {},
        onRetryPipeline = {},
        onOpenCommit = {},
        onBrowseRef = {},
        onOpenRelease = {},
        onNavigate = { destinations += it },
        onOpenInBrowser = {},
      )
    }
  }

  private var submission by mutableStateOf<FormSubmission>(FormSubmission.Idle)
  private val restoration = StateRestorationTester(rule)

  private fun showForm(dark: Boolean = true, answer: String? = null, delayed: Boolean = false) {
    restoration.setContent {
      GitLabTheme(darkTheme = dark, reducedMotion = true) {
        RunPipelineScreen(
          projectPath = "example-org/rocket",
          defaultRef = "main",
          submission = submission,
          onRun = { ref ->
            runs += ref
            submission = when {
              delayed -> FormSubmission.Pending
              answer != null -> FormSubmission.Failed(answer)
              else -> FormSubmission.Idle
            }
          },
          onClearResult = { submission = FormSubmission.Idle },
          onBack = {},
        )
      }
    }
  }

  @Test
  fun `a delayed failure after recreation re-enables this form for retry`() {
    showForm(delayed = true)
    settle()
    rule.onNodeWithTag("pipeline_ref").performTextReplacement("release/1.5")
    settle()
    val run = rule.onNodeWithTag("run_pipeline_confirm")
    run.performClick()
    settle()
    // Restoration schedules and drains two compositions.
    rule.mainClock.autoAdvance = true
    restoration.emulateSavedInstanceStateRestore()
    settle()

    rule.onNodeWithText("release/1.5").assertExists()
    run.assertIsNotEnabled()
    rule.onNodeWithTag("pipeline_ref").assertIsNotEnabled()
    assertEquals(listOf("release/1.5"), runs)
    rule.runOnIdle { submission = FormSubmission.Failed("Reference not found") }
    settle()
    rule.onNodeWithText("Reference not found").assertExists()
    run.assertIsEnabled().performClick()
    assertEquals(listOf("release/1.5", "release/1.5"), runs)
  }

  @Test
  fun `the pipelines list opens the run pipeline page`() {
    showSection()
    settle()
    rule.onNodeWithTag("run_pipeline").performClick()
    val opened = destinations.single() as ScreenDestination.RunPipeline
    assertEquals(1L, opened.projectId)
    // Each opening is its own form entry, so a request made from one never lands on another.
    rule.onNodeWithTag("run_pipeline").performClick()
    assertNotEquals(opened, destinations.last())
  }

  @Test
  fun `guests can't run pipelines`() {
    showSection(canWrite = false)
    settle()
    rule.onNodeWithTag("run_pipeline").assertDoesNotExist()
  }

  @Test
  fun `the form starts on the current branch and runs the chosen ref`() {
    showForm()
    settle()
    rule.onNodeWithText("main").assertExists()
    rule.onNodeWithTag("pipeline_ref").performTextReplacement("release/1.5")
    settle()
    rule.onNodeWithTag("run_pipeline_confirm").performClick()
    settle()
    assertEquals(listOf("release/1.5"), runs)
  }

  @Test
  fun `a refusal is shown on the form`() {
    showForm(answer = "Reference not found")
    settle()
    rule.onNodeWithTag("run_pipeline_confirm").performClick()
    settle()
    assertEquals(listOf("main"), runs)
    assertEquals(FormSubmission.Failed("Reference not found"), submission)
    rule.onNodeWithText("Reference not found").assertExists()
  }

  private fun capture(dark: Boolean) {
    showForm(dark = dark)
    settle()
    rule.onRoot().captureRoboImage(filePath = "src/test/screenshots/run_pipeline_${if (dark) "dark" else "light"}.png")
  }

  @Test fun form_light() = capture(dark = false)
  @Test fun form_dark() = capture(dark = true)

  /** The form after a rotation with the request pending, or after the request was refused. */
  private fun captureRestored(dark: Boolean, failed: Boolean) {
    showForm(dark = dark, delayed = true)
    settle()
    rule.onNodeWithTag("pipeline_ref").performTextReplacement("release/1.5")
    settle()
    rule.onNodeWithTag("run_pipeline_confirm").performClick()
    settle()
    rule.mainClock.autoAdvance = true
    restoration.emulateSavedInstanceStateRestore()
    settle()
    if (failed) {
      rule.runOnIdle { submission = FormSubmission.Failed("Reference not found") }
      settle()
      rule.onNodeWithText("Reference not found").assertExists()
    }
    val state = if (failed) "restored_failed" else "restored_pending"
    rule.onRoot().captureRoboImage(filePath = "src/test/screenshots/run_pipeline_${state}_${if (dark) "dark" else "light"}.png")
  }

  @Test fun restored_pending_light() = captureRestored(dark = false, failed = false)
  @Test fun restored_pending_dark() = captureRestored(dark = true, failed = false)
  @Test fun restored_failed_light() = captureRestored(dark = false, failed = true)
  @Test fun restored_failed_dark() = captureRestored(dark = true, failed = true)
}
