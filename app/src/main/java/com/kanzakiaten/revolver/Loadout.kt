package com.kanzakiaten.revolver

import android.content.Context

const val CHAMBERS = 10

class Loadout(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("loadout", Context.MODE_PRIVATE)

    fun load(): List<String?>? {
        val raw = prefs.getString("slots", null) ?: return null
        val parts = raw.split("\n")
        return List(CHAMBERS) { i -> parts.getOrNull(i)?.takeIf { it.isNotEmpty() } }
    }

    fun save(slots: List<String?>) {
        prefs.edit().putString("slots", slots.joinToString("\n") { it ?: "" }).apply()
    }

    companion object {
        private val preferred = listOf(
            listOf("jp.naver.line.android"),
            listOf("com.sec.android.app.camera"),
            listOf("com.google.android.youtube"),
            listOf("com.android.chrome", "com.sec.android.app.sbrowser"),
            listOf("com.google.android.apps.maps"),
            listOf("com.samsung.android.dialer", "com.google.android.dialer"),
            listOf("com.instagram.android"),
            listOf("com.twitter.android"),
            listOf("com.spotify.music", "com.google.android.apps.youtube.music"),
            listOf("com.android.settings"),
        )

        fun defaults(apps: List<AppEntry>): List<String?> {
            val used = HashSet<String>()
            val slots = MutableList<String?>(CHAMBERS) { null }
            preferred.forEachIndexed { i, pkgs ->
                val hit = pkgs.firstNotNullOfOrNull { p -> apps.firstOrNull { it.packageName == p && it.key !in used } }
                if (hit != null) { slots[i] = hit.key; used += hit.key }
            }
            val fill = (apps.filter { it.custom } + apps).filter { it.key !in used }.distinctBy { it.key }.iterator()
            for (i in 0 until CHAMBERS) {
                if (slots[i] == null && fill.hasNext()) {
                    val a = fill.next(); slots[i] = a.key; used += a.key
                }
            }
            return slots
        }
    }
}
