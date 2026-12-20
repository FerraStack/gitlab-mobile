package com.cboyxd.gitlab.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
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
  AnimatedContent(
    targetState = target,
    modifier = modifier.clipToBounds(),
    transitionSpec = {
      val distance = offset?.invoke(initialState, targetState) ?: 0
      val opacity = fadeIn(glTween(GlMotion.TAB, false))
      val enter = if (distance == 0) opacity else
        opacity + slideInHorizontally(glTween(GlMotion.MEDIUM, false)) { distance }
      // Only the incoming page moves. Both layers keep their final constraints throughout.
      (enter togetherWith fadeOut(glTween(GlMotion.FAST, false, GlMotion.EaseOut))).using(null)
    },
    label = if (offset == null) "tab" else "page",
  ) { scene ->
    val active = scene == target
    val data = presented(state, freeze = !active)
    // Clearing accessibility actions alone leaves touch targets on the fading layer.
    // Keep the handler in the same hit path from down to up, even if navigation starts mid-press.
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
