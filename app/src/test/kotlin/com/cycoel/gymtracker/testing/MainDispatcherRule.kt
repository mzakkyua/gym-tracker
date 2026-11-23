package com.cycoel.gymtracker.testing

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.rules.TestWatcher
import org.junit.runner.Description

@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(
    val dispatcher: TestDispatcher = UnconfinedTestDispatcher(),
) : TestWatcher() {

    override fun starting(description: Description) {
        Dispatchers.setMain(dispatcher)
    }

    override fun finished(description: Description) {
        Dispatchers.resetMain()
    }
}

/**
 * Awaits real asynchronous emissions from Room/DataStore-backed StateFlows using wall-clock timeout
 * (since Room invalidation tracker & DataStore IO execute outside TestCoroutineScheduler).
 */
suspend fun <T> StateFlow<T>.awaitState(
    timeoutMs: Long = 5_000L,
    predicate: (T) -> Boolean,
): T = withContext(Dispatchers.Default.limitedParallelism(1)) {
    withTimeout(timeoutMs) {
        first(predicate)
    }
}

