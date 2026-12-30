package net.matsudamper.allintoolscreensaver.feature.calendar

import android.content.ContentUris
import android.content.Context
import android.database.Cursor
import android.provider.CalendarContract
import android.util.Log
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.matsudamper.allintoolscreensaver.lib.PermissionChecker

interface CalendarRepository {
    suspend fun getAvailableCalendars(): List<CalendarInfo>
    suspend fun getEventsForTimeRange(
        calendarIds: List<Long>,
        startTime: Instant,
        endTime: Instant,
    ): List<CalendarEvent>

    data class CalendarInfo(
        val id: Long,
        val displayName: String,
        val accountName: String,
        val color: Int,
    )

    sealed interface CalendarEvent {
        val id: Long
        val calendarId: Long
        val title: String
        val description: String?
        val color: Int
        val attendeeStatus: AttendeeStatus
        val hasAlarm: Boolean

        data class Time(
            override val id: Long,
            override val calendarId: Long,
            override val title: String,
            override val description: String?,
            override val color: Int,
            override val attendeeStatus: AttendeeStatus,
            override val hasAlarm: Boolean,
            val startTime: Instant,
            val endTime: Instant,
            val isOutOfOffice: Boolean,
        ) : CalendarEvent {
            fun coversWholeDay(date: LocalDate, zoneId: ZoneId): Boolean {
                val startOfDay = date.atStartOfDay(zoneId).toInstant()
                val startOfNextDay = date.plusDays(1).atStartOfDay(zoneId).toInstant()
                return startTime <= startOfDay && endTime >= startOfNextDay
            }
        }

        data class AllDay(
            override val id: Long,
            override val calendarId: Long,
            override val title: String,
            override val description: String?,
            override val color: Int,
            override val attendeeStatus: AttendeeStatus,
            override val hasAlarm: Boolean,
        ) : CalendarEvent
    }
}

class CalendarRepositoryImpl(private val context: Context) : CalendarRepository {

    override suspend fun getAvailableCalendars(): List<CalendarRepository.CalendarInfo> {
        return withContext(Dispatchers.IO) {
            val permissionChecker = PermissionChecker(context)
            if (!permissionChecker.hasCalendarReadPermission()) {
                return@withContext emptyList()
            }

            val calendars = mutableListOf<CalendarRepository.CalendarInfo>()

            val projection = arrayOf(
                CalendarContract.Calendars._ID,
                CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
                CalendarContract.Calendars.ACCOUNT_NAME,
                CalendarContract.Calendars.CALENDAR_COLOR,
            )

            val cursor = context.contentResolver.query(
                CalendarContract.Calendars.CONTENT_URI,
                projection,
                null,
                null,
                null,
            )

            cursor?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(c.getColumnIndexOrThrow(CalendarContract.Calendars._ID))
                    val displayName = c.getString(c.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME))
                    val accountName = c.getString(c.getColumnIndexOrThrow(CalendarContract.Calendars.ACCOUNT_NAME))
                    val color = c.getInt(c.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_COLOR))

                    calendars.add(CalendarRepository.CalendarInfo(id, displayName, accountName, color))
                }
            }

            calendars
        }
    }

    override suspend fun getEventsForTimeRange(
        calendarIds: List<Long>,
        startTime: Instant,
        endTime: Instant,
    ): List<CalendarRepository.CalendarEvent> {
        return withContext(Dispatchers.IO) {
            val permissionChecker = PermissionChecker(context)
            if (!permissionChecker.hasCalendarReadPermission()) {
                return@withContext emptyList()
            }

            val projection = arrayOf(
                CalendarContract.Instances._ID,
                CalendarContract.Instances.EVENT_ID,
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.DESCRIPTION,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END,
                CalendarContract.Instances.ALL_DAY,
                CalendarContract.Instances.CALENDAR_ID,
                CalendarContract.Instances.CALENDAR_COLOR,
                CalendarContract.Instances.EVENT_COLOR,
                CalendarContract.Instances.SELF_ATTENDEE_STATUS,
                CalendarContract.Instances.HAS_ALARM,
            )

            // その日付のUTCでの始まりの時間を取得
            val minDayStartUTC = run {
                val localDate = LocalDate.ofInstant(startTime, ZoneId.systemDefault())
                LocalDateTime.of(localDate, LocalDateTime.MIN.toLocalTime())
                    .atZone(ZoneId.of("UTC"))
                    .toInstant()
            }

            val selection = listOf(
                "${CalendarContract.Events.CALENDAR_ID} IN (${calendarIds.joinToString(",")})",
                "${CalendarContract.Events.DTSTART} < ${endTime.toEpochMilli()}",
            ).joinToString(" AND ") { "($it) " }

            val cursor = context.contentResolver.query(
                CalendarContract.Instances.CONTENT_URI.buildUpon().also { builder ->
                    ContentUris.appendId(builder, startTime.toEpochMilli())
                    ContentUris.appendId(builder, endTime.toEpochMilli())
                }.build(),
                projection,
                selection,
                null,
                null,
            ) ?: return@withContext listOf()

            collectCalendarEvent(
                cursor = cursor,
                startTime = startTime,
                endTime = endTime,
                allDayStartUTC = minDayStartUTC,
                outOfOfficeEventIds = getOutOfOfficeEventIds(),
            )
        }
    }

    private fun collectCalendarEvent(
        cursor: Cursor,
        startTime: Instant,
        endTime: Instant,
        allDayStartUTC: Instant,
        outOfOfficeEventIds: Set<Long>,
    ): MutableList<CalendarRepository.CalendarEvent> {
        val events = mutableListOf<CalendarRepository.CalendarEvent>()
        cursor.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(c.getColumnIndexOrThrow(CalendarContract.Events._ID))
                val calendarId = c.getLong(c.getColumnIndexOrThrow(CalendarContract.Instances.CALENDAR_ID))
                val title = c.getString(c.getColumnIndexOrThrow(CalendarContract.Events.TITLE)).orEmpty()
                val description = c.getString(c.getColumnIndexOrThrow(CalendarContract.Events.DESCRIPTION))
                val eventStartTime = Instant.ofEpochMilli(c.getLong(c.getColumnIndexOrThrow(CalendarContract.Instances.BEGIN)))
                val eventEndTime = Instant.ofEpochMilli(c.getLong(c.getColumnIndexOrThrow(CalendarContract.Instances.END)))
                val allDay = c.getInt(c.getColumnIndexOrThrow(CalendarContract.Events.ALL_DAY)) == 1
                val isInRange = if (allDay) {
                    eventStartTime <= allDayStartUTC && eventEndTime > allDayStartUTC
                } else {
                    isTimeEventInRange(
                        eventStartTime = eventStartTime,
                        eventEndTime = eventEndTime,
                        startTime = startTime,
                        endTime = endTime,
                    )
                }
                if (!isInRange) continue

                val color = run {
                    val eventColorIndex = c.getColumnIndexOrThrow(CalendarContract.Instances.EVENT_COLOR)
                    val calendarColorIndex = c.getColumnIndexOrThrow(CalendarContract.Instances.CALENDAR_COLOR)
                    if (!c.isNull(eventColorIndex)) c.getInt(eventColorIndex) else c.getInt(calendarColorIndex)
                }
                val attendeeStatus = run {
                    val statusIndex = c.getColumnIndexOrThrow(CalendarContract.Instances.SELF_ATTENDEE_STATUS)
                    if (c.isNull(statusIndex)) {
                        AttendeeStatus.UNKNOWN
                    } else {
                        when (c.getInt(statusIndex)) {
                            CalendarContract.Attendees.ATTENDEE_STATUS_ACCEPTED -> AttendeeStatus.ACCEPTED
                            CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED -> AttendeeStatus.DECLINED
                            CalendarContract.Attendees.ATTENDEE_STATUS_INVITED -> AttendeeStatus.INVITED
                            CalendarContract.Attendees.ATTENDEE_STATUS_TENTATIVE -> AttendeeStatus.TENTATIVE
                            else -> AttendeeStatus.UNKNOWN
                        }
                    }
                }
                val hasAlarm = run {
                    val hasAlarmIndex = c.getColumnIndexOrThrow(CalendarContract.Instances.HAS_ALARM)
                    !c.isNull(hasAlarmIndex) && c.getInt(hasAlarmIndex) == 1
                }
                events.add(
                    if (allDay) {
                        CalendarRepository.CalendarEvent.AllDay(
                            id = id,
                            calendarId = calendarId,
                            title = title,
                            description = description,
                            color = color,
                            attendeeStatus = attendeeStatus,
                            hasAlarm = hasAlarm,
                        )
                    } else {
                        CalendarRepository.CalendarEvent.Time(
                            id = id,
                            calendarId = calendarId,
                            title = title,
                            description = description,
                            startTime = eventStartTime,
                            endTime = eventEndTime,
                            isOutOfOffice = c.getLong(c.getColumnIndexOrThrow(CalendarContract.Instances.EVENT_ID)) in outOfOfficeEventIds,
                            color = color,
                            attendeeStatus = attendeeStatus,
                            hasAlarm = hasAlarm,
                        )
                    },
                )
            }
        }
        return events
    }

    private fun getOutOfOfficeEventIds(): Set<Long> {
        return runCatching {
            context.contentResolver.query(
                CalendarContract.ExtendedProperties.CONTENT_URI,
                arrayOf(CalendarContract.ExtendedProperties.EVENT_ID),
                "${CalendarContract.ExtendedProperties.NAME} = ? AND ${CalendarContract.ExtendedProperties.VALUE} = ?",
                arrayOf(GOOGLE_CALENDAR_EVENT_TYPE_PROPERTY, GOOGLE_CALENDAR_OUT_OF_OFFICE_TYPE),
                null,
            )?.use { c ->
                buildSet {
                    while (c.moveToNext()) {
                        add(c.getLong(c.getColumnIndexOrThrow(CalendarContract.ExtendedProperties.EVENT_ID)))
                    }
                }
            }
        }.onFailure { exception ->
            Log.w(TAG, "不在の予定を取得できませんでした", exception)
        }.getOrNull().orEmpty()
    }

    private fun isTimeEventInRange(
        eventStartTime: Instant,
        eventEndTime: Instant,
        startTime: Instant,
        endTime: Instant,
    ): Boolean {
        val startsInRange = eventStartTime >= startTime && eventStartTime < endTime
        val continuesIntoRange = eventStartTime < startTime && eventEndTime > startTime
        return startsInRange || continuesIntoRange
    }

    companion object {
        private const val TAG = "CalendarRepository"

        /**
         * Googleカレンダーの同期が書き込む非公式の項目で、CalendarContractには予定の種別を表す公開列がない。
         */
        private const val GOOGLE_CALENDAR_EVENT_TYPE_PROPERTY = "shared:calendarProviderEventType"
        private const val GOOGLE_CALENDAR_OUT_OF_OFFICE_TYPE = "USER_STATUS_OOO"
    }
}
