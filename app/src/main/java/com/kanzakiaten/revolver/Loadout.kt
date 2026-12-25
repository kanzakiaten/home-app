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

    // ジャンル分けのルールを作り直した版。古い振り分けは一度だけ作り直す
    fun needsRegroup(): Boolean = prefs.getInt("groups_ver", 1) < 2
    fun markRegrouped() { prefs.edit().putInt("groups_ver", 2).apply() }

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
        val DEFAULT_NAMES = listOf("メイン", "SNS・連絡", "動画・音楽", "写真", "ゲーム", "買い物・決済", "地図・移動", "ニュース・読書", "仕事", "ツール・暮らし")

        // ジャンル番号 → シリンダー番号
        fun groupOfGenre(genre: Int): Int = when (genre) {
            0 -> 1
            1, 2 -> 2
            3 -> 3
            4 -> 4
            5 -> 5
            6 -> 6
            7 -> 7
            8 -> 8
            else -> 9
        }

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

        // 並び替えや名前変更をした後でも、名前と中身がずれないように振り分け直す
        fun resort(apps: List<AppEntry>, current: List<Group>): List<Group> {
            val mainAt = current.indexOfFirst { it.name == DEFAULT_NAMES[0] }.let { if (it < 0) 0 else it }
            val fresh = defaults(apps, current[mainAt].slots)
            val place = arrayOfNulls<Int>(GROUPS) // 今の位置 → 新しい中身の番号
            place[mainAt] = 0
            for (g in 1 until GROUPS) {
                val at = current.indices.firstOrNull { place[it] == null && current[it].name == DEFAULT_NAMES[g] }
                if (at != null) place[at] = g
            }
            val rest = (0 until GROUPS).filter { it !in place }.toMutableList()
            return current.mapIndexed { i, g -> Group(g.name, fresh[place[i] ?: rest.removeAt(0)].slots) }
        }

        fun defaults(all: List<AppEntry>, main: List<String?>?): List<Group> {
            val apps = all.filter { it.shortcut == null && it.key !in Hidden.keys.value }
            val first = main ?: mainDefaults(apps)
            val used = HashSet<String>(first.filterNotNull())
            val groups = MutableList(GROUPS) { g -> Group(DEFAULT_NAMES[g], List(CHAMBERS) { null }) }
            groups[0] = Group(DEFAULT_NAMES[0], first)
            val byGroup = apps.filter { it.key !in used }
                .groupBy { groupOfGenre(Genres.of(it)) }
            for (g in 1 until GROUPS) {
                val pick = (byGroup[g] ?: emptyList()).sortedByDescending { it.custom }.take(CHAMBERS)
                groups[g] = Group(DEFAULT_NAMES[g], List(CHAMBERS) { i -> pick.getOrNull(i)?.key })
            }
            return groups
        }
    }
}
