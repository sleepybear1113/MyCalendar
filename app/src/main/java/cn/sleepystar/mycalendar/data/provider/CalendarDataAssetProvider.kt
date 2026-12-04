package cn.sleepystar.mycalendar.data.provider

import android.content.Context
import cn.sleepystar.mycalendar.data.local.HolidayInfoEntity
import cn.sleepystar.mycalendar.data.model.FestivalDto
import cn.sleepystar.mycalendar.data.model.HolidayDayDto
import cn.sleepystar.mycalendar.data.model.HolidayDto
import cn.sleepystar.mycalendar.data.model.HolidayExtraDto
import cn.sleepystar.mycalendar.data.model.HolidayRangeDto
import cn.sleepystar.mycalendar.data.model.HolidayType
import cn.sleepystar.mycalendar.data.model.LunarDto
import cn.sleepystar.mycalendar.data.model.RangeDto
import cn.sleepystar.mycalendar.data.model.SolarTermDto
import cn.sleepystar.mycalendar.data.repository.toEntity
import cn.sleepystar.mycalendar.util.monthLabel
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

class CalendarDataAssetProvider(private val context: Context) {
    fun loadSampleHolidayRange(assetName: String = DEFAULT_ASSET_NAME): HolidayRangeDto? {
        val rawJson = runCatching {
            context.assets.open(assetName).bufferedReader().use { it.readText() }
        }.getOrNull() ?: return null
        return runCatching { parseHolidayRange(rawJson) }.getOrNull()
    }

    fun loadSampleHolidayEntities(assetName: String = DEFAULT_ASSET_NAME): List<HolidayInfoEntity> {
        return loadSampleHolidayRange(assetName)
            ?.days
            ?.map { it.toEntity() }
            .orEmpty()
    }

    internal fun parseHolidayRange(rawJson: String): HolidayRangeDto {
        val root = JSONObject(rawJson)
        val rangeObject = root.getJSONObject("range")
        return HolidayRangeDto(
            version = root.optString("version"),
            generatedAt = root.optString("generatedAt"),
            range = RangeDto(
                startDate = rangeObject.optString("startDate"),
                endDate = rangeObject.optString("endDate"),
            ),
            days = root.optJSONArray("days").toHolidayDays(),
            displayPriority = root.optJSONArray("displayPriority").toStringList(),
            notes = root.optJSONArray("notes").toStringList(),
        )
    }

    private fun JSONArray?.toHolidayDays(): List<HolidayDayDto> {
        if (this == null) return emptyList()
        return List(length()) { index ->
            getJSONObject(index).toHolidayDayDto()
        }
    }

    private fun JSONObject.toHolidayDayDto(): HolidayDayDto {
        val lunarObject = getJSONObject("lunar")
        val holidayObject = getJSONObject("holiday")
        val extraObject = getJSONObject("extra")
        val solarTermObject = optJSONObject("solarTerm")
        return HolidayDayDto(
            date = optString("date"),
            lunar = LunarDto(
                yearLabel = lunarObject.optString("yearLabel"),
                monthLabel = lunarObject.optString("monthLabel"),
                dayLabel = lunarObject.optString("dayLabel"),
                displayText = lunarObject.optString("displayText"),
            ),
            solarTerm = solarTermObject?.let {
                SolarTermDto(
                    name = it.optString("name"),
                    priority = it.optInt("priority", 0),
                )
            },
            festivals = optJSONArray("festivals").toFestivals(),
            holiday = HolidayDto(
                type = holidayObject.optString("type"),
                label = holidayObject.optString("label").takeIf { it.isNotBlank() && it != "null" },
                name = holidayObject.optString("name").takeIf { it.isNotBlank() && it != "null" },
                isOffDay = holidayObject.optBoolean("isOffDay"),
            ),
            extra = HolidayExtraDto(
                workdayOverride = extraObject.optBoolean("workdayOverride"),
                source = extraObject.optString("source"),
            ),
        )
    }

    private fun JSONArray?.toFestivals(): List<FestivalDto> {
        if (this == null) return emptyList()
        return List(length()) { index ->
            val item = getJSONObject(index)
            FestivalDto(
                name = item.optString("name"),
                type = item.optString("type"),
                priority = item.optInt("priority", 0),
            )
        }
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return List(length()) { index -> optString(index) }
    }

    private fun HolidayDayDto.toEntity(): HolidayInfoEntity {
        // 传统节日与公历节日分开选取主显示值，UI 按「放假/调休 > 传统节日 > 公历节日 > 节气 > 农历」优先级展示
        val traditionalFestival = festivals
            .filter { it.type.contains("traditional", ignoreCase = true) }
            .sortedBy(FestivalDto::priority)
            .firstOrNull()?.name
        val gregorianFestival = festivals
            .filterNot { it.type.contains("traditional", ignoreCase = true) }
            .sortedBy(FestivalDto::priority)
            .firstOrNull()?.name
        val primaryFestival = traditionalFestival ?: gregorianFestival
        val holidayType = when (holiday.type.lowercase()) {
            "holiday" -> HolidayType.HOLIDAY.name
            "workday" -> HolidayType.WORKDAY.name
            else -> HolidayType.NONE.name
        }
        return HolidayInfoEntity(
            dateIso = date,
            lunarText = lunar.displayText,
            festivalText = primaryFestival,
            traditionalFestivalText = traditionalFestival,
            gregorianFestivalText = gregorianFestival,
            solarTermText = solarTerm?.name,
            holidayType = holidayType,
            holidayLabel = holiday.label,
            holidayName = holiday.name,
            workdayOverride = extra.workdayOverride,
            source = extra.source.ifBlank { "asset-sample" },
        )
    }

    companion object {
        const val DEFAULT_ASSET_NAME = "calendar_data_sample.json"
    }
}
