package cn.sleepystar.mycalendar.reminder

import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import cn.sleepystar.mycalendar.data.model.CalendarEvent
import cn.sleepystar.mycalendar.util.reminderTrigger
import java.time.LocalDate
import java.time.LocalDateTime

object ClockExporter {
    fun export(context: Context, event: CalendarEvent, occurrence: LocalDate): Result<Unit> = runCatching {
        require(event.reminderMinute != null) { "请先为事件设置提醒时间" }
        val trigger = reminderTrigger(event, occurrence)
        val now = LocalDateTime.now()
        require(trigger > now && trigger <= now.plusHours(24)) { "系统时钟只能导出未来 24 小时内的这一次提醒" }
        context.startActivity(Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, trigger.hour)
            putExtra(AlarmClock.EXTRA_MINUTES, trigger.minute)
            putExtra(AlarmClock.EXTRA_MESSAGE, event.title)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }
}
