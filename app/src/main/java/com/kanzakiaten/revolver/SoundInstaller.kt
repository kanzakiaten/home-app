package com.kanzakiaten.revolver

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// 銃テーマの着信音・通知音・アラーム音を端末の音一覧に追加する
object SoundInstaller {
    private data class Item(val res: Int, val name: String, val dir: String, val kind: String)

    private val items = listOf(
        Item(R.raw.revolver_ring, "Revolver 着信", Environment.DIRECTORY_RINGTONES, MediaStore.Audio.Media.IS_RINGTONE),
        Item(R.raw.revolver_notify, "Revolver 通知", Environment.DIRECTORY_NOTIFICATIONS, MediaStore.Audio.Media.IS_NOTIFICATION),
        Item(R.raw.revolver_alarm, "Revolver アラーム", Environment.DIRECTORY_ALARMS, MediaStore.Audio.Media.IS_ALARM),
    )

    suspend fun install(ctx: Context): Int = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return@withContext 0
        var done = 0
        val cr = ctx.contentResolver
        for (it in items) {
            try {
                val file = it.name + ".ogg"
                val exists = cr.query(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    arrayOf(MediaStore.Audio.Media._ID),
                    MediaStore.Audio.Media.DISPLAY_NAME + "=?",
                    arrayOf(file), null,
                )?.use { c -> c.count > 0 } ?: false
                if (exists) { done++; continue }
                val v = ContentValues().apply {
                    put(MediaStore.Audio.Media.DISPLAY_NAME, file)
                    put(MediaStore.Audio.Media.TITLE, it.name)
                    put(MediaStore.Audio.Media.MIME_TYPE, "audio/ogg")
                    put(MediaStore.Audio.Media.RELATIVE_PATH, it.dir)
                    put(it.kind, 1)
                }
                val uri = cr.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, v) ?: continue
                cr.openOutputStream(uri)?.use { out -> ctx.resources.openRawResource(it.res).use { r -> r.copyTo(out) } }
                done++
            } catch (_: Exception) {
            }
        }
        done
    }
}
