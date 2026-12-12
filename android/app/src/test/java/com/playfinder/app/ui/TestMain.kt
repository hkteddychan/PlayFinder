package com.playfinder.app.ui

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainCoroutineDispatcher
import kotlin.coroutines.CoroutineContext

/**
 * Installs an Unconfined Dispatchers.Main for JVM unit tests without
 * kotlinx-coroutines-test. The Android Main dispatcher factory ties on
 * load priority, so the loader's cached dispatcher is swapped directly.
 */
object TestMain {
    private val dispatcher = object : MainCoroutineDispatcher() {
        override val immediate: MainCoroutineDispatcher get() = this
        override fun dispatch(context: CoroutineContext, block: Runnable) {
            Dispatchers.Unconfined.dispatch(context, block)
        }
    }

    fun install() {
        val loaderClass = Class.forName("kotlinx.coroutines.internal.MainDispatcherLoader")
        val instance = loaderClass.getDeclaredField("INSTANCE").apply {
            isAccessible = true
        }.get(null)
        loaderClass.getDeclaredField("dispatcher").apply {
            isAccessible = true
        }.set(instance, dispatcher)
    }
}
