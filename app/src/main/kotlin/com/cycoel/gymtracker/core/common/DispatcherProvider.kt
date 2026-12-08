package com.cycoel.gymtracker.core.common

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn

/**
 * Provides CoroutineDispatchers for offloading heavy Flow/domain computations off the Main thread
 * while remaining trivially overridable/bypassable in deterministic JVM unit tests.
 */
interface DispatcherProvider {
    val default: CoroutineDispatcher
    val io: CoroutineDispatcher
}

object DefaultDispatcherProvider : DispatcherProvider {
    override val default: CoroutineDispatcher = Dispatchers.Default
    override val io: CoroutineDispatcher = Dispatchers.IO
}

fun <T> Flow<T>.flowOnIfNotNull(dispatcher: CoroutineDispatcher?): Flow<T> =
    if (dispatcher != null) flowOn(dispatcher) else this
