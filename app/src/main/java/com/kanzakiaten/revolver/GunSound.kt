package com.kanzakiaten.revolver

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.view.HapticFeedbackConstants
import android.view.View

enum class GunSe(val res: Int, val volume: Float, val haptic: Int) {
    TICK(R.raw.cylinder_tick, 0.5f, HapticFeedbackConstants.CLOCK_TICK),
    LOCK(R.raw.cylinder_lock, 0.8f, HapticFeedbackConstants.VIRTUAL_KEY),
    COCK(R.raw.hammer_cock, 0.9f, HapticFeedbackConstants.LONG_PRESS),
    SHOT(R.raw.shot_suppressed, 0.9f, HapticFeedbackConstants.LONG_PRESS),
    SHOT_LOUD(R.raw.shot_loud, 0.8f, HapticFeedbackConstants.LONG_PRESS),
    DRY(R.raw.dry_fire, 0.8f, HapticFeedbackConstants.VIRTUAL_KEY),
    SWAP(R.raw.cylinder_swap, 0.8f, HapticFeedbackConstants.VIRTUAL_KEY),
    LOAD(R.raw.load_round, 0.8f, HapticFeedbackConstants.VIRTUAL_KEY),
    EJECT(R.raw.eject_casing, 0.7f, HapticFeedbackConstants.CLOCK_TICK),
    TAP(R.raw.ui_tap, 0.5f, HapticFeedbackConstants.KEYBOARD_TAP),
}

class GunSound(context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val pool: SoundPool = SoundPool.Builder()
        .setMaxStreams(6)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        ).build()
    private val ids: Map<GunSe, Int> = GunSe.entries.associateWith { pool.load(context, it.res, 1) }

    var soundOn = true
    var hapticOn = true
    var loudShot = false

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
