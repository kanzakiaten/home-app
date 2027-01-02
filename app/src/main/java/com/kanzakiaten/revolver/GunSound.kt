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
    AUTO("machine_gun", R.raw.machine_gun, 0.75f, HapticFeedbackConstants.LONG_PRESS),
    EJECT("eject_casing", R.raw.eject_casing, 0.7f, HapticFeedbackConstants.CLOCK_TICK),
    TAP("ui_tap", R.raw.ui_tap, 0.5f, HapticFeedbackConstants.KEYBOARD_TAP),
}

class GunSound(private val context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val pool: SoundPool = SoundPool.Builder()
        .setMaxStreams(12)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        ).build()
    private val ids = HashMap<GunSe, Int>()

    // 端末の「タッチ操作時の振動」がオフでも震えるよう、バイブを直接鳴らす
    private val vibrator: android.os.Vibrator? =
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            context.getSystemService(android.os.VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(android.os.Vibrator::class.java)
        }

    private fun effectFor(se: GunSe): android.os.VibrationEffect {
        fun pre(id: Int, fallbackMs: Long, amp: Int) =
            if (android.os.Build.VERSION.SDK_INT >= 29) android.os.VibrationEffect.createPredefined(id)
            else android.os.VibrationEffect.createOneShot(fallbackMs, amp)
        fun wave(t: LongArray, a: IntArray) = android.os.VibrationEffect.createWaveform(t, a, -1)
        return when (se) {
            GunSe.TICK -> android.os.VibrationEffect.createOneShot(12, 140)
            GunSe.LOCK -> pre(android.os.VibrationEffect.EFFECT_HEAVY_CLICK, 30, 230)
            GunSe.COCK -> wave(longArrayOf(0, 14, 70, 26), intArrayOf(0, 160, 0, 240))
            GunSe.SHOT, GunSe.SHOT_LOUD -> wave(longArrayOf(0, 55, 30, 20), intArrayOf(0, 255, 0, 120))
            GunSe.DRY -> pre(android.os.VibrationEffect.EFFECT_CLICK, 18, 180)
            GunSe.SWAP -> wave(longArrayOf(0, 12, 40, 12, 40, 12, 60, 35), intArrayOf(0, 120, 0, 120, 0, 120, 0, 230))
            GunSe.LOAD -> pre(android.os.VibrationEffect.EFFECT_CLICK, 18, 180)
            GunSe.AUTO -> android.os.VibrationEffect.createOneShot(34, 255)
            GunSe.EJECT -> android.os.VibrationEffect.createOneShot(10, 90)
            GunSe.TAP -> pre(android.os.VibrationEffect.EFFECT_TICK, 8, 80)
        }
    }

    private fun buzz(se: GunSe) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        try {
            val e = effectFor(se)
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                v.vibrate(e, android.os.VibrationAttributes.createForUsage(android.os.VibrationAttributes.USAGE_MEDIA))
            } else {
                v.vibrate(e)
            }
        } catch (_: Exception) {
        }
    }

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
        if (hapticOn) buzz(s)
    }

    // 連射用。同じ音が続いて機械的に聞こえないよう、1発ごとに高さと大きさを少し変える
    fun burst(se: GunSe, buzz: Boolean = true) {
        val silent = audio?.ringerMode != AudioManager.RINGER_MODE_NORMAL
        if (soundOn && !silent) {
            val v = se.volume * (0.88f + Math.random().toFloat() * 0.12f)
            ids[se]?.let { pool.play(it, v, v, 1, 0, 0.94f + Math.random().toFloat() * 0.12f) }
        }
        if (buzz && hapticOn) buzz(se)
    }

    fun release() = pool.release()
}
