package com.kanzakiaten.revolver

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class Track(val title: String, val artist: String, val packageName: String, val playing: Boolean)

// 再生中の音楽。通知バッジの許可があるときだけ使える
object NowPlaying {
    private val _track = MutableStateFlow<Track?>(null)
    val track: StateFlow<Track?> = _track
    private var manager: MediaSessionManager? = null
    private var controllers: List<MediaController> = emptyList()
    private var current: MediaController? = null

    private val cb = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = pick()
        override fun onMetadataChanged(metadata: MediaMetadata?) = pick()
        override fun onSessionDestroyed() = pick()
    }
    private val sessions = MediaSessionManager.OnActiveSessionsChangedListener { watch(it ?: emptyList()) }

    fun start(ctx: Context) {
        stop()
        val comp = ComponentName(ctx, BadgeService::class.java)
        try {
            val m = ctx.getSystemService(MediaSessionManager::class.java) ?: return
            val list = m.getActiveSessions(comp)
            m.addOnActiveSessionsChangedListener(sessions, comp)
            manager = m
            watch(list)
        } catch (_: SecurityException) {
            _track.value = null
        }
    }

    fun stop() {
        manager?.removeOnActiveSessionsChangedListener(sessions)
        manager = null
        controllers.forEach { it.unregisterCallback(cb) }
        controllers = emptyList()
    }

    private fun watch(list: List<MediaController>) {
        controllers.forEach { it.unregisterCallback(cb) }
        controllers = list
        list.forEach { it.registerCallback(cb) }
        pick()
    }

    private fun isPlaying(c: MediaController) =
        c.playbackState?.state == PlaybackState.STATE_PLAYING || c.playbackState?.state == PlaybackState.STATE_BUFFERING

    // 止めてから10分たったものは出さない
    private fun recent(c: MediaController): Boolean {
        val s = c.playbackState ?: return false
        return s.state == PlaybackState.STATE_PAUSED && SystemClock.elapsedRealtime() - s.lastPositionUpdateTime < 10 * 60 * 1000L
    }

    private fun pick() {
        val c = controllers.firstOrNull { isPlaying(it) } ?: controllers.firstOrNull { recent(it) }
        current = c
        val md = c?.metadata
        val title = md?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
        _track.value = if (c == null || title.isNullOrBlank()) null else Track(
            title,
            md?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE) ?: "",
            c.packageName, isPlaying(c),
        )
    }

    fun toggle() { current?.let { if (isPlaying(it)) it.transportControls.pause() else it.transportControls.play() } }
    fun next() { current?.transportControls?.skipToNext() }
    fun prev() { current?.transportControls?.skipToPrevious() }
}

// ホームの再生バー。音楽が鳴っているときだけ名前パネルの上に出る
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlayerBar(sound: GunSound, iconOf: (String) -> ImageBitmap?, onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    val t by NowPlaying.track.collectAsState()
    val now = t ?: return
    val view = LocalView.current
    Row(
        modifier
            .width(304.dp).height(56.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xD90A0C0F))
            .border(1.dp, Line, RoundedCornerShape(14.dp))
            .padding(start = 8.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable { sound.play(GunSe.TAP, view); onOpen(now.packageName) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            iconOf(now.packageName)?.let { Image(it, null, Modifier.size(38.dp)) }
            Column(Modifier.padding(start = 8.dp)) {
                Text(now.title, color = Ivory, fontSize = 13.sp, maxLines = 1, softWrap = false, modifier = Modifier.basicMarquee())
                if (now.artist.isNotBlank()) Text(now.artist, color = Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        MediaButton("前の曲", { skip(false) }) { sound.play(GunSe.TICK, view); NowPlaying.prev() }
        MediaButton(if (now.playing) "一時停止" else "再生", { if (now.playing) pauseMark() else playMark() }) { sound.play(GunSe.LOCK, view); NowPlaying.toggle() }
        MediaButton("次の曲", { skip(true) }) { sound.play(GunSe.TICK, view); NowPlaying.next() }
    }
}

@Composable
private fun MediaButton(desc: String, draw: DrawScope.() -> Unit, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onClick).semantics { contentDescription = desc },
        contentAlignment = Alignment.Center,
    ) { Canvas(Modifier.size(18.dp)) { draw() } }
}

private fun DrawScope.tri(x0: Float, x1: Float) {
    val p = Path().apply {
        moveTo(x0, 0f); lineTo(x1, size.height / 2f); lineTo(x0, size.height); close()
    }
    drawPath(p, BrassLight)
}
private fun DrawScope.playMark() = tri(size.width * 0.12f, size.width)
private fun DrawScope.pauseMark() {
    val w = size.width * 0.3f
    drawRoundRect(BrassLight, Offset(size.width * 0.1f, 0f), Size(w, size.height), CornerRadius(w * 0.25f))
    drawRoundRect(BrassLight, Offset(size.width * 0.6f, 0f), Size(w, size.height), CornerRadius(w * 0.25f))
}
private fun DrawScope.skip(next: Boolean) {
    val bar = size.width * 0.16f
    if (next) {
        tri(0f, size.width - bar)
        drawRect(BrassLight, Offset(size.width - bar, 0f), Size(bar, size.height))
    } else {
        tri(size.width, bar)
        drawRect(BrassLight, Offset.Zero, Size(bar, size.height))
    }
}
