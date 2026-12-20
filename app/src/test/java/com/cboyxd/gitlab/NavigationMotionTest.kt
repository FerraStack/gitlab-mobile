package com.cboyxd.gitlab

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.cboyxd.gitlab.data.model.GitLabInstance
import com.cboyxd.gitlab.ui.AppScaffoldLayout
import com.cboyxd.gitlab.ui.NavigationPages
import com.cboyxd.gitlab.ui.NavigationPane
import com.cboyxd.gitlab.ui.theme.GitLabTheme
import com.cboyxd.gitlab.ui.viewmodel.BottomTab
import com.cboyxd.gitlab.ui.viewmodel.GitLabUiState
import com.cboyxd.gitlab.ui.viewmodel.ScreenDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NavigationMotionTest {
  @get:Rule val rule = createComposeRule()
  private val home = GitLabUiState(bootstrapped = true, searchQuery = "original")
  private val issues = home.copy(backStack = listOf(ScreenDestination.IssuesList), searchQuery = "loaded")
  private var state by mutableStateOf(home)
  private val heights = mutableMapOf<String, Int>()
  private val mounted = mutableSetOf<String>()
  private var barMounts = 0
  private var homeTaps = 0

  private fun show(reduced: Boolean = false) {
    rule.mainClock.autoAdvance = false
    rule.setContent {
      GitLabTheme(darkTheme = true, reducedMotion = reduced) {
        NavigationPages(state) { page, _ ->
          AppScaffoldLayout(bottomBar = {
            if (page.destination == ScreenDestination.MainTabs) {
              DisposableEffect(Unit) {
                barMounts++
                onDispose {}
              }
              Box(Modifier.height(72.dp))
            }
          }) {
            NavigationPane(page, Modifier.fillMaxSize()) { pane ->
              val name = if (pane.destination == ScreenDestination.MainTabs) pane.currentTab.title else "Issues"
              DisposableEffect(name) {
                mounted.add(name)
                onDispose { mounted.remove(name) }
              }
              // An action on Home, empty space in the same position on the next screen.
              val target = if (name == "Home") Modifier.clickable { homeTaps++ } else Modifier
              Box(Modifier.fillMaxSize().onSizeChanged { heights[name] = it.height }.then(target)) {
                Text("$name ${pane.searchQuery}")
              }
            }
          }
        }
      }
    }
    rule.mainClock.advanceTimeBy(300)
    rule.waitForIdle()
  }

  private fun move(next: GitLabUiState, elapsed: Long = 64) {
    // A paused test clock does not pump Android's global snapshot write observer.
    // Commit before the frame, then let the real Scaffold subcompose its content.
    rule.runOnIdle { Snapshot.withMutableSnapshot { state = next } }
    rule.mainClock.advanceTimeByFrame()
    rule.waitForIdle()
    if (elapsed > 16) {
      rule.mainClock.advanceTimeBy(elapsed - 16)
      rule.waitForIdle()
    }
  }

  @Test fun pushing_and_popping_preserve_both_viewports_during_the_transition() {
    show()
    val homeHeight = heights.getValue("Home")
    move(issues)
    assertEquals(setOf("Home", "Issues"), mounted)
    assertEquals(homeHeight, heights.getValue("Home"))
    val detailsHeight = heights.getValue("Issues")
    assertTrue(detailsHeight > homeHeight)
    rule.mainClock.advanceTimeBy(300)
    rule.waitForIdle()
    assertEquals(setOf("Issues"), mounted)
    move(home)
    assertEquals(detailsHeight, heights.getValue("Issues"))
    assertEquals(homeHeight, heights.getValue("Home"))
    rule.mainClock.advanceTimeBy(300)
    rule.waitForIdle()
    assertEquals(setOf("Home"), mounted)
  }

  @Test fun pending_data_does_not_leak_into_the_old_screen_and_cancel_resumes_updates() {
    show()
    move(home.copy(pendingDestination = ScreenDestination.IssuesList, searchQuery = "partial"))
    rule.onNodeWithText("Home original").assertExists()
    rule.onNodeWithText("Home partial").assertDoesNotExist()
    move(home.copy(searchQuery = "updated"))
    rule.onNodeWithText("Home updated").assertExists()
    assertEquals(1, barMounts)
    assertEquals(setOf("Home"), mounted)
  }

  @Test fun interrupted_tab_switch_keeps_one_navigation_bar_and_finishes_on_last_tab() {
    show()
    move(home.copy(currentTab = BottomTab.PROJECTS))
    move(home.copy(currentTab = BottomTab.INBOX))
    move(home, elapsed = 400)
    assertEquals(1, barMounts)
    assertEquals(setOf("Home"), mounted)
    rule.onNodeWithText("Home original").assertExists()
  }

  @Test fun a_quick_second_tap_cannot_trigger_an_action_on_the_fading_screen() {
    show()
    fun tapCenter() {
      rule.onRoot().performTouchInput { click(center) }
      rule.waitForIdle()
    }
    tapCenter()
    assertEquals(1, homeTaps)
    move(home.copy(currentTab = BottomTab.PROJECTS))
    assertTrue("Home" in mounted)
    tapCenter()
    assertEquals("Tap reached a tab that is fading out", 1, homeTaps)
    move(home, elapsed = 400)
    tapCenter()
    assertEquals(2, homeTaps)
    move(issues)
    assertTrue("Home" in mounted)
    tapCenter()
    assertEquals("Tap reached a page that is fading out", 2, homeTaps)
  }

  @Test fun navigating_during_a_press_cancels_it_and_a_quick_return_is_interactive() {
    show()
    rule.onRoot().performTouchInput { down(center) }
    move(home.copy(currentTab = BottomTab.PROJECTS))
    rule.onRoot().performTouchInput { up() }
    rule.waitForIdle()
    assertEquals("An interrupted press must not click through", 0, homeTaps)
    move(home, elapsed = 48)
    rule.onRoot().performTouchInput { click(center) }
    rule.waitForIdle()
    assertEquals("The selected tab must accept input immediately", 1, homeTaps)
  }

  @Test fun reduced_motion_replaces_both_kinds_of_content_in_one_frame() {
    show(reduced = true)
    move(home.copy(currentTab = BottomTab.INBOX), elapsed = 16)
    assertEquals(setOf("Inbox"), mounted)
    move(issues, elapsed = 16)
    assertEquals(setOf("Issues"), mounted)
  }

  @Test fun switching_accounts_drops_the_previous_scene_even_during_an_exit() {
    show()
    move(issues)
    move(home.copy(activeInstance = GitLabInstance(id = "two", name = "Second", url = "https://example.org")))
    assertEquals(setOf("Home"), mounted)
    rule.onNodeWithText("Issues loaded").assertDoesNotExist()
  }
}
