package com.kanzakiaten.revolver

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Xml
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale

data class NewsItem(val title: String, val source: String, val link: String, val time: String)

private val TOPICS = listOf(
    "トップ" to "https://news.google.com/rss?hl=ja&gl=JP&ceid=JP:ja",
    "国内" to "https://news.google.com/rss/headlines/section/topic/NATION?hl=ja&gl=JP&ceid=JP:ja",
    "テクノロジー" to "https://news.google.com/rss/headlines/section/topic/TECHNOLOGY?hl=ja&gl=JP&ceid=JP:ja",
    "エンタメ" to "https://news.google.com/rss/headlines/section/topic/ENTERTAINMENT?hl=ja&gl=JP&ceid=JP:ja",
    "スポーツ" to "https://news.google.com/rss/headlines/section/topic/SPORTS?hl=ja&gl=JP&ceid=JP:ja",
)

// 一度読んだ記事は覚えておき、開いた瞬間に出す（10分たったら裏で読み直す）
private object NewsCache {
    val items = HashMap<Int, List<NewsItem>>()
    val at = HashMap<Int, Long>()
    fun fresh(t: Int) = System.currentTimeMillis() - (at[t] ?: 0L) < 10 * 60 * 1000L
}

private suspend fun fetchNews(url: String): List<NewsItem> = withContext(Dispatchers.IO) {
    val conn = URL(url).openConnection() as HttpURLConnection
    conn.connectTimeout = 8000
    conn.readTimeout = 8000
    conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Android) RevolverLauncher")
    try {
        conn.inputStream.use { input ->
            val p = Xml.newPullParser()
            p.setInput(input, "UTF-8")
            val out = ArrayList<NewsItem>()
            var inItem = false
            var title = ""; var link = ""; var source = ""; var date = ""
            var tag = ""
            val inFmt = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US)
            val outFmt = SimpleDateFormat("M/d HH:mm", Locale.JAPAN)
            while (p.eventType != XmlPullParser.END_DOCUMENT) {
                when (p.eventType) {
                    XmlPullParser.START_TAG -> {
                        tag = p.name
                        if (tag == "item") { inItem = true; title = ""; link = ""; source = ""; date = "" }
                    }
                    XmlPullParser.TEXT -> if (inItem) {
                        val t = p.text ?: ""
                        when (tag) {
                            "title" -> title += t
                            "link" -> link += t
                            "source" -> source += t
                            "pubDate" -> date += t
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (p.name == "item") {
                            inItem = false
                            var clean = title.trim()
                            val src = source.trim()
                            if (src.isNotEmpty() && clean.endsWith(" - $src")) clean = clean.removeSuffix(" - $src")
                            val time = try { outFmt.format(inFmt.parse(date.trim())!!) } catch (_: Exception) { "" }
                            out += NewsItem(clean, src, link.trim(), time)
                        }
                        tag = ""
                    }
                }
                p.next()
            }
            out
        }
    } finally {
        conn.disconnect()
    }
}

private fun openUrl(ctx: Context, url: String) {
    try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
}

private fun openDiscover(ctx: Context) {
    val i = ctx.packageManager.getLaunchIntentForPackage("com.google.android.googlequicksearchbox")
    if (i != null) {
        try { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
    } else {
        openUrl(ctx, "https://news.google.com/?hl=ja&gl=JP&ceid=JP:ja")
    }
}

@Composable
fun NewsScreen(sound: GunSound, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val ctx = LocalContext.current
    val view = LocalView.current
    var topic by remember { mutableIntStateOf(0) }
    var items by remember { mutableStateOf(NewsCache.items[0] ?: emptyList()) }
    var state by remember { mutableStateOf(if (NewsCache.items[0] != null) "ok" else "loading") }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(topic, reload) {
        val t = topic
        val old = NewsCache.items[t]
        items = old ?: emptyList()
        state = if (old != null) "ok" else "loading"
        if (old != null && NewsCache.fresh(t)) return@LaunchedEffect
        val got = try { fetchNews(TOPICS[t].second) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { emptyList() }
        if (got.isNotEmpty()) {
            NewsCache.items[t] = got
            NewsCache.at[t] = System.currentTimeMillis()
            items = got
            state = "ok"
        } else if (old == null) state = "error"
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Bg)
            .pointerInput(Unit) {
                var dx = 0f
                detectHorizontalDragGestures(
                    onDragStart = { dx = 0f },
                    onDragEnd = { if (dx < -80.dp.toPx()) onBack() },
                ) { _, d -> dx += d }
            }
            .windowInsetsPadding(WindowInsets.systemBars)
            .padding(horizontal = 16.dp)
    ) {
        Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("号外", color = Brass, fontSize = 14.sp, fontFamily = DisplayFont, letterSpacing = 4.sp)
            Spacer(Modifier.weight(1f))
            Text(
                "Discoverで開く", color = Ivory, fontSize = 13.sp,
                modifier = Modifier.clip(RoundedCornerShape(20.dp)).border(1.dp, Color(0xFF3A3F47), RoundedCornerShape(20.dp))
                    .clickable { sound.play(GunSe.TAP, view); openDiscover(ctx) }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            )
            Text(
                "ホーム ›", color = Brass, fontSize = 15.sp,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onBack).padding(10.dp)
            )
        }
        Text("ニュース", color = Ivory, fontSize = 28.sp, fontFamily = DisplayFont)
        Row(
            Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp)
                .horizontalScroll(androidx.compose.foundation.rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            TOPICS.forEachIndexed { i, (name, _) ->
                val on = i == topic
                Text(
                    name, color = if (on) Color(0xFF14110B) else Ivory, fontSize = 12.sp,
                    maxLines = 1, softWrap = false,
                    modifier = Modifier.clip(RoundedCornerShape(16.dp))
                        .background(if (on) Brass else PanelBg)
                        .border(1.dp, if (on) Brass else Line, RoundedCornerShape(16.dp))
                        .clickable { if (!on) { topic = i; sound.play(GunSe.TICK, view) } }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (state) {
                "loading" -> Text("装填中…", color = Muted, fontSize = 14.sp, modifier = Modifier.align(Alignment.Center))
                "error" -> Text(
                    "再読み込み", color = Muted, fontSize = 14.sp,
                    modifier = Modifier.align(Alignment.Center).clickable { reload++ }.padding(12.dp)
                )
                else -> LazyColumn(
                    contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(items) { idx, n ->
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                .background(if (idx == 0) Color(0xFF1E1A12) else PanelBg)
                                .border(1.dp, if (idx == 0) Brass else Line, RoundedCornerShape(14.dp))
                                .clickable { sound.play(GunSe.SHOT, view); Progress.bump("news"); openUrl(ctx, n.link) }
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Text(
                                n.title, color = Ivory,
                                fontSize = if (idx == 0) 18.sp else 15.sp,
                                fontFamily = if (idx == 0) DisplayFont else BodyFont,
                                lineHeight = if (idx == 0) 25.sp else 21.sp,
                                maxLines = 3, overflow = TextOverflow.Ellipsis,
                            )
                            Row(Modifier.padding(top = 6.dp)) {
                                Text(n.source, color = Brass, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Text(n.time, color = Muted, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}
