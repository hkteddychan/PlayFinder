package com.playfinder.app.ui

import com.playfinder.app.data.ActivityRepository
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
import java.time.LocalDate

class ActivitiesViewModelTest {

    @Before
    fun setUp() {
        AppDispatchers.main = Dispatchers.Unconfined
    }

    private val today: LocalDate = LocalDate.now()

    private fun viewModel(api: FakeLcsdApi, dao: FakeActivityDao = FakeActivityDao()) =
        ActivitiesViewModel(ActivityRepository(api, dao))

    @Test
    fun `empty state when no activities cached`() = runBlocking {
        val api = FakeLcsdApi().apply { activities = emptyList() }
        val vm = viewModel(api)
        delay(50)
        val job = launch { vm.visible.collect {} }
        delay(50)
        assertTrue(vm.visible.value.isEmpty())
        assertFalse(vm.loading.value)
        assertNotNull(vm.error.value)
        job.cancel()
    }

    @Test
    fun `error then retry then success`() = runBlocking {
        val api = FakeLcsdApi().apply {
            failWith = IOException("offline")
            activities = listOf(
                lcsdActivity("A1", startDate = today.plusDays(1).toString()),
                lcsdActivity("A2", district = "東區", startDate = today.plusDays(2).toString())
            )
        }
        val vm = viewModel(api)
        delay(50)
        assertNotNull(vm.error.value)
        assertNull(vm.lastSync.value)

        api.failWith = null
        vm.refresh()
        delay(50)
        assertNull(vm.error.value)
        assertNotNull(vm.lastSync.value)
        val job = launch { vm.visible.collect {} }
        delay(50)
        assertEquals(2, vm.visible.value.size)
        job.cancel()
    }

    @Test
    fun `multi condition filter district type range search is consistent`() = runBlocking {
        val dao = FakeActivityDao(
            listOf(
                activity("A1", name = "羽毛球訓練班", type = "訓練班", district = "中西區",
                    startDate = today.plusDays(1).toString()),
                activity("A2", name = "羽毛球比賽", type = "比賽", district = "中西區",
                    startDate = today.plusDays(1).toString()),
                activity("A3", name = "羽毛球訓練班", type = "訓練班", district = "東區",
                    startDate = today.plusDays(1).toString()),
                activity("A4", name = "羽毛球訓練班", type = "訓練班", district = "中西區",
                    startDate = today.plusDays(20).toString()),
                activity("A5", name = "籃球訓練班", type = "訓練班", district = "中西區",
                    startDate = today.plusDays(1).toString(), venue = "中山紀念公園體育館")
            )
        )
        val api = FakeLcsdApi().apply {
            activities = listOf(lcsdActivity("seed", startDate = today.plusDays(1).toString()))
        }
        val vm = viewModel(api, dao)
        delay(50)
        // Restore the seeded rows the init refresh replaced.
        dao.rows.value = listOf(
            activity("A1", name = "羽毛球訓練班", type = "訓練班", district = "中西區",
                startDate = today.plusDays(1).toString()),
            activity("A2", name = "羽毛球比賽", type = "比賽", district = "中西區",
                startDate = today.plusDays(1).toString()),
            activity("A3", name = "羽毛球訓練班", type = "訓練班", district = "東區",
                startDate = today.plusDays(1).toString()),
            activity("A4", name = "羽毛球訓練班", type = "訓練班", district = "中西區",
                startDate = today.plusDays(20).toString()),
            activity("A5", name = "籃球訓練班", type = "訓練班", district = "中西區",
                startDate = today.plusDays(1).toString(), venue = "中山紀念公園體育館")
        )
        val job = launch { vm.visible.collect {} }
        delay(50)

        vm.setDistrict("中西區")
        vm.setType("訓練班")
        vm.setRange(ActivityRange.WEEK)
        vm.setSearch("羽毛球")
        delay(500) // search debounce is 300 ms
        assertEquals(listOf("A1"), vm.visible.value.map { it.id })

        vm.clearFilters()
        delay(500)
        assertEquals(5, vm.visible.value.size)
        job.cancel()
    }
}
