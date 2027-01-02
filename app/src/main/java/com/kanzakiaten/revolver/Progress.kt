package com.kanzakiaten.revolver

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

// シリンダーの仕上げ。ランク・金弾・射的場で解放する
data class Finish(
    val name: String, val res: Int, val level: Int = 0, val gold: Int = 0, val score: Int = 0,
    val darkNumbers: Boolean = false,
)

val FINISHES = listOf(
    Finish("素地", R.drawable.cylinder),
    Finish("ガンブルー", R.drawable.cyl_blue, level = 3),
    Finish("真鍮", R.drawable.cyl_brass, level = 6, darkNumbers = true),
    Finish("黒染め", R.drawable.cyl_black, level = 10),
    Finish("深紅", R.drawable.cyl_red, score = 200),
    Finish("焼き入れ", R.drawable.cyl_heat, level = 15),
    Finish("翡翠", R.drawable.cyl_jade, gold = 10),
    Finish("ダマスカス", R.drawable.cyl_damascus, level = 22),
    Finish("純金", R.drawable.cyl_gold, gold = 30, darkNumbers = true),
    Finish("極光", R.drawable.cyl_aurora, level = 30, darkNumbers = true),
)

data class Mission(val id: String, val label: String, val goal: Int)

private val MISSION_POOL = listOf(
    Mission("gold", "金弾を3発見つける", 3),
    Mission("fire", "アプリを15回撃つ", 15),
    Mission("open", "シリンダーを4本開く", 4),
    Mission("spin", "思いきり5回まわす", 5),
    Mission("score", "射的場で100点", 100),
    Mission("combo", "射的場で8連続命中", 8),
    Mission("news", "ニュースを1本読む", 1),
)

sealed interface Reward {
    data class Banner(val text: String, val sub: String) : Reward
    data class Unlock(val finish: Int) : Reward
}

data class Stats(
    val xp: Int = 0,
    val shots: Int = 0,
    val gold: Int = 0,
    val best: Int = 0,
    val bestAuto: Int = 0,
    val days: Int = 0,
    val finish: Int = 0,
    val pending: Int = 0,          // 起動した回数のうち、まだ数えていない分
    // ここから下は日付が変わると作り直す
    val day: Long = 0,
    val shotXp: Int = 0,
    val playXp: Int = 0,
    val goldToday: Int = 0,
    val goldGroup: Int = -1,
    val goldKey: String = "",
    val prog: Map<String, Int> = emptyMap(),
    val done: Set<String> = emptySet(),
    val opened: Set<Int> = emptySet(),
)

object Progress {
    const val GOLD_PER_DAY = 3
    // 1日に数える起動は60回まで。必要以上に開いても得をしないようにする
    private const val SHOT_XP_CAP = 60
    private const val PLAY_XP_CAP = 30
    private const val MAX_LEVEL = 50

    private var appCtx: Context? = null
    private val _state = MutableStateFlow(Stats())
    val state: StateFlow<Stats> = _state
    private val _rewards = MutableStateFlow<List<Reward>>(emptyList())
    val rewards: StateFlow<List<Reward>> = _rewards
    var enabled = true

    fun need(level: Int) = 10 + 10 * level // level → level+1 に必要な点
    fun level(xp: Int): Int = split(xp).first
    // (ランク, そのランクでたまった点, 次までに必要な点)
    fun split(xp: Int): Triple<Int, Int, Int> {
        var l = 1
        var rest = xp
        while (l < MAX_LEVEL && rest >= need(l)) { rest -= need(l); l++ }
        return Triple(l, if (l == MAX_LEVEL) need(l) else rest, need(l))
    }
    fun title(level: Int) = when {
        level >= 40 -> "伝説"
        level >= 30 -> "達人"
        level >= 22 -> "名手"
        level >= 15 -> "狙撃手"
        level >= 10 -> "早撃ち"
        level >= 5 -> "射手"
        else -> "見習い"
    }

    fun missions(day: Long): List<Mission> = MISSION_POOL.shuffled(java.util.Random(day * 7919L)).take(3)
    fun unlocked(f: Finish, s: Stats) = level(s.xp) >= f.level && s.gold >= f.gold && s.best >= f.score

    fun init(ctx: Context) {
        appCtx = ctx.applicationContext
        _state.value = rolled(load())
    }

    private fun today() = LocalDate.now().toEpochDay()

    private fun rolled(s: Stats): Stats {
        val t = today()
        if (s.day == t) return s
        return s.copy(
            day = t, days = s.days + 1, shotXp = 0, playXp = 0, goldToday = 0, goldGroup = -1, goldKey = "",
            prog = emptyMap(), done = emptySet(), opened = emptySet(),
        )
    }

    private fun commit(next: Stats, extra: List<Reward> = emptyList()) {
        val old = _state.value
        var n = next
        val out = ArrayList(extra)
        for (m in missions(n.day)) {
            if (m.id !in n.done && (n.prog[m.id] ?: 0) >= m.goal) {
                n = n.copy(done = n.done + m.id, xp = n.xp + 15)
                out += Reward.Banner(m.label, "任務完了 +15")
            }
        }
        if (n.done.size == 3 && "all" !in n.done) {
            n = n.copy(done = n.done + "all", xp = n.xp + 20)
            out += Reward.Banner("本日の任務 すべて完了", "+20")
        }
        val l0 = level(old.xp)
        val l1 = level(n.xp)
        if (l1 > l0) out += Reward.Banner("Lv.$l1  ${title(l1)}", if (title(l1) != title(l0)) "昇格" else "ランクアップ")
        FINISHES.forEachIndexed { i, f -> if (!unlocked(f, old) && unlocked(f, n)) out += Reward.Unlock(i) }
        _state.value = n
        save(n)
        if (enabled && out.isNotEmpty()) _rewards.value = _rewards.value + out
    }

    fun consumeReward() { _rewards.value = _rewards.value.drop(1) }

    // アプリを起動した。数えるのはホームに戻ってきたとき（戻る楽しみにする）
    fun shot() {
        val s = rolled(_state.value)
        val n = s.copy(pending = s.pending + 1)
        _state.value = n
        save(n)
    }

    fun flush() {
        val s = rolled(_state.value)
        if (s.pending == 0) {
            if (s != _state.value) commit(s)
            return
        }
        val gain = minOf(s.pending, SHOT_XP_CAP - s.shotXp).coerceAtLeast(0)
        commit(
            s.copy(
                pending = 0, shots = s.shots + s.pending, xp = s.xp + gain, shotXp = s.shotXp + gain,
                prog = s.prog + ("fire" to (s.prog["fire"] ?: 0) + s.pending),
            )
        )
    }

    fun bump(id: String) {
        val s = rolled(_state.value)
        commit(s.copy(prog = s.prog + (id to (s.prog[id] ?: 0) + 1)))
    }

    fun opened(group: Int) {
        val s = rolled(_state.value)
        if (group in s.opened) return
        val o = s.opened + group
        commit(s.copy(opened = o, prog = s.prog + ("open" to o.size)))
    }

    // 金弾の隠し場所を決める。いまの場所のアプリが外されていたら置き直す
    fun placeGold(groups: List<Group>, exists: (String) -> Boolean) {
        val s = rolled(_state.value)
        if (s.goldToday >= GOLD_PER_DAY) return
        if (s.goldKey.isNotEmpty() && groups.getOrNull(s.goldGroup)?.slots?.contains(s.goldKey) == true && exists(s.goldKey)) return
        val spots = groups.flatMapIndexed { g, grp -> grp.slots.filterNotNull().filter(exists).map { g to it } }
        // 同じシリンダーばかりにならないよう、先にシリンダーを選ぶ
        val g = spots.map { it.first }.distinct().filter { it != s.goldGroup }.ifEmpty { spots.map { it.first }.distinct() }.randomOrNull() ?: return
        val key = spots.filter { it.first == g }.random().second
        val n = s.copy(goldGroup = g, goldKey = key)
        _state.value = n
        save(n)
    }

    fun takeGold() {
        val s = rolled(_state.value)
        if (s.goldKey.isEmpty()) return
        commit(
            s.copy(
                gold = s.gold + 1, goldToday = s.goldToday + 1, goldKey = "", xp = s.xp + 10,
                prog = s.prog + ("gold" to (s.prog["gold"] ?: 0) + 1),
            ),
            listOf(Reward.Banner("金弾", "+10　${s.goldToday + 1}/$GOLD_PER_DAY")),
        )
    }

    // 射的場の結果。もらった点を返す
    fun played(score: Int, combo: Int): Int {
        val s = rolled(_state.value)
        val gain = minOf(score / 10, PLAY_XP_CAP - s.playXp).coerceAtLeast(0)
        commit(
            s.copy(
                xp = s.xp + gain, playXp = s.playXp + gain, best = maxOf(s.best, score),
                prog = s.prog + ("score" to maxOf(s.prog["score"] ?: 0, score)) + ("combo" to maxOf(s.prog["combo"] ?: 0, combo)),
            )
        )
        return gain
    }

    // マシンガンの結果。点の桁が違うので、記録とランクの点は別に計算する
    fun playedAuto(score: Int): Int {
        val s = rolled(_state.value)
        val gain = minOf(score / 60, PLAY_XP_CAP - s.playXp).coerceAtLeast(0)
        commit(s.copy(xp = s.xp + gain, playXp = s.playXp + gain, bestAuto = maxOf(s.bestAuto, score)))
        return gain
    }

    fun equip(i: Int) {
        val s = _state.value
        if (i !in FINISHES.indices || !unlocked(FINISHES[i], s)) return
        _state.value = s.copy(finish = i)
        save(_state.value)
    }

    fun finishRes(ctx: Context): Int =
        FINISHES.getOrElse(ctx.getSharedPreferences("progress", Context.MODE_PRIVATE).getInt("finish", 0)) { FINISHES[0] }.res

    private fun prefs() = appCtx?.getSharedPreferences("progress", Context.MODE_PRIVATE)

    private fun save(s: Stats) {
        val o = JSONObject()
            .put("xp", s.xp).put("shots", s.shots).put("gold", s.gold).put("best", s.best).put("bestAuto", s.bestAuto).put("days", s.days)
            .put("finish", s.finish).put("pending", s.pending).put("day", s.day).put("shotXp", s.shotXp).put("playXp", s.playXp)
            .put("goldToday", s.goldToday).put("goldGroup", s.goldGroup).put("goldKey", s.goldKey)
            .put("prog", JSONObject().also { p -> s.prog.forEach { (k, v) -> p.put(k, v) } })
            .put("done", JSONArray(s.done.toList())).put("opened", JSONArray(s.opened.toList()))
        prefs()?.edit()?.putString("v1", o.toString())?.putInt("finish", s.finish)?.apply()
    }

    private fun load(): Stats = try {
        val o = JSONObject(prefs()?.getString("v1", null) ?: "{}")
        val p = o.optJSONObject("prog") ?: JSONObject()
        val d = o.optJSONArray("done") ?: JSONArray()
        val op = o.optJSONArray("opened") ?: JSONArray()
        Stats(
            xp = o.optInt("xp"), shots = o.optInt("shots"), gold = o.optInt("gold"), best = o.optInt("best"), bestAuto = o.optInt("bestAuto"), days = o.optInt("days"),
            finish = o.optInt("finish").coerceIn(FINISHES.indices), pending = o.optInt("pending"), day = o.optLong("day"),
            shotXp = o.optInt("shotXp"), playXp = o.optInt("playXp"),
            goldToday = o.optInt("goldToday"), goldGroup = o.optInt("goldGroup", -1), goldKey = o.optString("goldKey"),
            prog = p.keys().asSequence().associateWith { p.getInt(it) },
            done = (0 until d.length()).map { d.getString(it) }.toSet(),
            opened = (0 until op.length()).map { op.getInt(it) }.toSet(),
        )
    } catch (_: Exception) {
        Stats()
    }
}
