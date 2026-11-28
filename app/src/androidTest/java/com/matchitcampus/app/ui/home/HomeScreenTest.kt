package com.matchitcampus.app.ui.home

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.matchitcampus.app.domain.model.Category
import com.matchitcampus.app.domain.model.Item
import com.matchitcampus.app.domain.model.ItemStatus
import com.matchitcampus.app.domain.model.ItemType
import com.matchitcampus.app.domain.model.SyncState
import com.matchitcampus.app.ui.theme.MatchItCampusTheme
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Compose UI test for the stateless [HomeScreen] with a fake state: no ViewModel, no Room.
 *
 * The host keeps only the selected tab and builds [HomeUiState] from two fixed lists, which is
 * exactly the contract between `HomeViewModel` and the screen (state down, `onTabSelected` up).
 */
@RunWith(AndroidJUnit4::class)
class HomeScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val lostItems = listOf(item("l1", ItemType.LOST, "Blue JBL earbuds"), item("l2", ItemType.LOST, "Brown leather wallet"))
    private val foundItems = listOf(item("f1", ItemType.FOUND, "Black earphone case"))

    @Before
    fun setUp() {
        compose.setContent {
            MatchItCampusTheme {
                var tab by remember { mutableStateOf(ItemType.LOST) }
                HomeScreen(
                    state = HomeUiState(
                        tab = tab,
                        items = if (tab == ItemType.LOST) lostItems else foundItems,
                        isLoading = false,
                    ),
                    query = "",
                    snackbarHostState = remember { SnackbarHostState() },
                    onQueryChange = {},
                    onTabSelected = { tab = it },
                    onFiltersChange = {},
                    onNearMe = {},
                    onNearMeOff = {},
                    onClearSearchAndFilters = {},
                    onRefresh = {},
                    onRetry = {},
                    onPostItem = {},
                    onOpenItem = {},
                )
            }
        }
    }

    @Test
    fun startsOnLost_showingLostItems() {
        compose.onNodeWithTag(HomeTestTags.TAB_LOST).assertIsSelected()
        compose.onNodeWithText("Blue JBL earbuds").assertIsDisplayed()
        compose.onNodeWithText("Brown leather wallet").assertIsDisplayed()
        compose.onNodeWithText("Black earphone case").assertDoesNotExist()
    }

    @Test
    fun switchingToFound_changesTheList() {
        compose.onNodeWithTag(HomeTestTags.TAB_FOUND).performClick()

        compose.onNodeWithTag(HomeTestTags.TAB_FOUND).assertIsSelected()
        compose.onNodeWithText("Black earphone case").assertIsDisplayed()
        compose.onNodeWithText("Blue JBL earbuds").assertDoesNotExist()

        compose.onNodeWithTag(HomeTestTags.TAB_LOST).performClick()
        compose.onNodeWithText("Blue JBL earbuds").assertIsDisplayed()
        compose.onNodeWithText("Black earphone case").assertDoesNotExist()
    }

    private fun item(id: String, type: ItemType, title: String) = Item(
        id = id,
        type = type,
        title = title,
        description = "",
        category = Category.ELECTRONICS,
        status = ItemStatus.OPEN,
        zoneId = null,
        zone = null,
        latitude = null,
        longitude = null,
        addressLine = null,
        eventDate = 0L,
        createdAt = 0L,
        updatedAt = 0L,
        ownerId = "owner",
        ownerName = "Owner",
        verificationQuestion = null,
        hasPhoto = false,
        localPhotoPath = null,
        syncState = SyncState.SYNCED,
    )
}
