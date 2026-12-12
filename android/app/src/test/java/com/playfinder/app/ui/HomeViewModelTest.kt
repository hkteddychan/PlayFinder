package com.playfinder.app.ui

import com.playfinder.app.core.SlotFilter
import com.playfinder.app.data.PlayFinderRepository
import com.playfinder.app.core.AppDispatchers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

class HomeViewModelTest {

    @Before
    fun setUp() {
        AppDispatchers.main = Dispatchers.Unconfined
    }

    private fun viewModel(api: FakeLcsdApi, dao: FakeSlotDao = FakeSlotDao()): HomeViewModel {
        val repo = PlayFinderRepository(api, dao, FakeReleaseEventDao(), FakeBaselineStore())
        return HomeViewModel(repo)
    }

    @Test
    fun `empty cache and empty dataset stay empty with error surfaced`() = runBlocking {
        val api = FakeLcsdApi().apply { records = emptyList() }
        val vm = viewModel(api)
        delay(50)
        assertTrue(vm.all.value.isEmpty())
        assertFalse(vm.loading.value)
        // An empty upstream dataset is an anomaly, reported not hidden.
        assertNotNull(vm.error.value)
        val job = launch { vm.visible.collect {} }
        delay(50)
        assertTrue(vm.visible.value.isEmpty())
        job.cancel()
    }

    @Test
    fun `error then retry then success`() = runBlocking {
        val api = FakeLcsdApi().apply {
            failWith = IOException("offline")
            records = listOf(record(), record(venue = "中山紀念公園體育館", district = "東區"))
        }
        val vm = viewModel(api)
        delay(50)
        assertNotNull("first refresh must surface error", vm.error.value)
        assertFalse(vm.loading.value)
        assertTrue(vm.all.value.isEmpty())
        assertNull(vm.lastSync.value)

        api.failWith = null
        vm.refresh()
        delay(50)
        assertNull(vm.error.value)
        assertFalse(vm.loading.value)
        assertNotNull(vm.lastSync.value)
        assertEquals(2, vm.all.value.size)
        assertEquals(2, api.datasetCalls)
    }

    @Test
    fun `multi condition filter district date time availability is consistent`() = runBlocking {
        val api = FakeLcsdApi().apply {
            records = listOf(
                record(venue = "目標場", district = "中西區", date = "2026-12-13", startTime = "19:00", available = "3"),
                record(venue = "錯地區", district = "東區", date = "2026-12-13", startTime = "19:00", available = "3"),
                record(venue = "錯日期", district = "中西區", date = "2026-12-14", startTime = "19:00", available = "3"),
                record(venue = "錯時段", district = "中西區", date = "2026-12-13", startTime = "09:00", available = "3"),
                record(venue = "已滿", district = "中西區", date = "2026-12-13", startTime = "20:00", available = "0")
            )
        }
        val vm = viewModel(api)
        delay(50)
        val job = launch { vm.visible.collect {} }
        delay(50)
        assertEquals(5, vm.visible.value.size)

        vm.setFilter(
            SlotFilter(
                district = "中西區", date = "2026-12-13",
                fromMinute = 18 * 60, toMinute = 22 * 60, onlyAvailable = true
            )
        )
        delay(50)
        assertEquals(listOf("目標場"), vm.visible.value.map { it.venue })

        vm.clearFilters()
        delay(50)
        assertEquals(5, vm.visible.value.size)
        job.cancel()
    }

    @Test
    fun `toggle hour window on and off`() = runBlocking {
        val api = FakeLcsdApi().apply { records = listOf(record(startTime = "19:00")) }
        val vm = viewModel(api)
        delay(50)
        vm.toggleHour(18, 20)
        assertEquals(18 * 60, vm.filter.value.fromMinute)
        assertEquals(20 * 60, vm.filter.value.toMinute)
        vm.toggleHour(18, 20)
        assertEquals(0, vm.filter.value.fromMinute)
        assertEquals(24 * 60, vm.filter.value.toMinute)
    }
}
