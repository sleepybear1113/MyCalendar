package cn.sleepystar.mycalendar

import cn.sleepystar.mycalendar.data.model.*
import cn.sleepystar.mycalendar.ui.viewmodel.EventFormInput
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime

class EventFormValidationTest {
    private val form = EventFormInput("假期", "", "", "2026-05-01", "09:00", "2026-05-05", "10:00", true,
        EventKind.NORMAL, EventRepeatRule.NONE, "1", "", "0", "09:00", true, false, 0)
    @Test fun allDayEndIsInclusiveInFormExclusiveInStorage() {
        val event = form.toEvent(testEvent(), EventChangeScope.ALL)
        assertEquals(LocalDateTime.parse("2026-05-01T00:00"), event.start)
        assertEquals(LocalDateTime.parse("2026-05-06T00:00"), event.end)
    }
    @Test fun malformedReminderIsRejectedInsteadOfSilentlyDisabled() {
        assertTrue(runCatching { form.copy(reminder = "abc").toEvent(testEvent(), EventChangeScope.ALL) }.isFailure)
    }
    @Test fun singleOccurrenceCannotAcquireItsOwnRepeatRule() {
        assertEquals(EventRepeatRule.NONE, form.copy(repeat = EventRepeatRule.DAILY).toEvent(testEvent(), EventChangeScope.THIS_OCCURRENCE).repeatRule)
    }
    @Test fun rejectsInvalidLunarDayAndEndBeforeStart() {
        assertTrue(runCatching { form.copy(repeat = EventRepeatRule.LUNAR_MONTHLY_DAY, repeatDay = "31").toEvent(testEvent(), EventChangeScope.ALL) }.isFailure)
        assertTrue(runCatching { form.copy(endDate = "2026-04-30").toEvent(testEvent(), EventChangeScope.ALL) }.isFailure)
    }

    @Test fun systemRuleRetentionIsExplicitAndNoneCanRemoveIt() {
        val imported = testEvent().copy(systemRRule = "FREQ=MONTHLY;BYMONTHDAY=31")
        assertEquals(imported.systemRRule, form.copy(preserveSystemRule = true).toEvent(imported, EventChangeScope.ALL).systemRRule)
        assertNull(form.copy(preserveSystemRule = false).toEvent(imported, EventChangeScope.ALL).systemRRule)
    }
}
