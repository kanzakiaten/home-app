package com.kanzakiaten.revolver

import android.content.res.Resources
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import java.util.concurrent.ConcurrentHashMap

// 背景やシリンダーの絵を一度だけ読み込んで使い回す（ホームに戻るたびの読み直しをなくす）
object Art {
    private val cache = ConcurrentHashMap<Int, ImageBitmap>()

    fun get(res: Resources, id: Int): ImageBitmap = cache.getOrPut(id) {
        decode(res, id)
    }

    private fun decode(res: Resources, id: Int) =
        BitmapFactory.decodeResource(res, id, BitmapFactory.Options().apply { inScaled = false }).asImageBitmap()

    // シリンダーは大きいので、いま装着している仕上げだけ持つ
    @Volatile private var cyl: Pair<Int, ImageBitmap>? = null
    fun cylinder(res: Resources, id: Int): ImageBitmap =
        cyl?.takeIf { it.first == id }?.second ?: decode(res, id).also { cyl = id to it }
}

@Composable
fun art(id: Int): ImageBitmap {
    val res = LocalContext.current.resources
    return remember(id) { Art.get(res, id) }
}

// 装着中の仕上げのシリンダー
@Composable
fun cylinderArt(): ImageBitmap {
    val res = LocalContext.current.resources
    val s by Progress.state.collectAsState()
    val id = FINISHES[s.finish].res
    return remember(id) { Art.cylinder(res, id) }
}
