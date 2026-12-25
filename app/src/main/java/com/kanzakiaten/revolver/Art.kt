package com.kanzakiaten.revolver

import android.content.res.Resources
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import java.util.concurrent.ConcurrentHashMap

// 背景やシリンダーの絵を一度だけ読み込んで使い回す（ホームに戻るたびの読み直しをなくす）
object Art {
    private val cache = ConcurrentHashMap<Int, ImageBitmap>()

    fun get(res: Resources, id: Int): ImageBitmap = cache.getOrPut(id) {
        BitmapFactory.decodeResource(res, id, BitmapFactory.Options().apply { inScaled = false }).asImageBitmap()
    }
}

@Composable
fun art(id: Int): ImageBitmap {
    val res = LocalContext.current.resources
    return remember(id) { Art.get(res, id) }
}
