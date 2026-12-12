package com.playfinder.app.ui

import com.playfinder.app.core.AppDispatchers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

class SettingsViewModelTest {

    @Before
    fun setUp() {
        AppDispatchers.main = Dispatchers.Unconfined
    }

    @Test
    fun `counts reflect cache and clear cache empties both`() = runBlocking {
        val slotDao = FakeSlotDao(listOf(slot(), slot(venue = "中山紀念公園體育館")))
        val activityDao = FakeActivityDao(
            listOf(activity("A1", startDate = LocalDate.now().plusDays(1).toString()))
        )
        val vm = SettingsViewModel(slotDao, activityDao)
        val job = launch { vm.slotCount.collect {} }
        val job2 = launch { vm.activityCount.collect {} }
        delay(50)
        assertEquals(2, vm.slotCount.value)
        assertEquals(1, vm.activityCount.value)

        var result: Boolean? = null
        vm.clearCache { result = it }
        delay(50)
        assertEquals(true, result)
        assertFalse(vm.clearing.value)
        assertEquals(0, vm.slotCount.value)
        assertEquals(0, vm.activityCount.value)
        job.cancel()
        job2.cancel()
    }

    @Test
    fun `clear cache failure reports false and resets clearing`() = runBlocking {
        val slotDao = FakeSlotDao(listOf(slot())).apply { failClear = true }
        val vm = SettingsViewModel(slotDao, FakeActivityDao())
        var result: Boolean? = null
        vm.clearCache { result = it }
        delay(50)
        assertEquals(false, result)
        assertFalse(vm.clearing.value)
        assertTrue(slotDao.rows.value.isNotEmpty())
    }

    @Test
    fun `empty cache counts are zero`() = runBlocking {
        val vm = SettingsViewModel(FakeSlotDao(), FakeActivityDao())
        val job = launch { vm.slotCount.collect {} }
        delay(50)
        assertEquals(0, vm.slotCount.value)
        assertEquals(0, vm.activityCount.value)
        job.cancel()
    }
}
