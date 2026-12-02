package com.cboyxd.gitlab

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextReplacement
import com.cboyxd.gitlab.data.auth.GitLabAuth
import com.cboyxd.gitlab.data.model.GitLabInstance
import com.cboyxd.gitlab.ui.screens.InstancesScreen
import com.cboyxd.gitlab.ui.theme.GitLabTheme
import com.cboyxd.gitlab.ui.viewmodel.LoginState
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Sign-in: guest browsing is the default, never a sign-in method. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [36])
class InstancesScreenTest {

  @get:Rule val rule = createComposeRule()

  private val restoration = StateRestorationTester(rule)
  private val switched = mutableListOf<String>()
  private val deleted = mutableListOf<String>()
  private val submitted = mutableListOf<String>()
  private var login by mutableStateOf(LoginState())

  private fun record(value: String) {
    submitted += value
    login = login.copy(inProgress = true)
  }

  private fun show(active: GitLabInstance, saved: List<GitLabInstance>, openAdd: Boolean) {
    restoration.setContent {
      GitLabTheme(darkTheme = true, reducedMotion = true) {
        InstancesScreen(
          activeInstance = active,
          savedInstances = saved,
          loginState = login,
          savedClientId = "",
          openAddOnStart = openAdd,
          onAddOpened = {},
          onSwitchInstance = { switched += it },
          onDeleteInstance = { deleted += it },
          onSignInWithPassword = { _, _, _, value -> record(value) },
          onSubmitTwoFactor = ::record,
          onSignInWithOAuth = { _, _, value -> record(value) },
          onSignInWithToken = { _, _, value -> record(value) },
          onClearLogin = {},
          onBack = {},
        )
      }
    }
  }

  @Test
  fun `active and inactive accounts expose one independent removal control`() {
    val active = Fakes.signedIn.copy(id = "a", name = "Primary")
    val inactive = Fakes.signedIn.copy(id = "b", name = "Secondary", isActive = false)
    show(active, listOf(active, inactive), openAdd = false)
    rule.onNodeWithTag("instance_row_a").assertHasNoClickAction()
    rule.onNodeWithTag("instance_row_b").assertHasClickAction()
    for (account in listOf(active, inactive)) {
      val row = rule.onNodeWithTag("instance_row_${account.id}").fetchSemanticsNode()
      assertTrue(row.config.getOrNull(SemanticsActions.CustomActions).isNullOrEmpty())
      rule.onAllNodesWithContentDescription("Remove ${account.name}").assertCountEquals(1)
      rule.onNodeWithContentDescription("Remove ${account.name}").assertHasClickAction().performClick()
      restoration.emulateSavedInstanceStateRestore()
      rule.onNodeWithText("Remove ${account.name}?").assertIsDisplayed()
      assertTrue(switched.isEmpty())
      assertEquals(if (account == active) emptyList() else listOf("a"), deleted)
      rule.onNodeWithText("Sign out").performClick()
    }
    assertEquals(listOf("a", "b"), deleted)
    rule.onNodeWithTag("instance_row_b").performClick()
    assertEquals(listOf("b"), switched)
  }

  @OptIn(ExperimentalTestApi::class)
  private fun checkDone(tag: String, value: String, error: String, method: String? = null, twoFactor: Boolean = false) {
    show(GitLabAuth.GUEST, emptyList(), openAdd = true)
    if (method != null) rule.onNodeWithText(method).performClick()
    if (twoFactor) rule.runOnIdle { login = LoginState(needsTwoFactor = true) }
    if (method == "Password" && !twoFactor) {
      rule.onNodeWithTag("instance_username_input").performTextReplacement("example")
    }
    val field = rule.onNodeWithTag(tag)
    field.performClick().performImeAction()
    rule.onNodeWithText(error).assertExists()
    assertTrue(submitted.isEmpty())
    field.performTextReplacement(value)
    field.performImeAction()
    assertEquals(listOf(value), submitted)
    field.assertIsNotEnabled()
    rule.onNodeWithTag("sign_in_button").assertIsNotEnabled()
  }

  @Test fun done_submits_token_once() =
    checkDone("instance_token_input", "fixture", "Paste an access token with the api scope.")

  @Test fun done_submits_application_id_once() =
    checkDone("oauth_client_id_input", "fixture", "Enter the application ID from your GitLab server.", method = "OAuth")

  @Test fun done_submits_password_once() =
    checkDone("instance_password_input", "fixture", "Enter your password.", method = "Password")

  @Test fun done_submits_2fa_once() =
    checkDone("two_factor_input", "123456", "Enter the code from your authenticator app.", method = "Password", twoFactor = true)

  @Test
  fun `guest without accounts is invited to sign in`() {
    show(GitLabAuth.GUEST, emptyList(), openAdd = false)
    rule.onNodeWithText("browsing as a guest", substring = true).assertIsDisplayed()
    // The guest is not a saved server.
    rule.onNodeWithText("Signed-in accounts").assertDoesNotExist()
    rule.onNodeWithText("Sign in").performClick()
    rule.waitForIdle()
    rule.onNodeWithText("Sign-in method").assertExists()
  }

  @Test
  fun `sign-in methods are token, oauth and password only`() {
    show(GitLabAuth.GUEST, emptyList(), openAdd = true)
    rule.waitForIdle()

    rule.onNodeWithText("Sign-in method").assertExists()
    assertTrue(rule.onAllNodesWithText("Access token").fetchSemanticsNodes().isNotEmpty())
    rule.onNodeWithText("OAuth").assertExists()
    rule.onNodeWithText("Password").assertExists()
    rule.onNodeWithText("No sign-in").assertDoesNotExist()
    rule.onNodeWithText("Browse without signing in").assertDoesNotExist()
  }

  @Test
  fun `a signed-in account is listed and guest is not offered`() {
    show(Fakes.signedIn, listOf(Fakes.signedIn), openAdd = false)
    rule.onNodeWithText("Signed-in accounts").assertExists()
    assertTrue(rule.onAllNodesWithText("@tanuki", substring = true).fetchSemanticsNodes().isNotEmpty())
    rule.onNodeWithText("No sign-in").assertDoesNotExist()
    rule.onNodeWithText("Guest", substring = true).assertDoesNotExist()
  }
}
