package com.kanzakiaten.revolver

import android.content.Context
import android.content.pm.ApplicationInfo
import org.json.JSONArray
import org.json.JSONObject

const val CHAMBERS = 10
const val GROUPS = 10

data class Group(val name: String, val slots: List<String?>)

class Loadout(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("loadout", Context.MODE_PRIVATE)

    fun loadGroups(): List<Group>? {
        val raw = prefs.getString("groups_v1", null) ?: return null
        return try {
            val arr = JSONArray(raw)
            List(GROUPS) { g ->
                val o = arr.optJSONObject(g)
                val name = o?.optString("name") ?: DEFAULT_NAMES[g]
                val sa = o?.optJSONArray("slots")
                Group(name.ifBlank { DEFAULT_NAMES[g] }, List(CHAMBERS) { i ->
                    sa?.optString(i, "")?.takeIf { it.isNotEmpty() }
                })
            }
        } catch (_: Exception) {
            null
        }
    }

    fun saveGroups(groups: List<Group>) {
        val arr = JSONArray()
        groups.forEach { g ->
            arr.put(JSONObject().apply {
                put("name", g.name)
                put("slots", JSONArray().apply { g.slots.forEach { put(it ?: "") } })
            })
        }
        prefs.edit().putString("groups_v1", arr.toString()).apply()
    }

    // 旧バージョン(1シリンダー)の装填内容
    fun legacySlots(): List<String?>? {
        val raw = prefs.getString("slots", null) ?: return null
        val parts = raw.split("\n")
        return List(CHAMBERS) { i -> parts.getOrNull(i)?.takeIf { it.isNotEmpty() } }
    }

    companion object {
        val DEFAULT_NAMES = listOf("メイン", "SNS", "動画", "音楽", "写真", "地図・移動", "仕事", "ニュース", "ゲーム", "その他")
        private val GROUP_CATEGORY = mapOf(
            1 to ApplicationInfo.CATEGORY_SOCIAL,
            2 to ApplicationInfo.CATEGORY_VIDEO,
            3 to ApplicationInfo.CATEGORY_AUDIO,
            4 to ApplicationInfo.CATEGORY_IMAGE,
            5 to ApplicationInfo.CATEGORY_MAPS,
            6 to ApplicationInfo.CATEGORY_PRODUCTIVITY,
            7 to ApplicationInfo.CATEGORY_NEWS,
            8 to ApplicationInfo.CATEGORY_GAME,
        )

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

        private fun mainDefaults(apps: List<AppEntry>): List<String?> {
            val used = HashSet<String>()
            val slots = MutableList<String?>(CHAMBERS) { null }
            preferred.forEachIndexed { i, pkgs ->
                val hit = pkgs.firstNotNullOfOrNull { p -> apps.firstOrNull { it.packageName == p && it.key !in used } }
                if (hit != null) { slots[i] = hit.key; used += hit.key }
            }
            val fill = (apps.filter { it.custom } + apps).filter { it.key !in used }.distinctBy { it.key }.iterator()
            for (i in 0 until CHAMBERS) {
                if (slots[i] == null && fill.hasNext()) { val a = fill.next(); slots[i] = a.key; used += a.key }
            }
            return slots
        }

        fun defaults(apps: List<AppEntry>, main: List<String?>?): List<Group> {
            val first = main ?: mainDefaults(apps)
            val used = HashSet<String>(first.filterNotNull())
            val groups = MutableList(GROUPS) { g -> Group(DEFAULT_NAMES[g], List(CHAMBERS) { null }) }
            groups[0] = Group(DEFAULT_NAMES[0], first)
            for (g in 1 until GROUPS - 1) {
                val cat = GROUP_CATEGORY[g] ?: continue
                val pick = apps.filter { it.category == cat && it.key !in used }
                    .sortedByDescending { it.custom }.take(CHAMBERS)
                pick.forEach { used += it.key }
                groups[g] = Group(DEFAULT_NAMES[g], List(CHAMBERS) { i -> pick.getOrNull(i)?.key })
            }
            val rest = apps.filter { it.key !in used }.sortedByDescending { it.custom }.take(CHAMBERS)
            groups[GROUPS - 1] = Group(DEFAULT_NAMES[GROUPS - 1], List(CHAMBERS) { i -> rest.getOrNull(i)?.key })
            return groups
        }
    }
}
