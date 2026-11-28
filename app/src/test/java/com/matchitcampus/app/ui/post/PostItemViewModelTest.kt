package com.matchitcampus.app.ui.post

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import com.matchitcampus.app.R
import com.matchitcampus.app.domain.model.CampusZone
import com.matchitcampus.app.domain.model.Category
import com.matchitcampus.app.domain.model.Item
import com.matchitcampus.app.domain.model.ItemStatus
import com.matchitcampus.app.domain.model.ItemType
import com.matchitcampus.app.location.LatLng
import com.matchitcampus.app.ui.MainDispatcherRule
import com.matchitcampus.app.ui.TestItems
import com.matchitcampus.app.ui.util.Formatters
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

/**
 * [PostItemViewModel] with a fake [PostItemDataSource]: validation, what reaches the repository,
 * and the draft surviving process death through [SavedStateHandle].
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PostItemViewModelTest {

    @get:Rule
    val mainRule = MainDispatcherRule()

    private val today = Formatters.eventDateMillis(LocalDate.of(2026, 11, 24))
    private val yesterday = Formatters.eventDateMillis(LocalDate.of(2026, 11, 23))
    private val tomorrow = Formatters.eventDateMillis(LocalDate.of(2026, 11, 25))

    private val fake = FakePostItemDataSource()

    private fun newViewModel(handle: SavedStateHandle = SavedStateHandle()) =
        PostItemViewModel(fake, handle, todayEventDate = { today }, clock = { 1_000L })

    /** `uiState` uses `WhileSubscribed`, so something must collect it, as the screen would. */
    private fun TestScope.collect(viewModel: PostItemViewModel): MutableList<PostItemEvent> {
        val events = mutableListOf<PostItemEvent>()
        backgroundScope.launch { viewModel.uiState.collect {} }
        // Unconfined: the collector takes each event the moment it is emitted. On the standard test
        // dispatcher it would wait in the queue, and advanceUntilIdle() never runs background work alone.
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.events.collect { events += it } }
        runCurrent()
        return events
    }

    /** Fills every required field of a LOST post. */
    private fun PostItemViewModel.fillValidLost() {
        onAction(PostItemAction.TitleChanged("  Black JBL earbuds case "))
        onAction(PostItemAction.DescriptionChanged("Small black case, scratch on the lid"))
        onAction(PostItemAction.CategoryChanged(Category.ELECTRONICS))
        onAction(PostItemAction.ZoneChanged("block_34"))
    }

    @Test
    fun emptyForm_cannotBeSubmitted_butShowsNoErrorsYet() = runTest(mainRule.dispatcher) {
        val viewModel = newViewModel()
        collect(viewModel)

        val state = viewModel.uiState.value
        assertFalse(state.canSubmit)
        assertEquals(listOf(PostField.TITLE, PostField.DESCRIPTION, PostField.CATEGORY, PostField.ZONE), state.missingFields)
        // Nothing touched yet, so the form isn't covered in red on arrival.
        assertEquals(emptyMap<PostField, FieldError>(), state.visibleErrors)
        assertEquals(today, viewModel.form.value.eventDate)
    }

    @Test
    fun errorsAppear_onlyForTouchedFields() = runTest(mainRule.dispatcher) {
        val viewModel = newViewModel()
        collect(viewModel)

        viewModel.onAction(PostItemAction.TitleChanged("ab"))
        runCurrent()

        assertEquals(mapOf(PostField.TITLE to FieldError.TOO_SHORT), viewModel.uiState.value.visibleErrors)
    }

    @Test
    fun found_needsAVerificationQuestion_lostDoesNot() = runTest(mainRule.dispatcher) {
        val viewModel = newViewModel()
        collect(viewModel)
        viewModel.fillValidLost()
        runCurrent()
        assertTrue(viewModel.uiState.value.canSubmit)

        viewModel.onAction(PostItemAction.TypeChanged(ItemType.FOUND))
        runCurrent()
        assertEquals(listOf(PostField.QUESTION), viewModel.uiState.value.missingFields)
        assertFalse(viewModel.uiState.value.canSubmit)

        viewModel.onAction(PostItemAction.QuestionChanged("What sticker is on it?"))
        runCurrent()
        assertTrue(viewModel.uiState.value.canSubmit)
    }

    @Test
    fun futureDate_isRejected() = runTest(mainRule.dispatcher) {
        val viewModel = newViewModel()
        collect(viewModel)
        viewModel.fillValidLost()

        viewModel.onAction(PostItemAction.DateChanged(tomorrow))
        runCurrent()

        assertEquals(mapOf(PostField.DATE to FieldError.IN_FUTURE), viewModel.uiState.value.visibleErrors)
        assertFalse(viewModel.uiState.value.canSubmit)
    }

    @Test
    fun submittingAnInvalidForm_showsEveryError_andSavesNothing() = runTest(mainRule.dispatcher) {
        val viewModel = newViewModel()
        collect(viewModel)

        viewModel.onAction(PostItemAction.Submit)
        advanceUntilIdle()

        assertEquals(
            setOf(PostField.TITLE, PostField.DESCRIPTION, PostField.CATEGORY, PostField.ZONE),
            viewModel.uiState.value.visibleErrors.keys,
        )
        assertTrue(fake.saved.isEmpty())
    }

    @Test
    fun validLostPost_isSavedTrimmed_andOpensTheNewItem() = runTest(mainRule.dispatcher) {
        val viewModel = newViewModel()
        val events = collect(viewModel)
        viewModel.fillValidLost()
        viewModel.onAction(PostItemAction.ColorChanged(" black "))
        viewModel.onAction(PostItemAction.DateChanged(yesterday))

        viewModel.onAction(PostItemAction.Submit)
        advanceUntilIdle()

        val item = fake.saved.single()
        assertEquals(ItemType.LOST, item.type)
        assertEquals("Black JBL earbuds case", item.title)
        assertEquals(Category.ELECTRONICS, item.category)
        assertEquals("black", item.color)
        assertEquals(yesterday, item.eventDate)
        assertEquals("block_34", item.zoneId)
        assertEquals(ItemStatus.OPEN, item.status)
        assertEquals("riya-uid", item.ownerId)
        assertEquals("Riya", item.ownerName)
        assertNull("LOST items have no verification question", item.verificationQuestion)
        assertEquals(listOf(PostItemEvent.Saved(item.id, wasEdit = false)), events)
    }

    @Test
    fun questionTypedThenSwitchedToLost_isNotSaved() = runTest(mainRule.dispatcher) {
        val viewModel = newViewModel()
        collect(viewModel)
        viewModel.fillValidLost()
        viewModel.onAction(PostItemAction.TypeChanged(ItemType.FOUND))
        viewModel.onAction(PostItemAction.QuestionChanged("What sticker is on it?"))
        viewModel.onAction(PostItemAction.TypeChanged(ItemType.LOST))

        viewModel.onAction(PostItemAction.Submit)
        advanceUntilIdle()

        assertNull(fake.saved.single().verificationQuestion)
    }

    @Test
    fun signedOut_showsAMessage_andSavesNothing() = runTest(mainRule.dispatcher) {
        fake.author = null
        val viewModel = newViewModel()
        val events = collect(viewModel)
        viewModel.fillValidLost()

        viewModel.onAction(PostItemAction.Submit)
        advanceUntilIdle()

        assertTrue(fake.saved.isEmpty())
        assertEquals(listOf(PostItemEvent.Message(R.string.post_error_signed_out)), events)
    }

    @Test
    fun draft_survivesProcessDeath() = runTest(mainRule.dispatcher) {
        val handle = SavedStateHandle()
        val first = newViewModel(handle)
        collect(first)
        first.onAction(PostItemAction.TypeChanged(ItemType.FOUND))
        first.onAction(PostItemAction.TitleChanged("Steel flask"))
        first.onAction(PostItemAction.DescriptionChanged("Silver, dented"))
        first.onAction(PostItemAction.CategoryChanged(Category.WATER_BOTTLES))
        first.onAction(PostItemAction.ColorChanged("silver"))
        first.onAction(PostItemAction.DateChanged(yesterday))
        first.onAction(PostItemAction.ZoneChanged("library"))
        first.onAction(PostItemAction.QuestionChanged("What brand is it?"))
        runCurrent()

        // Process death: the ViewModel is gone, Android restores only the saved values.
        // A fresh SavedStateHandle built from them is what the new ViewModel receives.
        val restored = SavedStateHandle(handle.keys().associateWith { handle.get<Any?>(it) })
        val second = newViewModel(restored)
        collect(second)

        assertEquals(first.form.value, second.form.value)
        assertTrue(second.uiState.value.canSubmit)
    }

    @Test
    fun restoredDraft_keepsTouchedFields() = runTest(mainRule.dispatcher) {
        val handle = SavedStateHandle()
        val first = newViewModel(handle)
        collect(first)
        first.onAction(PostItemAction.TitleChanged("ab"))
        runCurrent()

        val second = newViewModel(SavedStateHandle(handle.keys().associateWith { handle.get<Any?>(it) }))
        collect(second)

        // The error the user saw before is still shown after the restore.
        assertEquals(mapOf(PostField.TITLE to FieldError.TOO_SHORT), second.uiState.value.visibleErrors)
    }

    @Test
    fun restoredDraft_keepsTheNewItemsId() = runTest(mainRule.dispatcher) {
        val handle = SavedStateHandle()
        val first = newViewModel(handle)
        collect(first)
        first.fillValidLost()
        first.onAction(PostItemAction.Submit)
        advanceUntilIdle()

        val second = newViewModel(SavedStateHandle(handle.keys().associateWith { handle.get<Any?>(it) }))
        collect(second)
        second.onAction(PostItemAction.Submit)
        advanceUntilIdle()

        // The id is chosen once and saved, so posting again after a restore updates the same
        // item instead of creating a duplicate.
        assertEquals(2, fake.saved.size)
        assertEquals(fake.saved[0].id, fake.saved[1].id)
    }

    @Test
    fun editing_loadsTheItemOnce_andCannotChangeItsType() = runTest(mainRule.dispatcher) {
        val existing = TestItems.item("abc", type = ItemType.FOUND, category = Category.KEYS, eventDate = yesterday)
            .copy(
                description = "Bunch of 3 keys",
                zoneId = "library",
                verificationQuestion = "What is on the key ring?",
                ownerId = "riya-uid",
                color = "silver",
            )
        fake.items["abc"] = existing
        val handle = SavedStateHandle(mapOf(PostItemViewModel.KEY_EDIT_ITEM_ID to "abc"))
        val viewModel = newViewModel(handle)
        val events = collect(viewModel)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.isEditing)
        assertEquals("Item abc", viewModel.form.value.title)
        assertEquals("silver", viewModel.form.value.color)
        assertEquals("What is on the key ring?", viewModel.form.value.verificationQuestion)

        viewModel.onAction(PostItemAction.TypeChanged(ItemType.LOST)) // ignored while editing
        viewModel.onAction(PostItemAction.TitleChanged("Keys on a red ring"))
        viewModel.onAction(PostItemAction.Submit)
        advanceUntilIdle()

        val saved = fake.saved.single()
        assertEquals("abc", saved.id)
        assertEquals(ItemType.FOUND, saved.type)
        assertEquals("Keys on a red ring", saved.title)
        assertEquals(existing.createdAt, saved.createdAt)
        assertEquals(listOf(PostItemEvent.Saved("abc", wasEdit = true)), events)
        assertEquals("The item is loaded once, then once more to save", 2, fake.loadCalls)
    }

    @Test
    fun useMyLocation_storesThePin_andTheAddress() = runTest(mainRule.dispatcher) {
        fake.location = LatLng(31.2560, 75.7040)
        fake.address = "Block 34, LPU"
        val viewModel = newViewModel()
        val events = collect(viewModel)
        viewModel.onAction(PostItemAction.ZoneChanged("block_34"))

        viewModel.onAction(PostItemAction.UseMyLocation(precise = false))
        advanceUntilIdle()

        val form = viewModel.form.value
        assertEquals(31.2560, form.latitude!!, 0.0)
        assertEquals(75.7040, form.longitude!!, 0.0)
        assertEquals("Block 34, LPU", form.addressLine)
        // All zones are placeholders, so nothing is suggested and the chosen zone is kept.
        assertEquals("block_34", form.zoneId)
        assertEquals(listOf(PostItemEvent.Message(R.string.location_approximate)), events)
        assertFalse(viewModel.uiState.value.isLocating)
    }

    @Test
    fun useMyLocation_withoutAFix_saysSo() = runTest(mainRule.dispatcher) {
        fake.location = null
        val viewModel = newViewModel()
        val events = collect(viewModel)

        viewModel.onAction(PostItemAction.UseMyLocation(precise = true))
        advanceUntilIdle()

        assertFalse(viewModel.form.value.hasPin)
        assertEquals(listOf(PostItemEvent.Message(R.string.location_unavailable)), events)
    }
}

/** A [PostItemDataSource] that keeps items in a map and records saves. */
private class FakePostItemDataSource : PostItemDataSource {
    val items = mutableMapOf<String, Item>()
    val saved = mutableListOf<Item>()
    var loadCalls = 0
    var author: Author? = Author(uid = "riya-uid", name = "Riya")
    var location: LatLng? = null
    var address: String? = null
    private val zones = MutableStateFlow<List<CampusZone>>(
        listOf(TestItems.zone("block_34"), TestItems.zone("library")),
    )

    override suspend fun loadItem(id: String): Item? {
        loadCalls++
        return items[id]
    }

    override fun observeZones(): Flow<List<CampusZone>> = zones
    override suspend fun currentAuthor(): Author? = author
    override suspend fun createPhotoDraft(uri: Uri): String = "draft.jpg"
    override fun discardPhotoDraft(path: String) = Unit
    override suspend fun commitPhotoDraft(draftPath: String, itemId: String): String = "$itemId.jpg"
    override suspend fun removePhoto(itemId: String) = Unit

    override suspend fun saveItem(item: Item, uploadPhoto: Boolean) {
        saved += item
        items[item.id] = item
    }

    override suspend fun currentLocation(): LatLng? = location
    override suspend fun addressLine(position: LatLng): String? = address
}
