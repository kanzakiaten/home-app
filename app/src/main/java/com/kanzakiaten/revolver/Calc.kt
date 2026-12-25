package com.kanzakiaten.revolver

import java.math.BigDecimal
import java.math.MathContext
import java.text.Normalizer

// 検索欄に式を打つと答えを出す。式でなければ null
object Calc {
    fun eval(input: String): String? {
        val s = Normalizer.normalize(input, Normalizer.Form.NFKC)
            .replace('×', '*').replace('x', '*').replace('÷', '/').replace('ー', '-').replace('−', '-')
            .replace(",", "").replace(" ", "").trimEnd('=')
        if (s.isEmpty() || s.length > 60) return null
        if (s.any { it !in "0123456789.+-*/()%" } || s.none { it.isDigit() }) return null
        // 数字だけ・符号付きの数だけのときは計算とみなさない
        if (s.drop(1).none { it in "+-*/%" }) return null
        return try {
            val p = P(s)
            val v = p.sum()
            if (p.i != s.length) null else format(v)
        } catch (_: Exception) {
            null
        }
    }

    private fun format(v: BigDecimal): String {
        val r = v.round(MathContext(12)).stripTrailingZeros().toPlainString()
        val neg = r.startsWith("-")
        val body = r.removePrefix("-")
        val int = body.substringBefore('.')
        val frac = body.substringAfter('.', "")
        val g = int.reversed().chunked(3).joinToString(",").reversed()
        return (if (neg) "-" else "") + g + if (frac.isEmpty()) "" else ".$frac"
    }

    private class P(val s: String) {
        var i = 0
        private var depth = 0
        fun sum(): BigDecimal {
            var a = mul()
            while (i < s.length && s[i] in "+-") { val o = s[i++]; val b = mul(); a = if (o == '+') a + b else a - b }
            return a
        }
        private fun mul(): BigDecimal {
            var a = unary()
            while (i < s.length && s[i] in "*/") {
                val o = s[i++]
                val b = unary()
                a = if (o == '*') a.multiply(b, MathContext.DECIMAL64) else a.divide(b, MathContext.DECIMAL64)
            }
            return a
        }
        private fun unary(): BigDecimal {
            if (s[i] == '-') { i++; return unary().negate() }
            if (s[i] == '+') { i++; return unary() }
            var v: BigDecimal
            if (s[i] == '(') {
                check(++depth < 20)
                i++; v = sum(); check(s[i] == ')'); i++
            } else {
                val b = i
                while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
                v = BigDecimal(s.substring(b, i))
            }
            while (i < s.length && s[i] == '%') { i++; v = v.divide(BigDecimal(100), MathContext.DECIMAL64) }
            return v
        }
    }
}
