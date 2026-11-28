package com.matchitcampus.app.ui.auth

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.matchitcampus.app.R
import com.matchitcampus.app.ui.theme.MatchItCampusTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Compose UI test for the stateless [LoginScreen].
 *
 * The real `LoginViewModel` needs Firebase, so the test hosts the screen with a tiny state holder
 * that does what the ViewModel does on submit: run [AuthValidator] and put the errors into
 * [LoginUiState]. That checks the screen shows the validator's errors under the right fields.
 * Nodes are found by the tags in [AuthTestTags] and by the error text itself.
 */
@RunWith(AndroidJUnit4::class)
class LoginScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun showLogin() {
        compose.setContent {
            MatchItCampusTheme {
                var state by remember { mutableStateOf(LoginUiState()) }
                LoginScreen(
                    state = state,
                    onEmailChange = { state = state.copy(email = it, emailError = null) },
                    onPasswordChange = { state = state.copy(password = it, passwordError = null) },
                    onTogglePasswordVisible = { state = state.copy(passwordVisible = !state.passwordVisible) },
                    onSubmit = {
                        state = state.copy(
                            emailError = AuthValidator.email(state.email),
                            passwordError = AuthValidator.loginPassword(state.password),
                        )
                    },
                    onRegisterClick = {},
                )
            }
        }
    }

    @Test
    fun emptyFields_showAnErrorUnderEach() {
        showLogin()

        compose.onNodeWithTag(AuthTestTags.SUBMIT).performClick()

        compose.onNodeWithText(context.getString(R.string.error_email_required)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.error_password_required)).assertIsDisplayed()
    }

    @Test
    fun badEmail_showsTheInvalidEmailError() {
        showLogin()

        compose.onNodeWithTag(AuthTestTags.EMAIL).performTextInput("riya-at-example")
        compose.onNodeWithTag(AuthTestTags.PASSWORD).performTextInput("secret1")
        compose.onNodeWithTag(AuthTestTags.SUBMIT).performClick()

        compose.onNodeWithText(context.getString(R.string.error_email_invalid)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.error_password_required)).assertDoesNotExist()
    }

    @Test
    fun typingClearsTheFieldsError() {
        showLogin()
        compose.onNodeWithTag(AuthTestTags.SUBMIT).performClick()

        compose.onNodeWithTag(AuthTestTags.EMAIL).performTextInput("riya@example.com")

        compose.onNodeWithText(context.getString(R.string.error_email_required)).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.error_password_required)).assertIsDisplayed()
    }
}
