package com.cboyxd.gitlab

import android.content.res.Configuration
import android.provider.Settings
import android.view.WindowInsets
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.core.view.WindowCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.cboyxd.gitlab.data.model.GitLabInstance
import com.cboyxd.gitlab.data.model.GitLabIssue
import com.cboyxd.gitlab.data.model.GitLabMergeRequest
import com.cboyxd.gitlab.data.model.GitLabProject
import com.cboyxd.gitlab.ui.AppScaffoldLayout
import com.cboyxd.gitlab.ui.screens.InstancesScreen
import com.cboyxd.gitlab.ui.screens.MergeRequestDetailScreen
import com.cboyxd.gitlab.ui.screens.NewProjectDialog
import com.cboyxd.gitlab.ui.screens.ProjectSectionScreen
import com.cboyxd.gitlab.ui.screens.RunPipelineScreen
import com.cboyxd.gitlab.ui.theme.GitLabTheme
import com.cboyxd.gitlab.ui.theme.GlSpace
import com.cboyxd.gitlab.ui.viewmodel.FormSubmission
import com.cboyxd.gitlab.ui.viewmodel.Loadable
import com.cboyxd.gitlab.ui.viewmodel.LoginState
import com.cboyxd.gitlab.ui.viewmodel.MergeRequestDetailState
import com.cboyxd.gitlab.ui.viewmodel.ProjectDetailState
import com.cboyxd.gitlab.ui.viewmodel.ProjectSection
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

/** Device evidence through the production scaffold, with deterministic screen data and real system insets. */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 30)
class UiAuditDeviceTest {
  @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
  private val instrumentation = InstrumentationRegistry.getInstrumentation()
  private val device = UiDevice.getInstance(instrumentation)
  private val nav = InstrumentationRegistry.getArguments().getString("audit_nav") ?: "gesture"
  private val dark = InstrumentationRegistry.getArguments().getString("audit_theme") == "dark"
  private val theme = if (dark) "dark" else "light"

  private fun show(content: @Composable () -> Unit) {
    rule.runOnUiThread {
      val activity = rule.activity
      activity.enableEdgeToEdge()
      activity.window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
      WindowCompat.getInsetsController(activity.window, activity.window.decorView).apply {
        isAppearanceLightStatusBars = !dark
        isAppearanceLightNavigationBars = !dark
      }
    }
    rule.setContent {
      GitLabTheme(darkTheme = dark, reducedMotion = true) {
        AppScaffoldLayout { content() }
      }
    }
    rule.waitForIdle()
  }

  private fun shot(state: String) {
    val folder = File(rule.activity.getExternalFilesDir(null), "ui-audit").apply { mkdirs() }
    val file = File(folder, "emulator_${state}_${nav}_$theme.png")
    assertTrue("could not capture $state", device.takeScreenshot(file) && file.length() > 0)
  }

  /** Where the window is, for failure messages: the rotation the emulator really applied. */
  private fun windowState(): String =
    "orientation ${rule.activity.resources.configuration.orientation}, rotation ${rule.activity.display.rotation}, " +
      "bounds ${rule.activity.windowManager.currentWindowMetrics.bounds}"

  /** Saves what the accessibility tree shows, so a failed lookup can be read from the artifact. */
  private fun hierarchy(state: String): String {
    val folder = File(rule.activity.getExternalFilesDir(null), "ui-audit").apply { mkdirs() }
    val file = File(folder, "hierarchy_${state}_${nav}_$theme.xml")
    device.dumpWindowHierarchy(file)
    return file.name
  }

  /**
   * Turns the device to landscape through the automation channel and waits for the activity that
   * the rotation recreates. The activity under test is created before the test body runs, and
   * with the launcher on top the display ignores a user-rotation setting made from the shell.
   */
  private fun rotateToLandscape() {
    device.setOrientationLandscape()
    rule.waitUntil(10_000) { rule.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE }
    rule.waitForIdle()
  }

  @After fun unfreezeRotation() = device.unfreezeRotation()

  private fun insets(): WindowInsets = checkNotNull(rule.activity.window.decorView.rootWindowInsets)

  private fun awaitIme(visible: Boolean) {
    rule.waitUntil(10_000) { insets().isVisible(WindowInsets.Type.ime()) == visible }
    rule.waitForIdle()
  }

  private fun safeBottom(ime: Boolean = false): Int {
    val imeType = if (ime) WindowInsets.Type.ime() else 0
    val obstruction = insets().getInsets(WindowInsets.Type.navigationBars() or imeType).bottom
    assertTrue("fixture has no bottom system bar or keyboard", obstruction > 0)
    return rule.activity.windowManager.currentWindowMetrics.bounds.height() - obstruction
  }

  private fun near(expected: Float, actual: Float) =
    assertTrue("expected edge $expected px, observed $actual px", abs(expected - actual) <= 2f)

  @Composable
  private fun Pipeline() {
    RunPipelineScreen(
      projectPath = "example/rocket",
      defaultRef = "release/1.5",
      submission = FormSubmission.Idle,
      onRun = {},
      onClearResult = {},
      onBack = {},
    )
  }

  @Test fun pipeline_form_clears_navigation_and_ime() {
    show { Pipeline() }
    val viewport = rule.onNodeWithTag("pipeline_form_viewport")
    val field = rule.onNodeWithTag("pipeline_ref")
    val submit = rule.onNodeWithTag("run_pipeline_confirm")

    fun assertForm(ime: Boolean) {
      val safe = safeBottom(ime).toFloat()
      near(safe, viewport.fetchSemanticsNode().boundsInRoot.bottom)
      field.assertIsDisplayed()
      assertTrue(submit.assertIsDisplayed().fetchSemanticsNode().boundsInRoot.bottom <= safe)
    }

    awaitIme(false)
    assertForm(ime = false)
    shot("pipeline_ime_down")
    field.performClick()
    awaitIme(true)
    assertForm(ime = true)
    shot("pipeline_ime_up")
    device.pressBack()
    awaitIme(false)
    assertForm(ime = false)
  }

  @Test fun merge_request_footer_clears_navigation() {
    show {
      MergeRequestDetailScreen(
        state = MergeRequestDetailState(
          projectId = 1,
          iid = 12,
          mergeRequest = Loadable(
            GitLabMergeRequest(
              id = 12, iid = 12, projectId = 1, title = "Fix the launch button", state = "opened",
              sourceBranch = "fix/launch", targetBranch = "main", description = "Keep controls visible while reviewing.",
            ),
            loaded = true,
          ),
          notes = Loadable(emptyList(), loaded = true),
          diffs = Loadable(emptyList(), loaded = true),
          commits = Loadable(emptyList(), loaded = true),
        ),
        labels = emptyMap(),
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
      )
    }
    val footer = rule.onNodeWithTag("mr_comment_footer")
    near(safeBottom().toFloat(), footer.assertIsDisplayed().fetchSemanticsNode().boundsInRoot.bottom)
    rule.onNode(hasText("Comment") and hasClickAction()).assertIsDisplayed()
    rule.onNode(hasText("Details") and hasClickAction()).assertIsDisplayed()
    shot("merge_request_footer")
  }

  @Test fun project_list_foot_clears_navigation() {
    val issueCount = 30
    show {
      ProjectSectionScreen(
        section = ProjectSection.ISSUES,
        state = ProjectDetailState(
          projectId = 1,
          project = Loadable(GitLabProject(id = 1, name = "rocket"), loaded = true),
          issues = Loadable(
            (1..issueCount).map { id ->
              GitLabIssue(id.toLong(), id.toLong(), 1L, "Launch checklist $id", state = "opened")
            },
            loaded = true,
          ),
        ),
        labels = emptyMap(),
        canWrite = true,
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
        onNavigate = {},
        onOpenInBrowser = {},
      )
    }
    rule.onNode(hasScrollToIndexAction()).performScrollToIndex(issueCount)
    val tail = rule.onNode(hasText("Launch checklist $issueCount") and hasClickAction())
    val density = rule.activity.resources.displayMetrics.density
    val gap = safeBottom() - tail.assertIsDisplayed().fetchSemanticsNode().boundsInRoot.bottom
    near((GlSpace.group.value + 1f) * density, gap)
    shot("project_list_foot")
  }

  @Test fun landscape_cutout_clears_back_and_first_column() {
    rotateToLandscape()
    show { Pipeline() }
    assertEquals(windowState(), Configuration.ORIENTATION_LANDSCAPE, rule.activity.resources.configuration.orientation)
    val cutout = checkNotNull(insets().displayCutout) { "the landscape cutout overlay was not applied" }
    assertTrue("fixture must place the notch at the first content column", cutout.safeInsetLeft > 0)
    val bars = insets().getInsets(WindowInsets.Type.systemBars())
    val safeLeft = maxOf(cutout.safeInsetLeft, bars.left).toFloat()
    val density = rule.activity.resources.displayMetrics.density
    val backLeft = rule.onNodeWithContentDescription("Back").assertIsDisplayed().fetchSemanticsNode().boundsInRoot.left
    assertTrue("back control overlaps the cutout or has an extra left inset", backLeft - safeLeft in 0f..(12f * density))
    val fieldLeft = rule.onNodeWithTag("pipeline_ref").assertIsDisplayed().fetchSemanticsNode().boundsInRoot.left
    near(safeLeft + GlSpace.margin.value * density, fieldLeft)
    shot("landscape_cutout")
  }

  @Test fun accessibility_tree_exposes_one_remove_per_account() {
    val primary = GitLabInstance(id = "a", name = "Primary", url = "https://example.com", token = "", isActive = true)
    val secondary = primary.copy(id = "b", name = "Secondary", isActive = false)
    val switched = mutableListOf<String>()
    val deleted = mutableListOf<String>()
    show {
      InstancesScreen(
        activeInstance = primary,
        savedInstances = listOf(primary, secondary),
        loginState = LoginState(),
        savedClientId = "",
        openAddOnStart = false,
        onAddOpened = {},
        onSwitchInstance = { switched += it },
        onDeleteInstance = { deleted += it },
        onSignInWithPassword = { _, _, _, _ -> },
        onSubmitTwoFactor = {},
        onSignInWithOAuth = { _, _, _ -> },
        onSignInWithToken = { _, _, _ -> },
        onClearLogin = {},
        onBack = {},
      )
    }
    for (account in listOf(primary, secondary)) {
      // The icon carries the description and its button, one level up, is the clickable control.
      // The tree is rebuilt after each dialog closes, so wait for the control to come back.
      val actions = device.wait(Until.findObjects(By.desc("Remove ${account.name}")), 5_000).orEmpty()
      assertEquals("Remove ${account.name} controls, tree in ${hierarchy("accounts")}", 1, actions.size)
      val icon = actions.single()
      assertTrue("Remove ${account.name} is not inside a clickable control", icon.isClickable || icon.parent?.isClickable == true)
      icon.click()
      rule.onNodeWithText("Remove ${account.name}?").assertIsDisplayed()
      rule.runOnIdle {
        assertTrue(switched.isEmpty())
        assertTrue(deleted.isEmpty())
      }
      // Cancel through the same channel as the tap that opened the dialog, then wait for it to close.
      fun closed() = device.wait(Until.gone(By.text("Remove ${account.name}?")), 3_000)
      val log = StringBuilder()
      val cancel = checkNotNull(device.wait(Until.findObject(By.text("Cancel")), 5_000)) { "no Cancel in the dialog" }
      log.appendLine("cancel bounds ${cancel.visibleBounds} parent ${cancel.parent?.visibleBounds} parentClickable ${cancel.parent?.isClickable}")
      cancel.click()
      var ok = closed()
      log.appendLine("A uiautomator click closes: $ok")
      if (!ok) {
        rule.onNodeWithText("Cancel").performClick()
        ok = closed()
        log.appendLine("B compose click closes: $ok")
      }
      if (!ok) {
        device.click(cancel.visibleCenter.x, cancel.visibleCenter.y)
        ok = closed()
        log.appendLine("C device click closes: $ok")
      }
      if (!ok) {
        device.pressBack()
        ok = closed()
        log.appendLine("D back closes: $ok")
      }
      File(File(rule.activity.getExternalFilesDir(null), "ui-audit").apply { mkdirs() }, "remove_dialog_${account.name}.txt").writeText(log.toString())
      assertTrue("the dialog did not close with Cancel: $log", log.contains("A uiautomator click closes: true"))
    }
    rule.onNodeWithTag("instance_row_b").performClick()
    rule.runOnIdle { assertEquals(listOf("b"), switched) }
  }

  /**
   * The New project dialog in landscape with the real keyboard up and both fields filled in through
   * it: the fields, the error and both actions must stay reachable above the keyboard.
   */
  @Test fun new_project_dialog_stays_reachable_above_the_keyboard_in_landscape() {
    rotateToLandscape()
    show {
      NewProjectDialog(
        submission = FormSubmission.Failed("Name is already taken"),
        onDismiss = {},
        onCreate = { _, _, _ -> },
        onClearFailure = {},
      )
    }
    assertEquals(windowState(), Configuration.ORIENTATION_LANDSCAPE, rule.activity.resources.configuration.orientation)
    // The dialog is a window of its own, so the keyboard is found as the input method's window.
    val imePackage = checkNotNull(
      Settings.Secure.getString(instrumentation.targetContext.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD),
    ).substringBefore('/')
    fun awaitKeyboard() {
      assertTrue("the keyboard did not appear", device.wait(Until.hasObject(By.pkg(imePackage)), 10_000))
      rule.waitForIdle()
    }
    // The input method's window starts with a transparent strip above its keys; the keyboard proper is
    // the topmost part that is more than a strip tall.
    fun keyboardTop() = device.findObjects(By.pkg(imePackage)).map { it.visibleBounds }
      .filter { it.height() >= 100 }.minOfOrNull { it.top } ?: error("no keyboard window")
    // Only the dialog content scrolls; Cancel and Create project are pinned actions in sibling slots,
    // so they are asserted where they sit and never scrolled to.
    fun assertAboveKeyboard(text: String, scrolls: Boolean = true) {
      val node = rule.onNodeWithText(text)
      (if (scrolls) node.performScrollTo() else node).assertIsDisplayed()
      // The accessibility tree follows a scroll a moment later, so wait for the text to show up.
      val bounds = checkNotNull(device.wait(Until.findObject(By.textContains(text)), 5_000)) { "$text is not on screen" }.visibleBounds
      assertTrue(
        "$text is empty or behind the keyboard: $bounds, keyboard top ${keyboardTop()}",
        !bounds.isEmpty && bounds.bottom <= keyboardTop(),
      )
      if (!scrolls) {
        // A pinned action is whole: what the device shows is as large as the control itself.
        val box = rule.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue(
          "$text is clipped: shows $bounds of ${box.width} x ${box.height} px",
          abs(bounds.width() - box.width) <= 2f && abs(bounds.height() - box.height) <= 2f,
        )
      }
    }

    // Each field is typed into through the real keyboard, and the text must have landed in it
    // before the next one is focused.
    fun typeInto(field: String, text: String) {
      rule.onNodeWithText(field).performSemanticsAction(SemanticsActions.RequestFocus)
      awaitKeyboard()
      device.executeShellCommand("input text $text")
      rule.waitUntil(5_000) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }
    rule.onNodeWithText("Name").performClick()
    typeInto("Name", "rocket")
    typeInto("Description (optional)", "Short_note")

    shot("new_project_keyboard_landscape")
    hierarchy("new_project_keyboard_landscape")
    for (text in listOf("New project", "rocket", "Short_note", "Name is already taken")) assertAboveKeyboard(text)
    for (text in listOf("Cancel", "Create project")) assertAboveKeyboard(text, scrolls = false)
    device.pressBack()
  }
}
