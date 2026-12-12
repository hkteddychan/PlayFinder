package com.playfinder.app.ui

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainCoroutineDispatcher
import kotlin.coroutines.CoroutineContext

/**
 * Installs an Unconfined Dispatchers.Main for JVM unit tests without
 * kotlinx-coroutines-test. The Android Main dispatcher factory ties on
 * load priority and its loader cache is a final field, so the cached
 * dispatcher is swapped through Unsafe (reached reflectively because
 * the Android bootclasspath hides sun.misc at compile time).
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

        val unsafeClass = Class.forName("sun.misc.Unsafe")
        val unsafe = unsafeClass.getDeclaredField("theUnsafe").apply {
            isAccessible = true
        }.get(null)
        val offset = unsafeClass
            .getMethod("objectFieldOffset", java.lang.reflect.Field::class.java)
            .invoke(unsafe, field) as Long
        unsafeClass
            .getMethod("putObject", Any::class.java, Long::class.javaPrimitiveType, Any::class.java)
            .invoke(unsafe, instance, offset, dispatcher)
    }
}
