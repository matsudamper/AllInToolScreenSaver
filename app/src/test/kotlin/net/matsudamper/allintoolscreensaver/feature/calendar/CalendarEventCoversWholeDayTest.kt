package net.matsudamper.allintoolscreensaver.feature.calendar

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarEventCoversWholeDayTest {
    private val zoneId = ZoneId.of("Asia/Tokyo")
    private val date = LocalDate.of(2026, 12, 30)

    @Test
    fun singleDayEventFromMidnightToNextMidnightCoversOnlyThatDay() {
        val event = createTimeEvent(start = "2026-12-29T15:00:00Z", end = "2026-12-30T15:00:00Z")

        assertFalse(event.coversWholeDay(date.minusDays(1), zoneId))
        assertTrue(event.coversWholeDay(date, zoneId))
        assertFalse(event.coversWholeDay(date.plusDays(1), zoneId))
    }

    @Test
    fun multiDayEventCoversEveryDayInRange() {
        val event = createTimeEvent(start = "2026-12-29T15:00:00Z", end = "2027-01-03T15:00:00Z")

        assertTrue(event.coversWholeDay(date, zoneId))
        assertTrue(event.coversWholeDay(LocalDate.of(2027, 1, 3), zoneId))
        assertFalse(event.coversWholeDay(LocalDate.of(2027, 1, 4), zoneId))
    }

    @Test
    fun eventStartingAfterMidnightDoesNotCoverWholeDay() {
        val event = createTimeEvent(start = "2026-12-29T15:01:00Z", end = "2026-12-30T15:00:00Z")

        assertFalse(event.coversWholeDay(date, zoneId))
    }

    @Test
    fun eventEndingBeforeNextMidnightDoesNotCoverWholeDay() {
        val event = createTimeEvent(start = "2026-12-29T15:00:00Z", end = "2026-12-30T14:59:00Z")

        assertFalse(event.coversWholeDay(date, zoneId))
    }

    private fun createTimeEvent(start: String, end: String): CalendarRepository.CalendarEvent.Time {
        return CalendarRepository.CalendarEvent.Time(
            id = 1,
            calendarId = 1,
            title = "不在",
            description = null,
            color = 0,
            attendeeStatus = AttendeeStatus.ACCEPTED,
            hasAlarm = false,
            startTime = Instant.parse(start),
            endTime = Instant.parse(end),
            isOutOfOffice = true,
        )
    }
}
