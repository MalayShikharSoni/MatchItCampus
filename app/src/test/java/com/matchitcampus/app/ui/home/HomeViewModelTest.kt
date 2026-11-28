package com.matchitcampus.app.ui.home

import androidx.lifecycle.SavedStateHandle
import com.matchitcampus.app.R
import com.matchitcampus.app.domain.matching.SearchHit
import com.matchitcampus.app.domain.model.CampusZone
import com.matchitcampus.app.domain.model.Category
import com.matchitcampus.app.domain.model.Item
import com.matchitcampus.app.domain.model.ItemType
import com.matchitcampus.app.location.LatLng
import com.matchitcampus.app.ui.MainDispatcherRule
import com.matchitcampus.app.ui.TestItems.item
import com.matchitcampus.app.ui.TestItems.zone
import com.matchitcampus.app.ui.util.Formatters
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.IOException
import java.time.LocalDate

/**
 * [HomeViewModel] with a fake [FeedDataSource]: no Room, no Firebase, no model.
 *
 * Time is virtual (see [MainDispatcherRule]), so the 300 ms search debounce is checked exactly:
 * `advanceTimeBy` moves the clock and runs whatever was due.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

    @get:Rule
    val mainRule = MainDispatcherRule()

    private val today = LocalDate.of(2026, 11, 24)
    private fun daysAgo(days: Long) = Formatters.eventDateMillis(today.minusDays(days))

    private val block34 = zone("block_34")
    private val earbudsCase = item("earbuds", type = ItemType.LOST, category = Category.ELECTRONICS, zone = block34, eventDate = daysAgo(1))
    private val bottle = item("bottle", type = ItemType.LOST, category = Category.WATER_BOTTLES, eventDate = daysAgo(3))
    private val wallet = item("wallet", type = ItemType.LOST, category = Category.WALLETS_CARDS, zone = block34, eventDate = daysAgo(20))
    private val foundSpecs = item("specs", type = ItemType.FOUND, category = Category.ACCESSORIES, eventDate = daysAgo(2))

    private val fake = FakeFeedDataSource(
        lost = listOf(earbudsCase, bottle, wallet), // Room's order: newest post first
        found = listOf(foundSpecs),
        zones = listOf(block34),
    )

    private fun newViewModel(handle: SavedStateHandle = SavedStateHandle()) =
        HomeViewModel(fake, handle, today = { today })

    /** `uiState` uses `WhileSubscribed`, so something must collect it, as the screen would. */
    private fun TestScope.collect(viewModel: HomeViewModel) {
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
    }

    private fun HomeViewModel.ids() = uiState.value.items.map { it.id }

    @Test
    fun startsOnTheLostTab_withRoomsOrder() = runTest(mainRule.dispatcher) {
        val viewModel = newViewModel()
        collect(viewModel)

        val state = viewModel.uiState.value
        assertEquals(ItemType.LOST, state.tab)
        assertFalse(state.isLoading)
        assertEquals(listOf("earbuds", "bottle", "wallet"), viewModel.ids())
        assertEquals(listOf(block34), state.zones)
        assertFalse(state.isFiltered)
    }

    @Test
    fun switchingTabs_showsTheOtherPool() = runTest(mainRule.dispatcher) {
        val viewModel = newViewModel()
        collect(viewModel)

        viewModel.onTabSelected(ItemType.FOUND)
        runCurrent()

        assertEquals(ItemType.FOUND, viewModel.uiState.value.tab)
        assertEquals(listOf("specs"), viewModel.ids())
    }

    @Test
    fun filters_narrowTheList_andClearingBringsEverythingBack() = runTest(mainRule.dispatcher) {
        val viewModel = newViewModel()
        collect(viewModel)

        viewModel.onFiltersChange(FeedFilters(zoneId = "block_34"))
        runCurrent()
        assertEquals(listOf("earbuds", "wallet"), viewModel.ids())
        assertTrue(viewModel.uiState.value.isFiltered)

        viewModel.onFiltersChange(FeedFilters(zoneId = "block_34", date = DateFilter.LAST_7_DAYS))
        runCurrent()
        assertEquals(listOf("earbuds"), viewModel.ids())

        viewModel.onClearSearchAndFilters()
        runCurrent()
        assertEquals(listOf("earbuds", "bottle", "wallet"), viewModel.ids())
        assertFalse(viewModel.uiState.value.isFiltered)
    }

    @Test
    fun search_waitsForTypingToPause_thenRunsOnce() = runTest(mainRule.dispatcher) {
        val viewModel = newViewModel()
        collect(viewModel)

        // Three keystrokes 100 ms apart: each one restarts the 300 ms debounce timer.
        viewModel.onQueryChange("e")
        advanceTimeBy(100)
        viewModel.onQueryChange("ea")
        advanceTimeBy(100)
        viewModel.onQueryChange("bottle")
        advanceTimeBy(299)
        runCurrent()

        // 299 ms after the last keystroke: no search yet, but the screen shows it's coming.
        assertEquals(emptyList<String>(), fake.searchCalls)
        assertTrue(viewModel.uiState.value.isSearching)
        // The list keeps its normal order until the ranking arrives.
        assertEquals(listOf("earbuds", "bottle", "wallet"), viewModel.ids())

        advanceTimeBy(2)
        runCurrent()

        assertEquals(listOf("bottle@LOST"), fake.searchCalls)
        assertFalse(viewModel.uiState.value.isSearching)
        assertTrue(viewModel.uiState.value.isFiltered)
        // Ranked by the fake's relevance: bottle first, then the others.
        assertEquals("bottle", viewModel.ids().first())
    }

    @Test
    fun search_sameTextAfterTrimming_isNotRunAgain() = runTest(mainRule.dispatcher) {
        val viewModel = newViewModel()
        collect(viewModel)

        viewModel.onQueryChange("bottle")
        advanceUntilIdle()
        viewModel.onQueryChange("bottle  ")
        advanceUntilIdle()

        // distinctUntilChanged() after trim(): the second text is the same search.
        assertEquals(listOf("bottle@LOST"), fake.searchCalls)
    }

    @Test
    fun search_rerunsForTheOtherTab() = runTest(mainRule.dispatcher) {
        val viewModel = newViewModel()
        collect(viewModel)

        viewModel.onQueryChange("glasses")
        advanceUntilIdle()
        viewModel.onTabSelected(ItemType.FOUND)
        advanceUntilIdle()

        assertEquals(listOf("glasses@LOST", "glasses@FOUND"), fake.searchCalls)
    }

    @Test
    fun clearingTheSearch_restoresTheNormalOrder() = runTest(mainRule.dispatcher) {
        val viewModel = newViewModel()
        collect(viewModel)

        viewModel.onQueryChange("wallet")
        advanceUntilIdle()
        assertEquals("wallet", viewModel.ids().first())

        viewModel.onQueryChange("")
        advanceUntilIdle()
        assertEquals(listOf("earbuds", "bottle", "wallet"), viewModel.ids())
        assertFalse(viewModel.uiState.value.isFiltered)
    }

    @Test
    fun failedSearch_keepsTheFeedInItsNormalOrder() = runTest(mainRule.dispatcher) {
        fake.failSearch = true
        val viewModel = newViewModel()
        collect(viewModel)

        viewModel.onQueryChange("wallet")
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isSearching)
        assertEquals(listOf("earbuds", "bottle", "wallet"), viewModel.ids())
    }

    @Test
    fun tabAndQuery_areRestoredFromSavedState() = runTest(mainRule.dispatcher) {
        // What Android hands back after process death.
        val handle = SavedStateHandle(mapOf(HomeViewModel.KEY_TAB to "FOUND", HomeViewModel.KEY_QUERY to "specs"))
        val viewModel = newViewModel(handle)
        collect(viewModel)
        advanceUntilIdle()

        assertEquals("specs", viewModel.query.value)
        assertEquals(ItemType.FOUND, viewModel.uiState.value.tab)
        assertEquals(listOf("specs@FOUND"), fake.searchCalls)
    }

    @Test
    fun typing_isSavedToSavedState() = runTest(mainRule.dispatcher) {
        val handle = SavedStateHandle()
        val viewModel = newViewModel(handle)

        viewModel.onQueryChange("earbuds")
        viewModel.onTabSelected(ItemType.FOUND)

        assertEquals("earbuds", handle.get<String>(HomeViewModel.KEY_QUERY))
        assertEquals("FOUND", handle.get<String>(HomeViewModel.KEY_TAB))
    }

    @Test
    fun feedError_showsTheErrorState_andRetryRecovers() = runTest(mainRule.dispatcher) {
        fake.feedFailuresLeft = 1
        val viewModel = newViewModel()
        collect(viewModel)
        assertTrue(viewModel.uiState.value.hasError)
        assertEquals(emptyList<String>(), viewModel.ids())

        viewModel.onRetry()
        runCurrent()

        assertFalse(viewModel.uiState.value.hasError)
        assertEquals(listOf("earbuds", "bottle", "wallet"), viewModel.ids())
    }

    @Test
    fun refresh_showsTheSpinnerUntilSyncFinishes() = runTest(mainRule.dispatcher) {
        val viewModel = newViewModel()
        collect(viewModel)

        viewModel.onRefresh()
        runCurrent()
        assertTrue(viewModel.uiState.value.isRefreshing)

        viewModel.onRefresh() // a second pull while the first runs is ignored
        fake.refreshGate.complete(Unit)
        runCurrent()

        assertFalse(viewModel.uiState.value.isRefreshing)
        assertEquals(1, fake.refreshCalls)
    }

    @Test
    fun nearMe_withoutAFix_saysSo_andKeepsTheSort() = runTest(mainRule.dispatcher) {
        val viewModel = newViewModel()
        collect(viewModel)
        val messages = mutableListOf<Int>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.messages.collect { messages += it } }
        runCurrent()

        fake.location = null
        viewModel.onNearMeGranted(precise = true)
        advanceUntilIdle()

        assertEquals(listOf(R.string.location_unavailable), messages)
        assertEquals(FeedSort.NEWEST, viewModel.uiState.value.filters.sort)
    }

    @Test
    fun nearMe_sortsByDistance_andShowsDistances() = runTest(mainRule.dispatcher) {
        val here = LatLng(31.2550, 75.7050)
        fake.lost = listOf(
            earbudsCase.copy(latitude = 31.2600, longitude = 75.7050), // ~550 m north
            bottle.copy(latitude = 31.2551, longitude = 75.7050), // ~11 m
            wallet, // no pin, placeholder zone: unknown position, goes last
        )
        fake.location = here
        val viewModel = newViewModel()
        collect(viewModel)

        viewModel.onNearMeGranted(precise = true)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(FeedSort.NEAR_ME, state.filters.sort)
        assertEquals(listOf("bottle", "earbuds", "wallet"), viewModel.ids())
        assertEquals(setOf("bottle", "earbuds"), state.distances.keys)
        // "Near me" is a sort, not a filter: the empty state shouldn't say "no results".
        assertFalse(state.isFiltered)
    }
}

/** A [FeedDataSource] with fixed lists, recording what was searched as "query@TYPE". */
private class FakeFeedDataSource(
    lost: List<Item>,
    found: List<Item>,
    zones: List<CampusZone>,
) : FeedDataSource {
    private val lostFlow = MutableStateFlow(lost)
    private val foundFlow = MutableStateFlow(found)
    private val zonesFlow = MutableStateFlow(zones)

    var lost: List<Item>
        get() = lostFlow.value
        set(value) {
            lostFlow.value = value
        }

    val searchCalls = mutableListOf<String>()
    var failSearch = false
    var feedFailuresLeft = 0
    var location: LatLng? = null
    var refreshCalls = 0
    val refreshGate = CompletableDeferred<Unit>()

    override fun observeFeed(type: ItemType): Flow<List<Item>> = flow {
        if (feedFailuresLeft > 0) {
            feedFailuresLeft--
            throw IOException("Room is broken (test)")
        }
        emitAll(if (type == ItemType.LOST) lostFlow else foundFlow)
    }

    override fun observeZones(): Flow<List<CampusZone>> = zonesFlow

    /** Relevance 1.0 for items whose id appears in the query, 0.1 for the rest. */
    override suspend fun search(query: String, type: ItemType): List<SearchHit> {
        searchCalls += "$query@$type"
        if (failSearch) throw IllegalStateException("Model failed (test)")
        val pool = if (type == ItemType.LOST) lostFlow.value else foundFlow.value
        return pool.map { SearchHit(it.id, if (query.contains(it.id)) 1.0 else 0.1) }
    }

    override suspend fun refresh() {
        refreshCalls++
        refreshGate.await()
    }

    override suspend fun currentLocation(): LatLng? = location
}
