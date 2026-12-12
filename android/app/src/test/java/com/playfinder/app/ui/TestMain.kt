package com.playfinder.app.ui

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainCoroutineDispatcher
import sun.misc.Unsafe
import kotlin.coroutines.CoroutineContext

/**
 * Installs an Unconfined Dispatchers.Main for JVM unit tests without
 * kotlinx-coroutines-test. The Android Main dispatcher factory ties on
 * load priority and its loader cache is a final field, so the cached
 * dispatcher is swapped through Unsafe.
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
        val field = loaderClass.getDeclaredField("dispatcher")
        val unsafeField = Unsafe::class.java.getDeclaredField("theUnsafe").apply {
            isAccessible = true
        }
        val unsafe = unsafeField.get(null) as Unsafe
        unsafe.putObject(instance, unsafe.objectFieldOffset(field), dispatcher)
    }
}
