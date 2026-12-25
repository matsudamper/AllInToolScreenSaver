package net.matsudamper.allintoolscreensaver

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.CalendarContract
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import net.matsudamper.allintoolscreensaver.feature.calendar.CalendarRepository
import net.matsudamper.allintoolscreensaver.feature.calendar.CalendarRepositoryImpl
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CalendarRepositoryImplTest {
    private val zoneId = ZoneId.of("Asia/Tokyo")
    private val today = LocalDate.of(2026, 12, 25)
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val uiAutomation = InstrumentationRegistry.getInstrumentation().uiAutomation
    private val repository = CalendarRepositoryImpl(context)
    private lateinit var calendarUri: Uri

    @get:Rule
    val timeZoneRule = TimeZoneRule(zoneId)

    @Before
    fun before() {
        uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.READ_CALENDAR)
        calendarUri = withCalendarWritePermission {
            checkNotNull(
                context.contentResolver.insert(
                    CalendarContract.Calendars.CONTENT_URI.asSyncAdapter(),
                    ContentValues().apply {
                        put(CalendarContract.Calendars.ACCOUNT_NAME, ACCOUNT_NAME)
                        put(CalendarContract.Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
                        put(CalendarContract.Calendars.OWNER_ACCOUNT, ACCOUNT_NAME)
                        put(CalendarContract.Calendars.NAME, ACCOUNT_NAME)
                        put(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME, ACCOUNT_NAME)
                        put(CalendarContract.Calendars.CALENDAR_COLOR, 0)
                        put(CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL, CalendarContract.Calendars.CAL_ACCESS_OWNER)
                        put(CalendarContract.Calendars.VISIBLE, 1)
                        put(CalendarContract.Calendars.SYNC_EVENTS, 1)
                    },
                ),
            )
        }
    }

    @After
    fun after() {
        if (!::calendarUri.isInitialized) return
        withCalendarWritePermission {
            context.contentResolver.delete(calendarUri.asSyncAdapter(), null, null)
        }
    }

    @Test
    fun `当日の0時ちょうどに終わる前日の予定は含まれない`() {
        insertTimeEvent(
            title = "前日",
            start = today.minusDays(1).atTime(23, 0),
            end = today.atStartOfDay(),
        )
        insertTimeEvent(
            title = "当日",
            start = today.atTime(23, 0),
            end = today.plusDays(1).atStartOfDay(),
        )
        insertTimeEvent(
            title = "翌日",
            start = today.plusDays(1).atStartOfDay(),
            end = today.plusDays(1).atTime(1, 0),
        )

        val event = getTodayEvents().single() as CalendarRepository.CalendarEvent.Time

        assertEquals("当日", event.title)
        assertEquals(today.atTime(23, 0).toInstant(), event.startTime)
        assertEquals(today.plusDays(1).atStartOfDay().toInstant(), event.endTime)
    }

    @Test
    fun `前日から当日に続く予定と0時開始の長さがない予定は含まれる`() {
        insertTimeEvent(
            title = "前日から続く",
            start = today.minusDays(1).atTime(23, 0),
            end = today.atTime(1, 0),
        )
        insertTimeEvent(
            title = "長さなし",
            start = today.atStartOfDay(),
            end = today.atStartOfDay(),
        )

        assertEquals(setOf("前日から続く", "長さなし"), getTodayEvents().map { it.title }.toSet())
    }

    @Test
    fun `繰り返し予定は当日の回の日時になる`() {
        insertEvent(
            title = "繰り返し",
            start = today.minusDays(2).atTime(10, 0).toInstant(),
            timeZone = zoneId,
        ) {
            put(CalendarContract.Events.DURATION, "P3600S")
            put(CalendarContract.Events.RRULE, "FREQ=DAILY;COUNT=5")
        }

        val event = getTodayEvents().single() as CalendarRepository.CalendarEvent.Time

        assertEquals(today.atTime(10, 0).toInstant(), event.startTime)
        assertEquals(today.atTime(11, 0).toInstant(), event.endTime)
    }

    @Test
    fun `当日に重なる終日予定だけが含まれる`() {
        insertAllDayEvent(title = "前日", startDate = today.minusDays(1), endDate = today)
        insertAllDayEvent(title = "当日", startDate = today, endDate = today.plusDays(1))
        insertAllDayEvent(title = "翌日", startDate = today.plusDays(1), endDate = today.plusDays(2))
        insertAllDayEvent(title = "複数日", startDate = today.minusDays(1), endDate = today.plusDays(2))
        insertEvent(
            title = "繰り返し",
            start = today.minusDays(2).toUtcInstant(),
            timeZone = ZoneOffset.UTC,
        ) {
            put(CalendarContract.Events.ALL_DAY, 1)
            put(CalendarContract.Events.DURATION, "P1D")
            put(CalendarContract.Events.RRULE, "FREQ=DAILY;COUNT=5")
        }

        val events = getTodayEvents()

        assertEquals(
            listOf("当日", "繰り返し", "複数日").sorted(),
            events.filterIsInstance<CalendarRepository.CalendarEvent.AllDay>().map { it.title }.sorted(),
        )
        assertEquals(3, events.size)
    }

    private fun getTodayEvents(): List<CalendarRepository.CalendarEvent> {
        return runBlocking {
            repository.getEventsForTimeRange(
                calendarIds = listOf(ContentUris.parseId(calendarUri)),
                startTime = today.atStartOfDay().toInstant(),
                endTime = today.plusDays(1).atStartOfDay().toInstant(),
            )
        }
    }

    private fun insertTimeEvent(title: String, start: LocalDateTime, end: LocalDateTime) {
        insertEvent(title = title, start = start.toInstant(), timeZone = zoneId) {
            put(CalendarContract.Events.DTEND, end.toInstant().toEpochMilli())
        }
    }

    private fun insertAllDayEvent(title: String, startDate: LocalDate, endDate: LocalDate) {
        insertEvent(title = title, start = startDate.toUtcInstant(), timeZone = ZoneOffset.UTC) {
            put(CalendarContract.Events.ALL_DAY, 1)
            put(CalendarContract.Events.DTEND, endDate.toUtcInstant().toEpochMilli())
        }
    }

    private fun insertEvent(
        title: String,
        start: Instant,
        timeZone: ZoneId,
        additionalValues: ContentValues.() -> Unit,
    ) {
        withCalendarWritePermission {
            checkNotNull(
                context.contentResolver.insert(
                    CalendarContract.Events.CONTENT_URI,
                    ContentValues().apply {
                        put(CalendarContract.Events.CALENDAR_ID, ContentUris.parseId(calendarUri))
                        put(CalendarContract.Events.TITLE, title)
                        put(CalendarContract.Events.DTSTART, start.toEpochMilli())
                        put(CalendarContract.Events.EVENT_TIMEZONE, if (timeZone == ZoneOffset.UTC) "UTC" else timeZone.id)
                        additionalValues()
                    },
                ),
            )
        }
    }

    private fun <T> withCalendarWritePermission(block: () -> T): T {
        uiAutomation.adoptShellPermissionIdentity(
            Manifest.permission.READ_CALENDAR,
            Manifest.permission.WRITE_CALENDAR,
        )
        return try {
            block()
        } finally {
            uiAutomation.dropShellPermissionIdentity()
        }
    }

    private fun Uri.asSyncAdapter(): Uri {
        return buildUpon()
            .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
            .appendQueryParameter(CalendarContract.Calendars.ACCOUNT_NAME, ACCOUNT_NAME)
            .appendQueryParameter(CalendarContract.Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
            .build()
    }

    private fun LocalDateTime.toInstant(): Instant = atZone(zoneId).toInstant()

    private fun LocalDate.toUtcInstant(): Instant = atStartOfDay(ZoneOffset.UTC).toInstant()

    private companion object {
        private const val ACCOUNT_NAME = "calendar-repository-test"
    }
}
