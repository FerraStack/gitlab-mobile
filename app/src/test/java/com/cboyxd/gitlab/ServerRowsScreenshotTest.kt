package com.cboyxd.gitlab

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import com.cboyxd.gitlab.ui.screens.InstancesScreen
import com.cboyxd.gitlab.ui.screens.UserProfileScreen
import com.cboyxd.gitlab.ui.theme.GitLabTheme
import com.cboyxd.gitlab.ui.viewmodel.Loadable
import com.cboyxd.gitlab.ui.viewmodel.LoginState
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The rows that name a GitLab server carry the GitLab mark, not the app's own. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [36])
class ServerRowsScreenshotTest {

  @get:Rule val rule = createComposeRule()

  private val active = Fakes.signedIn.copy(version = "17.5.0")
  private val other = Fakes.signedIn.copy(
    id = "second-account",
    name = "Example Org",
    url = "https://gitlab.example.com",
    username = "tester",
    isActive = false,
    isCustom = true,
  )

  private fun capture(name: String, dark: Boolean, ready: () -> Unit, content: @Composable () -> Unit) {
    rule.setContent { GitLabTheme(darkTheme = dark, reducedMotion = true, content = content) }
    rule.waitForIdle()
    ready()
    rule.onNodeWithContentDescription("GitLab Mobile logo").assertDoesNotExist()
    rule.onRoot().captureRoboImage(filePath = "src/test/screenshots/${name}_${if (dark) "dark" else "light"}.png")
  }

  private fun accounts(dark: Boolean) = capture(
    "server_rows_accounts",
    dark,
    ready = {
      rule.onNodeWithTag("active_instance_card").assertExists()
      rule.onNodeWithTag("instance_row_second-account").assertExists()
    },
  ) {
    InstancesScreen(
      activeInstance = active,
      savedInstances = listOf(active, other),
      loginState = LoginState(),
      savedClientId = "",
      openAddOnStart = false,
      onAddOpened = {},
      onSwitchInstance = {},
      onDeleteInstance = {},
      onSignInWithPassword = { _, _, _, _ -> },
      onSubmitTwoFactor = {},
      onSignInWithOAuth = { _, _, _ -> },
      onSignInWithToken = { _, _, _ -> },
      onClearLogin = {},
      onBack = {},
    )
  }

  private fun profile(dark: Boolean) = capture(
    "server_rows_profile",
    dark,
    ready = { rule.onNodeWithText("Manage").assertExists() },
  ) {
    UserProfileScreen(
      activeInstance = active,
      user = Loadable(Fakes.user, loaded = true),
      status = null,
      profileReadme = null,
      onBack = {},
      onOpenSwitcher = {},
      onManageServers = {},
      onSetStatus = {},
      onOpenInBrowser = {},
      onRetry = {},
    )
  }

  @Test fun accounts_light() = accounts(dark = false)
  @Test fun accounts_dark() = accounts(dark = true)
  @Test fun profile_light() = profile(dark = false)
  @Test fun profile_dark() = profile(dark = true)
}
