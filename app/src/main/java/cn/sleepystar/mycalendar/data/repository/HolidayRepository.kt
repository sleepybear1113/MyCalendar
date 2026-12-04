package cn.sleepystar.mycalendar.data.repository

import android.content.Context
import cn.sleepystar.mycalendar.data.local.*
import cn.sleepystar.mycalendar.data.model.HolidayInfo
import cn.sleepystar.mycalendar.data.model.HolidayType
import cn.sleepystar.mycalendar.data.provider.HolidayFeedClient
import cn.sleepystar.mycalendar.data.provider.HolidayPreview
import cn.sleepystar.mycalendar.data.provider.LunarTextProvider
import cn.sleepystar.mycalendar.widget.CalendarWidgetProvider
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

class HolidayRepository(private val context: Context, database: AppDatabase) {
    private val dao = database.holidayDao()
    val sources = dao.observeSources()
    val revision = MutableStateFlow(0L)
    suspend fun preview(url: String) = HolidayFeedClient().preview(url)
    suspend fun import(preview: HolidayPreview) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        dao.replaceSource(HolidaySourceEntity(preview.url, preview.format, now, preview.days.size,
            preview.days.first().date.toString(), preview.days.last().date.toString()),
            preview.days.map { HolidayOverrideEntity(preview.url, it.date.toString(), it.name, it.isOffDay, now) })
        revision.value++
        CalendarWidgetProvider.requestUpdate(context)
    }
    suspend fun deleteSource(url: String) = withContext(Dispatchers.IO) {
        dao.deleteSource(url)
        revision.value++
        CalendarWidgetProvider.requestUpdate(context)
    }
    suspend fun getRange(start: LocalDate, end: LocalDate): List<HolidayInfo> = withContext(Dispatchers.Default) {
        if (start > end) return@withContext emptyList()
        val overrides = withContext(Dispatchers.IO) { dao.getOverrides(start.toString(), end.toString()) }.associateBy { it.dateIso }
        generateSequence(start) { if (it < end) it.plusDays(1) else null }.map { date ->
            val details = LunarTextProvider.dateDetails(date)
            val override = overrides[date.toString()]
            HolidayInfo(date = date, lunarText = details.display.text,
                traditionalFestivalText = details.traditionalFestival, gregorianFestivalText = details.gregorianFestival,
                solarTermText = details.solarTerm,
                holidayType = when (override?.isOffDay) { true -> HolidayType.HOLIDAY; false -> HolidayType.WORKDAY; null -> HolidayType.NONE },
                holidayName = override?.name, holidayLabel = override?.let { if (it.isOffDay) "休" else "班" },
                workdayOverride = override?.isOffDay == false, source = override?.sourceUrl ?: "local-calculation")
        }.toList()
    }
}
