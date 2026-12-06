package com.puremail.app.data.calendar

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import com.puremail.core.database.dao.CalendarEventDao
import com.puremail.core.database.entity.CalendarEventEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.TimeZone
import javax.inject.Inject
import javax.inject.Singleton

data class PhoneSyncStats(
    val importedFromPhone: Int = 0,
    val exportedToPhone: Int = 0,
)

/**
 * 手机系统日历双向同步管理器（基于 Android CalendarContract）：
 * - 从手机系统日历读取近期日程导入 PureMail 日历；
 * - 将 PureMail 自定义日程或任务写入/更新到手机系统主日历。
 */
@Singleton
class PhoneCalendarSyncManager @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val calendarEventDao: CalendarEventDao,
) {
    fun hasCalendarPermissions(): Boolean {
        val readGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
        val writeGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED
        return readGranted && writeGranted
    }

    suspend fun importFromPhoneCalendar(): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            require(hasCalendarPermissions()) { "未授予日历读写权限" }
            importFromPhoneCalendarInternal()
        }
    }

    suspend fun exportToPhoneCalendar(): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            require(hasCalendarPermissions()) { "未授予日历读写权限" }
            exportUnsyncedLocalEventsInternal()
        }
    }

    suspend fun syncBidirectional(): Result<PhoneSyncStats> = withContext(Dispatchers.IO) {
        runCatching {
            require(hasCalendarPermissions()) { "未授予日历读写权限" }
            val imported = importFromPhoneCalendarInternal()
            val exported = exportUnsyncedLocalEventsInternal()
            PhoneSyncStats(importedFromPhone = imported, exportedToPhone = exported)
        }
    }

    suspend fun exportSingleEventToPhone(event: CalendarEventEntity): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            require(hasCalendarPermissions()) { "未授予日历读写权限" }
            val calendarId = findPrimaryWritableCalendarId() ?: error("未找到可用的手机本地或云端可写日历")
            val values = ContentValues().apply {
                put(CalendarContract.Events.CALENDAR_ID, calendarId)
                put(CalendarContract.Events.TITLE, event.title)
                put(CalendarContract.Events.DESCRIPTION, event.description)
                put(CalendarContract.Events.EVENT_LOCATION, event.location)
                put(CalendarContract.Events.DTSTART, event.startMillis)
                put(CalendarContract.Events.DTEND, if (event.endMillis > event.startMillis) event.endMillis else event.startMillis + 3600_000L)
                put(CalendarContract.Events.ALL_DAY, if (event.isAllDay) 1 else 0)
                put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
            }

            val existingSysId = event.systemEventId
            val sysEventId = if (existingSysId != null && existingSysId > 0L) {
                val updateUri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, existingSysId)
                val updatedRows = context.contentResolver.update(updateUri, values, null, null)
                if (updatedRows > 0) {
                    existingSysId
                } else {
                    insertEventToContentResolver(values, event.reminderMinutes)
                }
            } else {
                insertEventToContentResolver(values, event.reminderMinutes)
            }

            if (event.id > 0L) {
                calendarEventDao.updateSystemEventId(event.id, sysEventId)
            }
            sysEventId
        }
    }

    private fun insertEventToContentResolver(values: ContentValues, reminderMinutes: Int): Long {
        val uri = context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
            ?: error("写入手机日历失败")
        val sysId = uri.lastPathSegment?.toLongOrNull() ?: error("无法解析手机日历事件 ID")
        if (reminderMinutes > 0) {
            runCatching {
                val reminder = ContentValues().apply {
                    put(CalendarContract.Reminders.EVENT_ID, sysId)
                    put(CalendarContract.Reminders.MINUTES, reminderMinutes)
                    put(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALERT)
                }
                context.contentResolver.insert(CalendarContract.Reminders.CONTENT_URI, reminder)
            }
        }
        return sysId
    }

    private suspend fun importFromPhoneCalendarInternal(): Int {
        val now = System.currentTimeMillis()
        val windowStart = now - 60L * 24L * 3600L * 1000L
        val windowEnd = now + 180L * 24L * 3600L * 1000L

        val projection = arrayOf(
            CalendarContract.Events._ID,
            CalendarContract.Events.TITLE,
            CalendarContract.Events.DESCRIPTION,
            CalendarContract.Events.EVENT_LOCATION,
            CalendarContract.Events.DTSTART,
            CalendarContract.Events.DTEND,
            CalendarContract.Events.ALL_DAY,
            CalendarContract.Events.CALENDAR_DISPLAY_NAME,
        )
        val selection = "${CalendarContract.Events.DELETED} = 0 AND ${CalendarContract.Events.DTSTART} >= ? AND ${CalendarContract.Events.DTSTART} <= ?"
        val args = arrayOf(windowStart.toString(), windowEnd.toString())

        var importedCount = 0
        context.contentResolver.query(
            CalendarContract.Events.CONTENT_URI,
            projection,
            selection,
            args,
            "${CalendarContract.Events.DTSTART} ASC",
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(CalendarContract.Events._ID)
            val titleIdx = cursor.getColumnIndexOrThrow(CalendarContract.Events.TITLE)
            val descIdx = cursor.getColumnIndexOrThrow(CalendarContract.Events.DESCRIPTION)
            val locIdx = cursor.getColumnIndexOrThrow(CalendarContract.Events.EVENT_LOCATION)
            val startIdx = cursor.getColumnIndexOrThrow(CalendarContract.Events.DTSTART)
            val endIdx = cursor.getColumnIndexOrThrow(CalendarContract.Events.DTEND)
            val allDayIdx = cursor.getColumnIndexOrThrow(CalendarContract.Events.ALL_DAY)
            val calNameIdx = cursor.getColumnIndexOrThrow(CalendarContract.Events.CALENDAR_DISPLAY_NAME)

            while (cursor.moveToNext()) {
                val sysId = cursor.getLong(idIdx)
                val title = cursor.getString(titleIdx)?.trim().orEmpty()
                if (title.isEmpty()) continue
                val desc = cursor.getString(descIdx).orEmpty()
                val loc = cursor.getString(locIdx).orEmpty()
                val start = cursor.getLong(startIdx)
                val rawEnd = cursor.getLong(endIdx)
                val end = if (rawEnd > start) rawEnd else start + 3600_000L
                val isAllDay = cursor.getInt(allDayIdx) == 1
                val calName = cursor.getString(calNameIdx).orEmpty()

                val existing = calendarEventDao.findBySystemEventId(sysId)
                if (existing != null) {
                    calendarEventDao.insert(
                        existing.copy(
                            title = title,
                            description = desc,
                            location = loc,
                            startMillis = start,
                            endMillis = end,
                            isAllDay = isAllDay,
                            calendarAccountName = calName,
                            updatedAtMillis = System.currentTimeMillis(),
                        ),
                    )
                } else {
                    calendarEventDao.insert(
                        CalendarEventEntity(
                            title = title,
                            description = desc,
                            location = loc,
                            startMillis = start,
                            endMillis = end,
                            isAllDay = isAllDay,
                            colorHex = "#1E8E5A",
                            sourceType = "PHONE",
                            systemEventId = sysId,
                            calendarAccountName = calName,
                        ),
                    )
                    importedCount++
                }
            }
        }
        return importedCount
    }

    private suspend fun exportUnsyncedLocalEventsInternal(): Int {
        val localUnsynced = calendarEventDao.getAll().filter {
            it.sourceType == "LOCAL" && it.systemEventId == null
        }
        var exported = 0
        for (ev in localUnsynced) {
            if (exportSingleEventToPhone(ev).isSuccess) {
                exported++
            }
        }
        return exported
    }

    private fun findPrimaryWritableCalendarId(): Long? {
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.IS_PRIMARY,
            CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
        )
        val selection = "${CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL} >= ?"
        val args = arrayOf(CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR.toString())

        var fallbackId: Long? = null
        context.contentResolver.query(
            CalendarContract.Calendars.CONTENT_URI,
            projection,
            selection,
            args,
            null,
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars._ID)
            val primaryIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.IS_PRIMARY)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idIdx)
                if (fallbackId == null) fallbackId = id
                if (cursor.getInt(primaryIdx) == 1) {
                    return id
                }
            }
        }
        return fallbackId
    }
}
