package com.kanzakiaten.revolver

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock

class Prefs(ctx: Context) {
    private val p = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)
    var soundOn: Boolean
        get() = p.getBoolean("sound", true)
        set(v) = p.edit().putBoolean("sound", v).apply()
    var hapticOn: Boolean
        get() = p.getBoolean("haptic", true)
        set(v) = p.edit().putBoolean("haptic", v).apply()
    var gunOn: Boolean
        get() = p.getBoolean("gun", true)
        set(v) = p.edit().putBoolean("gun", v).apply()
    var shakeOn: Boolean
        get() = p.getBoolean("shake", true)
        set(v) = p.edit().putBoolean("shake", v).apply()
    // 射的場で使う銃（true = マシンガン）
    var rangeAuto: Boolean
        get() = p.getBoolean("range_auto", false)
        set(v) = p.edit().putBoolean("range_auto", v).apply()
    // 構えて撃つときに連射する
    var autoGun: Boolean
        get() = p.getBoolean("auto_gun", false)
        set(v) = p.edit().putBoolean("auto_gun", v).apply()
    var comments: Boolean
        get() = p.getBoolean("comments", false)
        set(v) = p.edit().putBoolean("comments", v).apply()
    var commentBody: Boolean
        get() = p.getBoolean("comment_body", true)
        set(v) = p.edit().putBoolean("comment_body", v).apply()
    // 流す位置。標準のポップアップ（画面の上端）に重ならない「中」が初期値
    var commentPlace: Int
        get() = p.getInt("comment_place", 1).coerceIn(0, 2)
        set(v) = p.edit().putInt("comment_place", v).apply()
    // 最近コメントとして流したアプリ（標準のポップアップを切る画面で使う）
    val commentApps: Set<String> get() = p.getStringSet("comment_apps", emptySet()) ?: emptySet()
    fun addCommentApp(pkg: String) {
        val s = commentApps
        if (pkg !in s) p.edit().putStringSet("comment_apps", s + pkg).apply()
    }
    var commentSize: Int
        get() = p.getInt("comment_size", 1).coerceIn(0, 2)
        set(v) = p.edit().putInt("comment_size", v).apply()
    var quickDraw: Boolean
        get() = p.getBoolean("quick_draw", false)
        set(v) = p.edit().putBoolean("quick_draw", v).apply()
    var quickHeight: Int
        get() = p.getInt("quick_height", 1).coerceIn(0, 2)
        set(v) = p.edit().putInt("quick_height", v).apply()
    var showEvent: Boolean
        get() = p.getBoolean("show_event", false)
        set(v) = p.edit().putBoolean("show_event", v).apply()
    var rewards: Boolean
        get() = p.getBoolean("rewards", true)
        set(v) = p.edit().putBoolean("rewards", v).apply()
    var startMain: Boolean
        get() = p.getBoolean("start_main", false)
        set(v) = p.edit().putBoolean("start_main", v).apply()
    var oneTap: Boolean
        get() = p.getBoolean("one_tap", false)
        set(v) = p.edit().putBoolean("one_tap", v).apply()
    var loudShot: Boolean
        get() = p.getBoolean("loud", false)
        set(v) = p.edit().putBoolean("loud", v).apply()
}

object SystemActions {
    @SuppressLint("WrongConstant")
    fun expandNotifications(ctx: Context) {
        try {
            val sb = ctx.getSystemService("statusbar") ?: return
            Class.forName("android.app.StatusBarManager").getMethod("expandNotificationsPanel").invoke(sb)
        } catch (_: Throwable) {
        }
    }

    fun open(ctx: Context, intent: Intent) = start(ctx, intent)

    private fun start(ctx: Context, intent: Intent) {
        try {
            ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Throwable) {
        }
    }

    fun webSearch(ctx: Context, q: String) =
        start(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(q.trim()))))

    fun storeSearch(ctx: Context, q: String) =
        start(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=" + Uri.encode(q.trim()) + "&c=apps")))

    fun openAlarms(ctx: Context) = start(ctx, Intent(AlarmClock.ACTION_SHOW_ALARMS))

    fun openCalendar(ctx: Context) =
        start(ctx, Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR))

    fun openHomeSettings(ctx: Context) = start(ctx, Intent(android.provider.Settings.ACTION_HOME_SETTINGS))

    fun uninstall(ctx: Context, pkg: String) =
        start(ctx, Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg")))
}
