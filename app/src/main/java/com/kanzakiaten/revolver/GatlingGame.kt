package com.kanzakiaten.revolver

import kotlin.math.hypot

// マシンガンの射的の中身（画面に依存しない）。押している間だけ撃ち続け、撃ちすぎると過熱する
class GatlingGame(val w: Float, val h: Float, seed: Long = System.nanoTime()) {
    enum class Kind(val hp: Int, val size: Float, val points: Int) {
        PLATE(2, 0.078f, 10), IRON(9, 0.118f, 50), GOLD(4, 0.07f, 60)
    }
    class Mob(val kind: Kind, var x: Float, var y: Float, var vx: Float, var vy: Float, val r: Float) {
        var hp = kind.hp
        var hitAt = -1f
        var turn = 0f
    }
    sealed interface Event
    data class Shot(val x: Float, val y: Float, val hit: Kind?) : Event
    data class Break(val x: Float, val y: Float, val r: Float, val kind: Kind, val points: Int) : Event
    data object Overheat : Event
    data object Cooled : Event
    data object Finish : Event

    companion object {
        const val RUN = 30f
        const val INTERVAL = 0.07f
        private const val HEAT_PER_SHOT = 0.024f
        private const val COOL = 0.5f
        private const val JAM = 1.5f
        private const val CHAIN = 1.6f // この秒数のあいだ壊せないと連鎖が切れる
        fun multi(combo: Int) = (1 + combo / 5).coerceAtMost(4)
    }

    private val rnd = java.util.Random(seed)
    val mobs = ArrayList<Mob>()
    var now = 0f; private set
    var startAt = -1f; private set
    var over = false; private set
    var overAt = 0f; private set
    var score = 0; private set
    var combo = 0; private set
    var maxCombo = 0; private set
    var heat = 0f; private set
    var jamUntil = -1f; private set
    var shots = 0; private set
    var lastShot = -10f; private set
    var firing = false
    var aimX = w / 2; var aimY = h * 0.4f
    private var acc = INTERVAL
    private var chainAt = 0f
    private var nextPlate = 0.2f
    private var nextIron = 3f
    private var goldDone = 0

    val jammed get() = now < jamUntil
    val left get() = if (startAt < 0f) 1f else (1f - (now - startAt) / RUN).coerceIn(0f, 1f)

    fun step(dt: Float): List<Event> {
        val out = ArrayList<Event>()
        val wasJam = jammed
        now += dt
        if (wasJam && !jammed) { heat = 0.3f; out += Cooled }
        val e = if (startAt < 0f) 0f else now - startAt
        move(dt)
        if (over) return out
        spawn(e)
        if (firing && !jammed) {
            acc += dt
            while (acc >= INTERVAL && !jammed) { acc -= INTERVAL; shoot(out) }
        } else {
            acc = INTERVAL // 次に触れた瞬間の1発目をすぐ出す
            if (!jammed && now - lastShot > 0.12f) heat = (heat - COOL * dt).coerceAtLeast(0f)
        }
        if (combo > 0 && now - chainAt > CHAIN) combo = 0
        if (startAt >= 0f && now - startAt >= RUN) { over = true; overAt = now; firing = false; out += Finish }
        return out
    }

    private fun move(dt: Float) {
        val g = h * 0.55f
        for (m in mobs) {
            m.x += m.vx * dt
            m.y += m.vy * dt
            if (m.kind == Kind.PLATE) m.vy += g * dt
            m.turn += dt * (if (m.vx > 0) 200f else -200f)
        }
        mobs.removeAll { it.x < -it.r * 2 || it.x > w + it.r * 2 || it.y > h * 0.76f }
    }

    private fun spawn(e: Float) {
        val p = (e / RUN).coerceIn(0f, 1f)
        if (now >= nextPlate) {
            nextPlate = now + (0.72f - 0.4f * p) * (0.75f + rnd.nextFloat() * 0.5f)
            // 左右の下から、弧を描いて飛ぶ皿
            val dir = if (rnd.nextBoolean()) 1f else -1f
            val r = w * Kind.PLATE.size
            mobs += Mob(
                Kind.PLATE, if (dir > 0) -r else w + r, h * (0.46f + rnd.nextFloat() * 0.14f),
                dir * w * (0.42f + rnd.nextFloat() * 0.3f) * (1f + 0.25f * p), -h * (0.34f + rnd.nextFloat() * 0.22f), r,
            )
        }
        if (startAt < 0f) return
        if (e >= nextIron) {
            nextIron = e + 4.6f - 1.6f * p
            val dir = if (rnd.nextBoolean()) 1f else -1f
            val r = w * Kind.IRON.size
            mobs += Mob(Kind.IRON, if (dir > 0) -r else w + r, h * (0.2f + rnd.nextFloat() * 0.3f), dir * w * 0.24f, 0f, r)
        }
        if (goldDone < 3 && e >= 7f + goldDone * 8f) {
            goldDone++
            val dir = if (rnd.nextBoolean()) 1f else -1f
            val r = w * Kind.GOLD.size
            mobs += Mob(Kind.GOLD, if (dir > 0) -r else w + r, h * (0.17f + rnd.nextFloat() * 0.1f), dir * w * 0.52f, 0f, r)
        }
    }

    private fun shoot(out: MutableList<Event>) {
        if (startAt < 0f) { startAt = now; chainAt = now }
        shots++
        lastShot = now
        val spread = w * (0.014f + 0.045f * heat)
        val x = aimX + rnd.nextGaussian().toFloat() * spread * 0.6f
        val y = aimY + rnd.nextGaussian().toFloat() * spread * 0.6f
        val m = mobs.filter { hypot(it.x - x, it.y - y) <= it.r * 1.12f }.minByOrNull { hypot(it.x - x, it.y - y) }
        out += Shot(x, y, m?.kind)
        if (m != null) {
            m.hp--
            m.hitAt = now
            score++
            if (m.hp <= 0) {
                mobs.remove(m)
                combo++
                chainAt = now
                if (combo > maxCombo) maxCombo = combo
                val pts = m.kind.points * multi(combo)
                score += pts
                out += Break(m.x, m.y, m.r, m.kind, pts)
            }
        }
        heat += HEAT_PER_SHOT
        if (heat >= 1f) { heat = 1f; jamUntil = now + JAM; out += Overheat }
    }
}
