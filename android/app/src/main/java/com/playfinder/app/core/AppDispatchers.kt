package com.playfinder.app.core

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/**
 * Main dispatcher seam for ViewModels. Production uses Dispatchers.Main;
 * JVM unit tests swap in Unconfined so view-model coroutines run without
 * an Android looper or an extra test dependency.
 */
object AppDispatchers {
    var main: CoroutineDispatcher = Dispatchers.Main
}
