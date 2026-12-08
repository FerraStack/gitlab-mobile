package com.cboyxd.gitlab

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import com.cboyxd.gitlab.ui.screens.AppLockScreen
import com.cboyxd.gitlab.ui.theme.GitLabTheme
import com.cboyxd.gitlab.ui.theme.GlSpace
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val MEDIUM = "w600dp-h960dp-xhdpi"
private const val TABLET = "w1024dp-h800dp-xhdpi"
private const val COMPACT_LANDSCAPE = "w740dp-h360dp-land-xhdpi"
private const val ERROR = "Too many attempts. Try again later."

/** The app-lock screen on a phone, a medium and a tablet window, in both themes, at 100% and 200% font. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [36])
class AppLockScreenshotTest {

  @get:Rule val rule = createComposeRule()

  private fun show(dark: Boolean, fontScale: Float, error: String? = null) {
    rule.setContent {
      val density = LocalDensity.current.density
      CompositionLocalProvider(LocalDensity provides Density(density, fontScale)) {
        GitLabTheme(darkTheme = dark, reducedMotion = true) { AppLockScreen(errorMessage = error, onUnlock = {}) }
      }
    }
    rule.waitForIdle()
    val mark = rule.onNodeWithContentDescription("GitLab Mobile logo")
    mark.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Image))
    assertWhole(mark)
    assertWhole(rule.onNodeWithText("GitLab Mobile is locked").assertTextNotCut())
    assertWhole(rule.onNodeWithText(error ?: "Verify your identity to continue.").assertTextNotCut())
    // A column that runs out of height squeezes its last child instead of pushing it off screen.
    val unlock = rule.onNodeWithTag("app_lock_unlock_button")
    unlock.assertHeightIsAtLeast(GlSpace.touch)
    assertWhole(unlock)
    assertWhole(rule.onNodeWithText("Unlock", useUnmergedTree = true).assertTextNotCut())
  }

  /** `assertIsDisplayed` accepts a partly visible node, so compare the unclipped bounds with the window. */
  private fun assertWhole(node: SemanticsNodeInteraction) {
    val window = rule.onRoot().getUnclippedBoundsInRoot()
    val bounds = node.getUnclippedBoundsInRoot()
    assertTrue(
      "$bounds is cut by $window",
      bounds.left >= window.left && bounds.top >= window.top &&
        bounds.right <= window.right && bounds.bottom <= window.bottom,
    )
  }

  private fun capture(name: String, dark: Boolean, fontScale: Float, error: String? = null) {
    show(dark, fontScale, error)
    rule.onRoot().captureRoboImage(filePath = "src/test/screenshots/${name}_${if (dark) "dark" else "light"}.png")
  }

  @Test fun phone_light() = capture("lock_screen_phone", dark = false, fontScale = 1f)
  @Test fun phone_dark() = capture("lock_screen_phone", dark = true, fontScale = 1f)
  @Test fun phone_font200_light() = capture("lock_screen_phone_font200", dark = false, fontScale = 2f)
  @Test fun phone_font200_dark() = capture("lock_screen_phone_font200", dark = true, fontScale = 2f)
  @Test fun phone_error_font200_light() = capture("lock_screen_phone_error_font200", dark = false, fontScale = 2f, ERROR)
  @Test fun phone_error_font200_dark() = capture("lock_screen_phone_error_font200", dark = true, fontScale = 2f, ERROR)

  @Config(qualifiers = MEDIUM)
  @Test fun medium_light() = capture("lock_screen_medium", dark = false, fontScale = 1f)
  @Config(qualifiers = MEDIUM)
  @Test fun medium_dark() = capture("lock_screen_medium", dark = true, fontScale = 1f)
  @Config(qualifiers = MEDIUM)
  @Test fun medium_font200_light() = capture("lock_screen_medium_font200", dark = false, fontScale = 2f)
  @Config(qualifiers = MEDIUM)
  @Test fun medium_font200_dark() = capture("lock_screen_medium_font200", dark = true, fontScale = 2f)

  @Config(qualifiers = TABLET)
  @Test fun tablet_light() = capture("lock_screen_tablet", dark = false, fontScale = 1f)
  @Config(qualifiers = TABLET)
  @Test fun tablet_dark() = capture("lock_screen_tablet", dark = true, fontScale = 1f)
  @Config(qualifiers = TABLET)
  @Test fun tablet_font200_light() = capture("lock_screen_tablet_font200", dark = false, fontScale = 2f)
  @Config(qualifiers = TABLET)
  @Test fun tablet_font200_dark() = capture("lock_screen_tablet_font200", dark = true, fontScale = 2f)

  /** The column does not scroll, so the shortest window with the longest text must still hold all of it. */
  @Config(qualifiers = COMPACT_LANDSCAPE)
  @Test fun compact_landscape_error_at_font200_stays_whole() = show(dark = false, fontScale = 2f, ERROR)
}
