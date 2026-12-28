package net.matsudamper.allintoolscreensaver.feature.calendar

import android.content.ContentUris
import android.content.Context
import android.content.pm.ApplicationInfo
import android.provider.CalendarContract
import android.util.Log
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.matsudamper.allintoolscreensaver.lib.PermissionChecker

class CalendarEventTypeLogger(private val context: Context) {

    suspend fun log(
        calendarIds: List<Long>,
        startTime: Instant,
        endTime: Instant,
    ) {
        val isDebuggable = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        if (!isDebuggable) return

        withContext(Dispatchers.IO) {
            if (!PermissionChecker(context).hasCalendarReadPermission()) return@withContext

            runCatching {
                logEventTypes(
                    calendarIds = calendarIds,
                    startTime = startTime,
                    endTime = endTime,
                )
            }.onFailure { exception ->
                Log.w(TAG, "予定の種別を取得できませんでした", exception)
            }
        }
    }

    private fun logEventTypes(
        calendarIds: List<Long>,
        startTime: Instant,
        endTime: Instant,
    ) {
        val allDayStartUTC = LocalDate.ofInstant(startTime, ZoneId.systemDefault())
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant()
        val events = getEvents(
            calendarIds = calendarIds,
            startTime = startTime,
            endTime = endTime,
        ).filter { event ->
            !event.allDay || (event.begin <= allDayStartUTC && event.end > allDayStartUTC)
        }
        val eventTypes = getEventTypes(events.map { it.id }.toSet())
        for (event in events) {
            Log.d(
                TAG,
                "type=${eventTypes[event.id]}, title=${event.title}, begin=${event.begin}, end=${event.end}, allDay=${event.allDay}",
            )
        }
    }

    private fun getEvents(
        calendarIds: List<Long>,
        startTime: Instant,
        endTime: Instant,
    ): List<LoggedEvent> {
        val cursor = context.contentResolver.query(
            CalendarContract.Instances.CONTENT_URI.buildUpon().also { builder ->
                ContentUris.appendId(builder, startTime.toEpochMilli())
                ContentUris.appendId(builder, endTime.toEpochMilli())
            }.build(),
            arrayOf(
                CalendarContract.Instances.EVENT_ID,
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END,
                CalendarContract.Instances.ALL_DAY,
            ),
            "${CalendarContract.Instances.CALENDAR_ID} IN (${calendarIds.joinToString(",")})",
            null,
            null,
        ) ?: return listOf()

        return cursor.use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        LoggedEvent(
                            id = c.getLong(c.getColumnIndexOrThrow(CalendarContract.Instances.EVENT_ID)),
                            title = c.getString(c.getColumnIndexOrThrow(CalendarContract.Instances.TITLE)).orEmpty(),
                            begin = Instant.ofEpochMilli(c.getLong(c.getColumnIndexOrThrow(CalendarContract.Instances.BEGIN))),
                            end = Instant.ofEpochMilli(c.getLong(c.getColumnIndexOrThrow(CalendarContract.Instances.END))),
                            allDay = c.getInt(c.getColumnIndexOrThrow(CalendarContract.Instances.ALL_DAY)) == 1,
                        ),
                    )
                }
            }
        }
    }

    private fun getEventTypes(eventIds: Set<Long>): Map<Long, String> {
        val cursor = context.contentResolver.query(
            CalendarContract.ExtendedProperties.CONTENT_URI,
            arrayOf(
                CalendarContract.ExtendedProperties.EVENT_ID,
                CalendarContract.ExtendedProperties.VALUE,
            ),
            "${CalendarContract.ExtendedProperties.NAME} = ? AND ${CalendarContract.ExtendedProperties.EVENT_ID} IN (${eventIds.joinToString(",")})",
            arrayOf(GOOGLE_CALENDAR_EVENT_TYPE_PROPERTY),
            null,
        ) ?: return mapOf()

        return cursor.use { c ->
            buildMap {
                while (c.moveToNext()) {
                    put(
                        c.getLong(c.getColumnIndexOrThrow(CalendarContract.ExtendedProperties.EVENT_ID)),
                        c.getString(c.getColumnIndexOrThrow(CalendarContract.ExtendedProperties.VALUE)).orEmpty(),
                    )
                }
            }
        }
    }

    private data class LoggedEvent(
        val id: Long,
        val title: String,
        val begin: Instant,
        val end: Instant,
        val allDay: Boolean,
    )

    companion object {
        private const val TAG = "CalendarEventType"
        private const val GOOGLE_CALENDAR_EVENT_TYPE_PROPERTY = "shared:calendarProviderEventType"
    }
}
