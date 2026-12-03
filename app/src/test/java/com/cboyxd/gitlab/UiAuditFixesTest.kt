package com.cboyxd.gitlab

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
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
import org.junit.Assert.assertEquals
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

  private fun captureJob(dark: Boolean, success: Boolean, fontScale: Float) {
    val job = if (success) failedJob.copy(status = "success", failureReason = null) else failedJob
    val finalLine = if (success) "BUILD SUCCESSFUL" else "BUILD FAILED"
    val actions = mutableListOf<String>()
    rule.setContent {
      AtFontScale(dark, fontScale) {
        JobDetailScreen(
          state = JobDetailState(
            projectId = 1,
            jobId = job.id,
            job = Loadable(job, loaded = true),
            trace = Loadable(JobTrace("Compiling 124 files\n$finalLine in 5m 9s\n", truncated = false), loaded = true),
          ),
          canWrite = true,
          onBack = {},
          onRetryLoad = {},
          onRetryJob = { actions += "retry" },
          onOpenInBrowser = {},
          onDownloadArtifacts = { actions += it },
        )
      }
    }
    rule.waitUntil(timeoutMillis = 5_000) {
      rule.onAllNodesWithText(finalLine, substring = true).fetchSemanticsNodes().isNotEmpty()
    }
    fun assertControlsAndLog() {
      val log = rule.onNodeWithText("Job log").assertIsDisplayed()
      val logTop = log.fetchSemanticsNode().boundsInRoot.top
      rule.onNodeWithText(finalLine, substring = true).assertIsDisplayed()
      listOf("Retry job", "Download artifacts").forEach { label ->
        val control = rule.onNodeWithText(label, substring = true).assertHasClickAction().assertIsDisplayed()
        assertTrue("$label overlaps the log", control.fetchSemanticsNode().boundsInRoot.bottom <= logTop)
        rule.onNodeWithText(label, substring = true, useUnmergedTree = true).assertTextNotCut()
      }
    }
    assertControlsAndLog()
    val variant = "job_${job.status}_landscape${if (fontScale == 2f) "_large_font" else ""}"
    val theme = if (dark) "dark" else "light"
    rule.onRoot().captureRoboImage(filePath = "src/test/screenshots/${variant}_$theme.png")
    rule.onNodeWithTag("job_summary").performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 2_000f) }
    rule.waitForIdle()
    assertControlsAndLog()
    if (!success && fontScale == 2f) {
      rule.onRoot().captureRoboImage(filePath = "src/test/screenshots/${variant}_summary_scrolled_$theme.png")
    }
    rule.onNodeWithTag("retry_job").performClick()
    rule.onNodeWithTag("download_artifacts").performClick()
    assertEquals(listOf("retry", "assemble-release-50-artifacts.zip"), actions)
  }

  @Config(qualifiers = LANDSCAPE, sdk = [36])
  @Test fun failed_job_landscape_light() = captureJob(dark = false, success = false, fontScale = 1f)
  @Config(qualifiers = LANDSCAPE, sdk = [36])
  @Test fun failed_job_landscape_dark() = captureJob(dark = true, success = false, fontScale = 1f)
  @Config(qualifiers = LANDSCAPE, sdk = [36])
  @Test fun successful_job_landscape_light() = captureJob(dark = false, success = true, fontScale = 1f)
  @Config(qualifiers = LANDSCAPE, sdk = [36])
  @Test fun successful_job_landscape_dark() = captureJob(dark = true, success = true, fontScale = 1f)
  @Config(qualifiers = LANDSCAPE, sdk = [36])
  @Test fun failed_job_landscape_large_font_light() = captureJob(dark = false, success = false, fontScale = 2f)
  @Config(qualifiers = LANDSCAPE, sdk = [36])
  @Test fun failed_job_landscape_large_font_dark() = captureJob(dark = true, success = false, fontScale = 2f)
  @Config(qualifiers = LANDSCAPE, sdk = [36])
  @Test fun successful_job_landscape_large_font_light() = captureJob(dark = false, success = true, fontScale = 2f)
  @Config(qualifiers = LANDSCAPE, sdk = [36])
  @Test fun successful_job_landscape_large_font_dark() = captureJob(dark = true, success = true, fontScale = 2f)

  private fun captureNarrowButtons(dark: Boolean) {
    rule.setContent {
      AtFontScale(dark, 2f) {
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
    val actions = mutableListOf<String>()
    rule.setContent {
      AtFontScale(dark, 2f) {
        NotificationDiagnosticsScreen(
          diagnostics = emptyDiagnostics(),
          checking = false,
          onBack = {},
          onCheckNow = { actions += "check" },
          onOpenSystemSettings = { actions += "settings" },
        )
      }
    }
    rule.onNodeWithTag("notification_diagnostics").performScrollToIndex(1)
    rule.onNodeWithText("Check now", useUnmergedTree = true).assertIsDisplayed().assertTextNotCut()
    rule.onNodeWithText("Android settings", useUnmergedTree = true).assertIsDisplayed().assertTextNotCut()
    rule.onRoot().captureRoboImage(filePath = "src/test/screenshots/notification_diagnostics_large_font_${if (dark) "dark" else "light"}.png")
    rule.onNodeWithTag("check_now").performClick()
    rule.onNodeWithTag("diagnostics_android_settings").performClick()
    assertEquals(listOf("check", "settings"), actions)
  }

  @Test fun diagnostics_buttons_fit_at_200_percent_light() = captureDiagnosticsAt200(dark = false)
  @Test fun diagnostics_buttons_fit_at_200_percent_dark() = captureDiagnosticsAt200(dark = true)

  @Test
  fun reaction_targets_include_the_edges_without_hitting_the_adjacent_row() {
    val toggled = mutableListOf<String>()
    rule.setContent {
      GitLabTheme(reducedMotion = true) {
        Box(Modifier.width(72.dp)) {
          ReactionRow(
            reactions = listOf(
              ReactionSummary("thumbsup", "👍", 3, reactedByMe = true),
              ReactionSummary("heart", "❤️", 2, reactedByMe = false),
            ),
            busyKeys = emptySet(),
            keyPrefix = "issue",
            canReact = true,
            onToggle = { toggled += it },
          )
        }
      }
    }
    fun target(tag: String) = rule.onNodeWithTag(tag).assertHasClickAction()
      .assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
    val first = target("issue_reaction_thumbsup")
    val second = target("issue_reaction_heart")
    val add = target("issue_add_reaction")
    assertTrue(first.fetchSemanticsNode().boundsInRoot.bottom <= second.fetchSemanticsNode().boundsInRoot.top)
    assertTrue(second.fetchSemanticsNode().boundsInRoot.bottom <= add.fetchSemanticsNode().boundsInRoot.top)
    first.performTouchInput { click(Offset(center.x, bottom - 2f)) }
    second.performTouchInput { click(Offset(center.x, top + 2f)) }
    assertEquals(listOf("thumbsup", "heart"), toggled)
    add.performTouchInput { click(Offset(center.x, top + 2f)) }
    rule.onNodeWithText("Rocket").assertIsDisplayed().performClick()
    assertEquals(listOf("thumbsup", "heart", "rocket"), toggled)
  }

  private companion object {
    const val LANDSCAPE = "w800dp-h360dp-land-xxhdpi"
  }
}

@Composable
internal fun AtFontScale(dark: Boolean, fontScale: Float, content: @Composable () -> Unit) {
  val current = LocalDensity.current
  CompositionLocalProvider(LocalDensity provides Density(current.density, fontScale = fontScale)) {
    GitLabTheme(darkTheme = dark, reducedMotion = true, content = content)
  }
}

/**
 * Assert a label is shown whole: it is laid out again the way the node was measured, and no word
 * is split across lines, no line is wider than the node and every glyph box lies inside the node.
 *
 * The result that semantics hands out is not usable directly. It is rebuilt at the full width the
 * parent offered, so its paragraph is that wide (2118 px for a 168 px "Retry job") and
 * [TextLayoutResult.hasVisualOverflow] is true for every label that took less than the offered width.
 */
internal fun SemanticsNodeInteraction.assertTextNotCut(): SemanticsNodeInteraction {
  val node = fetchSemanticsNode()
  val results = mutableListOf<TextLayoutResult>()
  val action = node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action
  assertTrue("no text layout on the node", action != null && action(results))
  assertTrue("no text layout result", results.isNotEmpty())
  for (result in results) {
    val input = result.layoutInput
    val label = input.text.text
    val real = TextMeasurer(input.fontFamilyResolver, input.density, input.layoutDirection).measure(
      text = input.text,
      style = input.style,
      overflow = input.overflow,
      softWrap = input.softWrap,
      maxLines = input.maxLines,
      constraints = input.constraints,
    )
    val report = "label '$label': node ${node.size}, laid out ${real.size}, lines ${real.lineCount}, " +
      "offered ${input.constraints}, semantics paragraph ${result.multiParagraph.width}"
    println("assertTextNotCut $report")
    assertTrue("label overflows its layout: $report", !real.hasVisualOverflow)
    assertTrue("label is wider than its node: $report", real.size.width <= node.size.width && real.size.height <= node.size.height)
    for (line in 1 until real.lineCount) {
      val start = real.getLineStart(line)
      assertTrue("label breaks a word at index $start: $report", label[start - 1].isWhitespace())
    }
    val visible = node.boundsInRoot
    for (index in label.indices.filterNot { label[it].isWhitespace() }) {
      val glyph = real.getBoundingBox(index).translate(node.positionInRoot)
      assertTrue(
        "glyph $index of '$label' at $glyph is outside $visible",
        glyph.left >= visible.left - 1f && glyph.right <= visible.right + 1f &&
          glyph.top >= visible.top - 1f && glyph.bottom <= visible.bottom + 1f,
      )
    }
  }
  return this
}
