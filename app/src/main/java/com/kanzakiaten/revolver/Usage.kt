package com.kanzakiaten.revolver

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import kotlin.math.pow

// よく使うアプリ。使うたびに+1、1週間で半分に薄れる点数で並べる（端末の中だけに保存）
object Usage {
    private const val HALF_LIFE_MS = 7f * 24 * 60 * 60 * 1000
    private data class U(val score: Float, val at: Long)

    private var data: Map<String, U> = emptyMap()
    private var appCtx: Context? = null
    private val _scores = MutableStateFlow<Map<String, Float>>(emptyMap())
    val scores: StateFlow<Map<String, Float>> = _scores

    private fun prefs() = appCtx?.getSharedPreferences("usage", Context.MODE_PRIVATE)
    private fun now(u: U, t: Long) = u.score * 0.5f.pow((t - u.at).coerceAtLeast(0L) / HALF_LIFE_MS)

    fun init(ctx: Context) {
        appCtx = ctx.applicationContext
        data = try {
            val o = JSONObject(prefs()?.getString("map", null) ?: "{}")
            o.keys().asSequence().associateWith { k ->
                val f = o.getString(k).split(',')
                U(f[0].toFloat(), f[1].toLong())
            }
        } catch (_: Exception) {
            emptyMap()
        }
        publish()
    }

    fun record(key: String) {
        val t = System.currentTimeMillis()
        val cur = data[key]?.let { now(it, t) } ?: 0f
        data = data + (key to U(cur + 1f, t))
        val o = JSONObject()
        data.forEach { (k, u) -> o.put(k, "${u.score},${u.at}") }
        prefs()?.edit()?.putString("map", o.toString())?.apply()
        publish()
    }

    private fun publish() {
        val t = System.currentTimeMillis()
        _scores.value = data.mapValues { now(it.value, t) }
    }
}
