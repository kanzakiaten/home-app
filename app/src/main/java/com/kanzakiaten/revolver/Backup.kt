package com.kanzakiaten.revolver

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

// 一覧から隠したアプリ
object Hidden {
    private val _keys = MutableStateFlow<Set<String>>(emptySet())
    val keys: StateFlow<Set<String>> = _keys
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("hidden", Context.MODE_PRIVATE)
    fun init(ctx: Context) { _keys.value = prefs(ctx).getStringSet("keys", emptySet())?.toSet() ?: emptySet() }
    fun set(ctx: Context, key: String, hide: Boolean) {
        _keys.value = if (hide) _keys.value + key else _keys.value - key
        prefs(ctx).edit().putStringSet("keys", _keys.value).apply()
    }
}

// 配置・設定・記録をまとめて1つのファイルに書き出す。ウィジェットは端末ごとの番号なので含めない
object Backup {
    private val FILES = listOf("settings", "loadout", "genres", "parts", "usage", "progress", "hidden")

    fun write(ctx: Context, uri: Uri): Boolean = try {
        val root = JSONObject().put("app", "revolver").put("version", 1)
        for (f in FILES) {
            val o = JSONObject()
            ctx.getSharedPreferences(f, Context.MODE_PRIVATE).all.forEach { (k, v) ->
                when (v) {
                    is Boolean -> o.put(k, JSONObject().put("b", v))
                    is Int -> o.put(k, JSONObject().put("i", v))
                    is Long -> o.put(k, JSONObject().put("l", v))
                    is Float -> o.put(k, JSONObject().put("f", v.toDouble()))
                    is String -> o.put(k, JSONObject().put("s", v))
                    is Set<*> -> o.put(k, JSONObject().put("t", org.json.JSONArray(v.toList())))
                }
            }
            root.put(f, o)
        }
        ctx.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(root.toString().toByteArray()) }
        true
    } catch (_: Exception) {
        false
    }

    @android.annotation.SuppressLint("ApplySharedPref")
    fun read(ctx: Context, uri: Uri): Boolean = try {
        val root = JSONObject(ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() })
        check(root.optString("app") == "revolver")
        for (f in FILES) {
            val o = root.optJSONObject(f) ?: continue
            val e = ctx.getSharedPreferences(f, Context.MODE_PRIVATE).edit().clear()
            for (k in o.keys()) {
                val v = o.getJSONObject(k)
                when {
                    v.has("b") -> e.putBoolean(k, v.getBoolean("b"))
                    v.has("i") -> e.putInt(k, v.getInt("i"))
                    v.has("l") -> e.putLong(k, v.getLong("l"))
                    v.has("f") -> e.putFloat(k, v.getDouble("f").toFloat())
                    v.has("s") -> e.putString(k, v.getString("s"))
                    v.has("t") -> v.getJSONArray("t").let { a -> e.putStringSet(k, (0 until a.length()).map { a.getString(it) }.toSet()) }
                }
            }
            e.commit()
        }
        true
    } catch (_: Exception) {
        false
    }
}
