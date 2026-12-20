package com.cboyxd.gitlab.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.cboyxd.gitlab.ui.theme.Gl
import com.cboyxd.gitlab.ui.theme.GlMotion
import com.cboyxd.gitlab.ui.theme.glTween
import com.cboyxd.gitlab.ui.viewmodel.GitLabUiState
import com.cboyxd.gitlab.ui.viewmodel.ScreenDestination

private data class Page(val destination: ScreenDestination, val depth: Int)

/** Leave the last committed data in place while loading a different route or drawing an exit. */
@Composable
private fun presented(state: GitLabUiState, freeze: Boolean): GitLabUiState {
  val last = remember { mutableStateOf(state, referentialEqualityPolicy()) }
  if (freeze) return last.value
  SideEffect { last.value = state }
  return state
}

/** The bar/rail belongs to the main page. Pushing a detail must not resize the outgoing list. */
@Composable
internal fun NavigationPages(state: GitLabUiState, content: @Composable (GitLabUiState, Boolean) -> Unit) {
  key(state.activeInstance?.id) {
    val ready = presented(state, freeze = state.pendingDestination != null)
    val page = Page(ready.destination, ready.backStack.size)
    val distance = with(LocalDensity.current) { 24.dp.roundToPx() }
    val forward = if (LocalLayoutDirection.current == LayoutDirection.Ltr) distance else -distance
    Scene(page, ready, Modifier.fillMaxSize(), offset = { from, to ->
      if (to.depth < from.depth) -forward else forward
    }, content = content)
  }
}

/** Only the pane changes between tabs. Keep the selected-item animation and insets continuous. */
@Composable
internal fun NavigationPane(state: GitLabUiState, modifier: Modifier, content: @Composable (GitLabUiState) -> Unit) {
  if (state.destination == ScreenDestination.MainTabs) {
    Scene(state.currentTab, state, modifier) { tab, _ -> content(tab) }
  } else {
    Box(modifier) { content(state) }
  }
}

@Composable
private fun <K> Scene(
  target: K,
  state: GitLabUiState,
  modifier: Modifier,
  offset: ((K, K) -> Int)? = null,
  content: @Composable (GitLabUiState, Boolean) -> Unit,
) {
  if (Gl.reducedMotion) {
    Box(modifier) { key(target) { content(state, true) } }
    return
  }
  // A reversal can reuse a still-visible child. Give the selected child an explicit
  // top layer, even on Home -> Projects -> Home within the duration of one fade.
  // Never draw more than the last two destinations, even during rapid repeats.
  val committed = remember { mutableStateOf(target) }
  val previous = remember(target) { committed.value }
  SideEffect { committed.value = target }
  val distance = offset?.invoke(previous, target) ?: 0
  val opacity = fadeIn(glTween(GlMotion.TAB, false))
  val enter = if (distance == 0) opacity else
    opacity + slideInHorizontally(glTween(GlMotion.MEDIUM, false)) { distance }
  val scenes = if (previous == target) listOf(target) else listOf(previous, target)
  Box(modifier.clipToBounds()) {
    for (scene in scenes) key(scene) {
      val active = scene == target
      val visibility = remember { MutableTransitionState(previous == target) }
      visibility.targetState = active
      AnimatedVisibility(
        visibleState = visibility,
        modifier = Modifier.fillMaxSize().zIndex(if (active) 1f else 0f),
        enter = enter,
        exit = fadeOut(glTween(GlMotion.FAST, false, GlMotion.EaseOut)),
        label = if (offset == null) "tab" else "page",
      ) {
        val data = presented(state, freeze = !active)
        // Keep the same hit path from down to up, even if navigation starts mid-press.
        val interactive = rememberUpdatedState(active)
        val surface = Modifier.fillMaxSize().pointerInput(Unit) {
          awaitPointerEventScope {
            while (true) {
              val event = awaitPointerEvent(PointerEventPass.Initial)
              if (!interactive.value) event.changes.forEach { it.consume() }
            }
          }
        }
        Box(if (active) surface else surface.clearAndSetSemantics {}) { content(data, active) }
      }
    }
  }
}
