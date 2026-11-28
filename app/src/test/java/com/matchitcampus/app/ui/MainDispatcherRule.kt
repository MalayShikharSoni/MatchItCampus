package com.matchitcampus.app.ui

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description

/**
 * Replaces `Dispatchers.Main` with a [StandardTestDispatcher] for one test.
 *
 * `viewModelScope` runs on `Dispatchers.Main`, which doesn't exist on the JVM (there is no
 * Android main looper). With this rule, ViewModel coroutines run on the test's virtual clock:
 * nothing happens until the test calls `advanceTimeBy` / `advanceUntilIdle` / `runCurrent`,
 * so a 300 ms debounce can be checked in microseconds and in a fixed order.
 *
 * Pass [dispatcher] to `runTest(...)` so the test body and the ViewModel share one scheduler.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(
    val dispatcher: TestDispatcher = StandardTestDispatcher(),
) : TestWatcher() {
    override fun starting(description: Description) = Dispatchers.setMain(dispatcher)
    override fun finished(description: Description) = Dispatchers.resetMain()
}
