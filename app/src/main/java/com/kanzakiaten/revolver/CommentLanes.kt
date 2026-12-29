package com.kanzakiaten.revolver

// 流れるコメントの段の割り当て。前のコメントに重ならず、追いつかない段を選ぶ
class CommentLanes(count: Int) {
    class Run(val width: Float, val start: Long, val duration: Long) {
        // 画面幅 w のときの左端の位置
        fun x(w: Float, now: Long) = w - (w + width) * (now - start) / duration.toFloat()
        val end get() = start + duration
    }

    private val last = arrayOfNulls<Run>(count)

    companion object {
        // 長い文ほど少しゆっくり流して読めるようにする
        fun duration(width: Float, w: Float): Long = 5200L + (900 * (width / w).coerceAtMost(4f)).toLong()
    }

    // 入れられる段が無ければ null（次のコマでまた試す）
    fun place(width: Float, w: Float, gap: Float, now: Long): Pair<Int, Run>? {
        val run = Run(width, now, duration(width, w))
        val lane = last.indices.firstOrNull { i ->
            val p = last[i] ?: return@firstOrNull true
            if (p.end <= now) return@firstOrNull true
            val tailClear = p.x(w, now) + p.width < w - gap
            // 前のコメントが消える瞬間に、自分の先頭がまだ左端に届いていないこと
            val noCatchUp = run.x(w, p.end) >= gap
            tailClear && noCatchUp
        } ?: return null
        last[lane] = run
        return lane to run
    }
}
