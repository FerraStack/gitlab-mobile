package com.cboyxd.gitlab

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density

/** Matches a node whose click action carries [label] (Modifier.clickable(onClickLabel = …)). */
fun hasClickLabel(label: String) = SemanticsMatcher("click label = '$label'") {
  it.config.getOrNull(SemanticsActions.OnClick)?.label == label
}

/**
 * Robolectric qualifier for a phone-size window that shows a Dialog or AlertDialog holding a text field.
 *
 * Under Robolectric a platform-width dialog with a text field never lets Compose go idle when the
 * smallest width is below 600 dp (AppNotIdleException from setContent, with no app code involved: a
 * bare AlertDialog and OutlinedTextField hang the same way, and the same dialog passes from 600 dp
 * or with DialogProperties(usePlatformDefaultWidth = false)). Keeping the window width, height,
 * density and font scale and giving only the framework's resources the 600 dp set avoids the hang.
 * Merge it into the qualifiers of the test; the phone window itself is exercised on a device in
 * UiAuditDeviceTest.
 */
const val DIALOG_FIELD_WINDOW = "+sw600dp"

/** The density a text node was laid out with, read from its layout result. */
internal fun SemanticsNodeInteraction.layoutDensity(): Density {
  val results = mutableListOf<TextLayoutResult>()
  val action = fetchSemanticsNode().config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action
  check(action != null && action(results) && results.isNotEmpty()) { "no text layout on the node" }
  return results.first().layoutInput.density
}
