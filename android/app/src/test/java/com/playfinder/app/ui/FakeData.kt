package com.playfinder.app.ui

import android.content.ContextWrapper
import com.playfinder.app.data.local.BaselineStore
import com.playfinder.app.data.local.dao.ActivityDao
import com.playfinder.app.data.local.dao.ReleaseEventDao
import com.playfinder.app.data.local.dao.SlotDao
import com.playfinder.app.data.local.entity.ActivityEntity
import com.playfinder.app.data.local.entity.ReleaseEventEntity
import com.playfinder.app.data.local.entity.SlotEntity
import com.playfinder.app.data.remote.LcsdApi
import com.playfinder.app.data.remote.dto.LcsdActivity
import com.playfinder.app.data.remote.dto.LcsdRecord
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import retrofit2.Response
import java.io.IOException

/** In-memory fakes so ViewModels can be unit tested without Room or network. */

class FakeSlotDao(initial: List<SlotEntity> = emptyList()) : SlotDao {
    val rows = MutableStateFlow(initial)
    var failClear = false

    override suspend fun insertAll(slots: List<SlotEntity>) {
        rows.value = rows.value + slots
    }

    override fun observeBySport(sport: String): Flow<List<SlotEntity>> =
        rows.map { list -> list.filter { it.sport == sport } }

    override suspend fun getBySport(sport: String): List<SlotEntity> =
        rows.value.filter { it.sport == sport }

    override suspend fun getByKey(
        sport: String, venue: String, facility: String,
        location: String, date: String, startTime: String
    ): SlotEntity? = rows.value.firstOrNull {
        it.sport == sport && it.venue == venue && it.facility == facility &&
            it.location == location && it.date == date && it.startTime == startTime
    }

    override suspend fun deleteBySport(sport: String) {
        rows.value = rows.value.filterNot { it.sport == sport }
    }

    override suspend fun clearAll(): Int {
        if (failClear) throw IOException("clear failed")
        val n = rows.value.size
        rows.value = emptyList()
        return n
    }

    override suspend fun deleteStale(cutoff: Long): Int = 0

    override fun observeCount(): Flow<Int> = rows.map { it.size }
}

class FakeActivityDao(initial: List<ActivityEntity> = emptyList()) : ActivityDao {
    val rows = MutableStateFlow(initial)

    override suspend fun insertAll(activities: List<ActivityEntity>) {
        rows.value = rows.value + activities
    }

    override fun observe(
        district: String, type: String, from: String, to: String
    ): Flow<List<ActivityEntity>> = rows.map { list ->
        list.filter {
            (district.isEmpty() || it.district == district) &&
                (type.isEmpty() || it.type == type) &&
                it.startDate <= to && (it.endDate.isEmpty() || it.endDate >= from)
        }
    }

    override fun observeAll(): Flow<List<ActivityEntity>> = rows

    override suspend fun deleteStale(cutoff: Long): Int = 0

    override suspend fun clearAll(): Int {
        val n = rows.value.size
        rows.value = emptyList()
        return n
    }

    override fun observeCount(): Flow<Int> = rows.map { it.size }
}

class FakeReleaseEventDao : ReleaseEventDao {
    override suspend fun insertAll(events: List<ReleaseEventEntity>) = Unit
    override suspend fun pending(limit: Int): List<ReleaseEventEntity> = emptyList()
    override suspend fun deleteByIds(ids: List<String>) = Unit
    override suspend fun deleteOlderThan(cutoff: Long): Int = 0
    override fun observeCount(): Flow<Int> = MutableStateFlow(0)
}

class FakeBaselineStore : BaselineStore(ContextWrapper(null)) {
    private val marked = mutableSetOf<String>()
    override suspend fun hasBaseline(sport: String): Boolean = sport in marked
    override suspend fun markBaseline(sport: String) {
        marked += sport
    }
}

/** API whose behaviour tests can flip between failure and success. */
class FakeLcsdApi : LcsdApi {
    var failWith: Exception? = null
    var records: List<LcsdRecord> = emptyList()
    var activities: List<LcsdActivity> = emptyList()
    var datasetCalls = 0
    var activityCalls = 0

    override suspend fun getDataset(name: String): Response<List<LcsdRecord>> {
        datasetCalls++
        failWith?.let { throw it }
        return Response.success(records)
    }

    override suspend fun getActivities(): Response<List<LcsdActivity>> {
        activityCalls++
        failWith?.let { throw it }
        return Response.success(activities)
    }
}

fun slot(
    venue: String = "香港公園體育館",
    district: String = "中西區",
    date: String = "2026-12-13",
    startTime: String = "19:00",
    available: Int = 2,
    sport: String = "badminton"
) = SlotEntity(
    sport = sport, venue = venue, district = district, facility = "羽毛球場",
    location = "主場", date = date, startTime = startTime, endTime = "20:00",
    available = available, lat = 22.27, lon = 114.16
)

fun record(
    venue: String = "香港公園體育館",
    district: String = "中西區",
    date: String = "2026-12-13",
    startTime: String = "19:00",
    available: String = "2"
) = LcsdRecord(
    venueNameTc = venue, districtNameTc = district, facilityNameTc = "羽毛球場",
    locationNameTc = "主場", date = date, startTime = startTime,
    endTime = "20:00", available = available, lat = "22.27", lon = "114.16"
)

fun activity(
    id: String,
    name: String = "羽毛球訓練班",
    type: String = "訓練班",
    district: String = "中西區",
    startDate: String,
    endDate: String = startDate,
    venue: String = "香港公園體育館"
) = ActivityEntity(
    id = id, name = name, type = type, district = district,
    startDate = startDate, endDate = endDate, day = "六",
    startTime = "10:00", endTime = "12:00", venue = venue,
    targetGroup = "成人", fee = 100.0, quota = 20, placesLeft = 5,
    enrolMethod = "網上", enrolStartDate = startDate, enrolEndDate = endDate,
    url = ""
)

fun lcsdActivity(
    id: String,
    name: String = "羽毛球訓練班",
    type: String = "訓練班",
    district: String = "中西區",
    startDate: String,
    venue: String = "香港公園體育館"
) = LcsdActivity(
    activityNo = id, nameTc = name, typeTc = type, districtTc = district,
    startDate = startDate, endDate = startDate, dayTc = "六",
    startTime = "10:00", endTime = "12:00", venueTc = venue
)
