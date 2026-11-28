package com.matchitcampus.app.ui.post

import android.net.Uri
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.matchitcampus.app.domain.model.CampusZone
import com.matchitcampus.app.domain.model.Category
import com.matchitcampus.app.domain.model.Item
import com.matchitcampus.app.domain.model.ZoneType
import com.matchitcampus.app.location.LatLng
import com.matchitcampus.app.ui.theme.MatchItCampusTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Compose UI test for the Post form: the stateless [PostItemScreen] driven by a real
 * [PostItemViewModel] over a fake [PostItemDataSource], so the real validation decides whether
 * the Post button is enabled.
 *
 * Title and description are typed through the UI. Category and zone are set through
 * `onAction`, because they open a dropdown menu and a bottom sheet; those popups aren't what this
 * test is about, and setting them directly keeps the test fast and stable.
 */
@RunWith(AndroidJUnit4::class)
class PostItemScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private lateinit var viewModel: PostItemViewModel

    @Before
    fun setUp() {
        viewModel = PostItemViewModel(UiTestPostItemDataSource(), SavedStateHandle())
        compose.setContent {
            MatchItCampusTheme {
                val form by viewModel.form.collectAsStateWithLifecycle()
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                PostItemScreen(
                    form = form,
                    state = state,
                    snackbarHostState = remember { SnackbarHostState() },
                    onAction = viewModel::onAction,
                    onPickPhoto = {},
                    onUseMyLocation = {},
                    onPickPin = {},
                    onBack = {},
                )
            }
        }
    }

    private fun submit() = compose.onNodeWithTag(PostItemTestTags.SUBMIT).performScrollTo()

    private fun fillEverythingButTheQuestion() {
        compose.onNodeWithTag(PostItemTestTags.TITLE).performTextInput("Black earphone case")
        compose.onNodeWithTag(PostItemTestTags.DESCRIPTION).performTextInput("Found near the lift")
        compose.runOnIdle {
            viewModel.onAction(PostItemAction.CategoryChanged(Category.ELECTRONICS))
            viewModel.onAction(PostItemAction.ZoneChanged("block_34"))
        }
    }

    @Test
    fun postButton_isDisabledUntilTheFormIsValid() {
        submit().assertIsNotEnabled()

        compose.onNodeWithTag(PostItemTestTags.TITLE).performTextInput("Black earphone case")
        submit().assertIsNotEnabled()

        compose.onNodeWithTag(PostItemTestTags.DESCRIPTION).performTextInput("Found near the lift")
        submit().assertIsNotEnabled()

        compose.runOnIdle {
            viewModel.onAction(PostItemAction.CategoryChanged(Category.ELECTRONICS))
            viewModel.onAction(PostItemAction.ZoneChanged("block_34"))
        }
        submit().assertIsEnabled()
    }

    @Test
    fun verificationQuestion_onlyAppearsForFound() {
        // The form starts as LOST: no question field at all.
        compose.onNodeWithTag(PostItemTestTags.QUESTION).assertDoesNotExist()

        compose.onNodeWithTag(PostItemTestTags.TYPE_FOUND).performScrollTo().performClick()
        compose.onNodeWithTag(PostItemTestTags.QUESTION).performScrollTo().assertIsDisplayed()

        compose.onNodeWithTag(PostItemTestTags.TYPE_LOST).performScrollTo().performClick()
        compose.onNodeWithTag(PostItemTestTags.QUESTION).assertDoesNotExist()
    }

    @Test
    fun found_isBlockedUntilTheQuestionIsAnswered() {
        fillEverythingButTheQuestion()
        submit().assertIsEnabled() // valid as a LOST post

        compose.onNodeWithTag(PostItemTestTags.TYPE_FOUND).performScrollTo().performClick()
        submit().assertIsNotEnabled()

        compose.onNodeWithTag(PostItemTestTags.QUESTION).performScrollTo().performTextInput("What sticker is on it?")
        submit().assertIsEnabled()
    }
}

/** Just enough data for the form: two zones and a signed-in author. Nothing is really saved. */
private class UiTestPostItemDataSource : PostItemDataSource {
    private val zones = listOf("block_34", "library").map {
        CampusZone(it, it, ZoneType.ACADEMIC, 31.2550, 75.7050, 60.0, isPlaceholder = true)
    }

    override suspend fun loadItem(id: String): Item? = null
    override fun observeZones(): Flow<List<CampusZone>> = flowOf(zones)
    override suspend fun currentAuthor(): Author = Author("riya-uid", "Riya")
    override suspend fun createPhotoDraft(uri: Uri): String = error("not used")
    override fun discardPhotoDraft(path: String) = Unit
    override suspend fun commitPhotoDraft(draftPath: String, itemId: String): String = error("not used")
    override suspend fun removePhoto(itemId: String) = Unit
    override suspend fun saveItem(item: Item, uploadPhoto: Boolean) = Unit
    override suspend fun currentLocation(): LatLng? = null
    override suspend fun addressLine(position: LatLng): String? = null
}
