package com.playfinder.app.ui

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.InternalCoroutinesApi
import kotlinx.coroutines.MainCoroutineDispatcher
import kotlinx.coroutines.internal.MainDispatcherFactory
import kotlin.coroutines.CoroutineContext

/**
 * Lets viewModelScope run on the JVM without kotlinx-coroutines-test:
 * Dispatchers.Main resolves to Unconfined in unit tests via the
 * META-INF/services registration in src/test/resources.
 */
@OptIn(InternalCoroutinesApi::class)
class TestMainDispatcherFactory : MainDispatcherFactory {
    override val loadPriority: Int = Int.MAX_VALUE

    override fun createDispatcher(allFactories: List<MainDispatcherFactory>): MainCoroutineDispatcher =
        object : MainCoroutineDispatcher() {
            override val immediate: MainCoroutineDispatcher get() = this
            override fun dispatch(context: CoroutineContext, block: Runnable) {
                Dispatchers.Unconfined.dispatch(context, block)
            }
        }
}
