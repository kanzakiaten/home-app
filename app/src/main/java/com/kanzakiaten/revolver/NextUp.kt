package com.kanzakiaten.revolver

import android.Manifest
import android.app.AlarmManager
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class NextUp(val alarm: String? = null, val event: String? = null)

// 24時間以内の次のアラームと予定
object NextUpLoader {
    private const val DAY = 24 * 60 * 60 * 1000L
    private val fmt = DateTimeFormatter.ofPattern("H:mm")
    private fun clock(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(fmt)

    fun canReadCalendar(ctx: Context) =
        ctx.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    suspend fun load(ctx: Context, events: Boolean): NextUp = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val alarm = try {
            ctx.getSystemService(AlarmManager::class.java)?.nextAlarmClock?.triggerTime?.takeIf { it - now in 0..DAY }
        } catch (_: Exception) {
            null
        }
        NextUp(alarm?.let { clock(it) }, if (events && canReadCalendar(ctx)) event(ctx, now) else null)
    }

    private fun event(ctx: Context, now: Long): String? = try {
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
            .also { ContentUris.appendId(it, now); ContentUris.appendId(it, now + DAY) }.build()
        ctx.contentResolver.query(
            uri, arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN),
            "${CalendarContract.Instances.ALL_DAY} = 0 AND ${CalendarContract.Instances.BEGIN} >= ?",
            arrayOf(now.toString()), "${CalendarContract.Instances.BEGIN} ASC",
        )?.use { c -> if (c.moveToFirst()) clock(c.getLong(1)) + "  " + (c.getString(0)?.ifBlank { null } ?: "予定") else null }
    } catch (_: Exception) {
        null
    }
}
