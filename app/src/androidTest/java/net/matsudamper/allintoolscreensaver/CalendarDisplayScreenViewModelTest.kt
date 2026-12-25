package net.matsudamper.allintoolscreensaver

import android.Manifest
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import net.matsudamper.allintoolscreensaver.feature.calendar.AttendeeStatus
import net.matsudamper.allintoolscreensaver.feature.calendar.CalendarRepository
import net.matsudamper.allintoolscreensaver.ui.calendar.CalendarLayoutUiState
import net.matsudamper.allintoolscreensaver.viewmodel.CalendarDisplayScreenViewModel
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CalendarDisplayScreenViewModelTest {
    private val zoneId = ZoneId.of("Asia/Tokyo")
    private val today = LocalDate.of(2026, 12, 25)
    private val application = ApplicationProvider.getApplicationContext<Application>()

    @get:Rule
    val timeZoneRule = TimeZoneRule(zoneId)

    @Before
    fun before() {
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .grantRuntimePermission(application.packageName, Manifest.permission.READ_CALENDAR)
    }

    @Test
    fun `24時に終わる予定は当日の終わりまで表示する`() {
        val event = getDisplayedEvent(
            start = today.atTime(23, 0),
            end = today.plusDays(1).atStartOfDay(),
        )

        assertEquals(LocalTime.of(23, 0), event.startTime)
        assertEquals(LocalTime.MAX, event.endTime)
        assertEquals("23:00 - 00:00", event.displayTime)
    }

    @Test
    fun `前日から続く予定は当日の0時から表示する`() {
        val event = getDisplayedEvent(
            start = today.minusDays(1).atTime(22, 0),
            end = today.atTime(2, 0),
        )

        assertEquals(LocalTime.MIN, event.startTime)
        assertEquals(LocalTime.of(2, 0), event.endTime)
        assertEquals("22:00 - 02:00", event.displayTime)
    }

    @Test
    fun `当日内の予定は時刻をそのまま表示する`() {
        val event = getDisplayedEvent(
            start = today.atTime(10, 0),
            end = today.atTime(11, 30),
        )

        assertEquals(LocalTime.of(10, 0), event.startTime)
        assertEquals(LocalTime.of(11, 30), event.endTime)
    }

    private fun getDisplayedEvent(start: LocalDateTime, end: LocalDateTime): CalendarLayoutUiState.Event.Time {
        val viewModel = CalendarDisplayScreenViewModel(
            application = application,
            settingsRepository = FakeSettingsManager().apply { setSelectedCalendarIds(listOf(1L)) },
            calendarRepository = SingleEventCalendarRepository(
                startTime = start.atZone(zoneId).toInstant(),
                endTime = end.atZone(zoneId).toInstant(),
            ),
            clock = Clock.fixed(today.atTime(12, 0).atZone(zoneId).toInstant(), zoneId),
        )

        return runBlocking {
            val startJob = launch { viewModel.uiState.value.listener.onStart() }
            try {
                withTimeout(10.seconds) {
                    viewModel.uiState.first { it.calendarUiState.events.isNotEmpty() }
                }.calendarUiState.events.single()
            } finally {
                startJob.cancel()
            }
        }
    }

    private class SingleEventCalendarRepository(
        private val startTime: Instant,
        private val endTime: Instant,
    ) : CalendarRepository {
        override suspend fun getAvailableCalendars(): List<CalendarRepository.CalendarInfo> = listOf()

        override suspend fun getEventsForTimeRange(
            calendarIds: List<Long>,
            startTime: Instant,
            endTime: Instant,
        ): List<CalendarRepository.CalendarEvent> {
            return listOf(
                CalendarRepository.CalendarEvent.Time(
                    id = 1L,
                    calendarId = 1L,
                    title = "予定",
                    description = null,
                    color = 0,
                    attendeeStatus = AttendeeStatus.ACCEPTED,
                    hasAlarm = false,
                    startTime = this.startTime,
                    endTime = this.endTime,
                ),
            )
        }
    }
}
