package com.kanzakiaten.revolver

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.net.Uri
import android.provider.OpenableColumns
import android.view.HapticFeedbackConstants
import android.view.View
import java.io.File

enum class GunSe(val key: String, val res: Int, val volume: Float, val haptic: Int) {
    TICK("cylinder_tick", R.raw.cylinder_tick, 0.6f, HapticFeedbackConstants.CLOCK_TICK),
    LOCK("cylinder_lock", R.raw.cylinder_lock, 0.85f, HapticFeedbackConstants.VIRTUAL_KEY),
    COCK("hammer_cock", R.raw.hammer_cock, 0.9f, HapticFeedbackConstants.LONG_PRESS),
    SHOT("shot_suppressed", R.raw.shot_suppressed, 0.9f, HapticFeedbackConstants.LONG_PRESS),
    SHOT_LOUD("shot_loud", R.raw.shot_loud, 0.8f, HapticFeedbackConstants.LONG_PRESS),
    DRY("dry_fire", R.raw.dry_fire, 0.8f, HapticFeedbackConstants.VIRTUAL_KEY),
    SWAP("cylinder_swap", R.raw.cylinder_swap, 0.8f, HapticFeedbackConstants.VIRTUAL_KEY),
    LOAD("load_round", R.raw.load_round, 0.8f, HapticFeedbackConstants.VIRTUAL_KEY),
    EJECT("eject_casing", R.raw.eject_casing, 0.7f, HapticFeedbackConstants.CLOCK_TICK),
    TAP("ui_tap", R.raw.ui_tap, 0.5f, HapticFeedbackConstants.KEYBOARD_TAP),
}

class GunSound(private val context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val pool: SoundPool = SoundPool.Builder()
        .setMaxStreams(6)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        ).build()
    private val ids = HashMap<GunSe, Int>()

    var soundOn = true
    var hapticOn = true
    var loudShot = false

    init {
        GunSe.entries.forEach { load(it) }
    }

    private val dir get() = File(context.filesDir, "sounds")

    fun customFile(se: GunSe): File? =
        dir.listFiles()?.firstOrNull { it.nameWithoutExtension == se.key }

    private fun load(se: GunSe) {
        ids.remove(se)?.let { pool.unload(it) }
        val f = customFile(se)
        ids[se] = if (f != null) pool.load(f.absolutePath, 1) else pool.load(context, se.res, 1)
    }

    // 選んだ音声ファイルを、ファイル名(例: cylinder_tick.ogg)で効果音に割り当てる
    fun import(uris: List<Uri>): List<GunSe> {
        dir.mkdirs()
        val done = ArrayList<GunSe>()
        for (uri in uris) {
            val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: continue
            val base = name.substringBeforeLast('.').lowercase()
            val ext = name.substringAfterLast('.', "ogg").lowercase()
            val se = GunSe.entries.firstOrNull { base == it.key || base.endsWith(it.key) || base.startsWith(it.key) } ?: continue
            try {
                customFile(se)?.delete()
                context.contentResolver.openInputStream(uri)?.use { input ->
                    File(dir, "${se.key}.$ext").outputStream().use { input.copyTo(it) }
                }
                load(se)
                done += se
            } catch (_: Exception) {
            }
        }
        return done
    }

    fun resetAll() {
        dir.deleteRecursively()
        GunSe.entries.forEach { load(it) }
    }

    fun customCount(): Int = GunSe.entries.count { customFile(it) != null }

    fun play(se: GunSe, view: View? = null) {
        val s = if (se == GunSe.SHOT && loudShot) GunSe.SHOT_LOUD else se
        val silent = audio?.ringerMode != AudioManager.RINGER_MODE_NORMAL
        if (soundOn && !silent) {
            ids[s]?.let { pool.play(it, s.volume, s.volume, 1, 0, 1f) }
        }
        if (hapticOn) view?.performHapticFeedback(s.haptic)
    }

    fun release() = pool.release()
}
