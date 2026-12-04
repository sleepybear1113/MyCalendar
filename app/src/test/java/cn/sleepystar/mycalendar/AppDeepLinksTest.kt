package cn.sleepystar.mycalendar

import cn.sleepystar.mycalendar.ui.navigation.parseAppDeepLink
import org.junit.Assert.*
import org.junit.Test

class AppDeepLinksTest {
    @Test fun identitiesNeverReplaceDestinations() {
        assertEquals("home", parseAppDeepLink("mycalendar://home#widget/7/root"))
        assertEquals("home?date=2026-10-28", parseAppDeepLink("mycalendar://home?date=2026-10-28#widget/7/date/2026-10-28"))
        assertEquals("event/detail/42?occurrenceDate=2026-10-28", parseAppDeepLink("mycalendar://event/detail/42?occurrenceDate=2026-10-28#widget/7/event/42/2026-10-28"))
        assertEquals("event/detail/42?occurrenceDate=2026-10-28", parseAppDeepLink("mycalendar://event/detail/42?occurrenceDate=2026-10-28#event/42/2026-10-28"))
    }

    @Test fun oldWidgetAndNotificationLinksRemainUsable() {
        assertEquals("home", parseAppDeepLink("mycalendar://widget/7/root"))
        assertEquals("home?date=2026-10-28", parseAppDeepLink("mycalendar://widget/7/date/2026-10-28"))
        assertEquals("event/detail/42?occurrenceDate=2026-10-28", parseAppDeepLink("mycalendar://widget/7/event/42/2026-10-28"))
        assertEquals("event/detail/42?occurrenceDate=2026-10-28", parseAppDeepLink("mycalendar://event/42/2026-10-28"))
        assertEquals("widget/config/7", parseAppDeepLink("mycalendar://widget/config/7"))
    }

    @Test fun invalidRoutesAndArgumentsDoNotReachNavigation() {
        listOf(null, "garbage", "https://home", "mycalendar://unknown", "mycalendar://widget/7/unknown",
            "mycalendar://home?date=2026-02-30", "mycalendar://event/detail/nope", "mycalendar://event/detail/-1",
            "mycalendar://event/detail/9999999999999999999999", "mycalendar://widget/config/2147483648",
            "mycalendar://event/edit?eventId=oops", "mycalendar://home?date=%XX").forEach {
            assertNull("Invalid route: $it", parseAppDeepLink(it))
        }
        assertEquals("event/edit?eventId=0&selectedDate=2026-10-28", parseAppDeepLink("mycalendar://event/edit?selectedDate=2026-10-28"))
        assertEquals("event/edit?eventId=42", parseAppDeepLink("mycalendar://event/edit?eventId=42&selectedDate="))
    }
}
