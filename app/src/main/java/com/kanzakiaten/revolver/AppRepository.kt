package com.kanzakiaten.revolver

import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.os.UserHandle
import android.os.UserManager
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext

data class AppEntry(
    val key: String,
    val label: String,
    val packageName: String,
    val component: ComponentName,
    val user: UserHandle,
    val icon: ImageBitmap,
    val custom: Boolean,
    val category: Int = -1,
    val installedAt: Long = 0L,
    // 固定したショートカット（Webページやトークなど）のとき
    val shortcut: android.content.pm.ShortcutInfo? = null,
)

// 通知の数はアプリ本体にだけ付ける
fun Map<String, Int>.of(a: AppEntry): Int = if (a.shortcut != null) 0 else this[a.packageName] ?: 0

class AppRepository(private val ctx: Context) {
    private val launcherApps = ctx.getSystemService(LauncherApps::class.java)
    private val userManager = ctx.getSystemService(UserManager::class.java)
    private val iconSize = 192

    suspend fun load(): List<AppEntry> = withContext(Dispatchers.Default) {
        val opts = BitmapFactory.Options().apply { inScaled = false }
        val base = BitmapFactory.decodeResource(ctx.resources, R.drawable.rv_frame_base, opts)
        val ring = BitmapFactory.decodeResource(ctx.resources, R.drawable.rv_frame_ring, opts)
        val cache = java.util.concurrent.ConcurrentHashMap<Int, ImageBitmap>()
        val dir = java.io.File(ctx.cacheDir, "icons_v1").apply { mkdirs() }
        val used = java.util.Collections.synchronizedSet(HashSet<String>())
        val jobs = ArrayList<kotlinx.coroutines.Deferred<AppEntry>>()
        for (user in userManager.userProfiles) {
            val serial = userManager.getSerialNumberForUser(user)
            for (info in launcherApps.getActivityList(null, user)) {
                val pkg = info.componentName.packageName
                if (pkg == ctx.packageName) continue
                jobs += async {
                val label = info.label?.toString() ?: pkg
                val res = RevolverIcons.find(pkg, label)
                val icon = if (res != null) {
                    cache.getOrPut(res) { decodeScaled(res, BitmapFactory.Options().apply { inScaled = false }).asImageBitmap() }
                } else {
                    cachedIcon(info, serial, dir, used) { composeIcon(info.getIcon(0), base, ring) }.asImageBitmap()
                }
                AppEntry(
                    key = info.componentName.flattenToString() + "#" + serial,
                    label = label,
                    packageName = pkg,
                    component = info.componentName,
                    user = user,
                    icon = icon,
                    custom = res != null,
                    category = info.applicationInfo?.category ?: -1,
                    installedAt = info.firstInstallTime,
                )
                }
            }
        }
        val apps = jobs.awaitAll()
        val result = (apps + pinned(apps, base, ring)).sortedBy { it.label.lowercase() }
        // 消えたアプリや古い版のアイコンを片づける
        dir.listFiles()?.forEach { if (it.name !in used) it.delete() }
        latest = result
        result
    }

    private val pinFlag = LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED

    private fun pinnedOf(pkg: String?, user: UserHandle): List<android.content.pm.ShortcutInfo> = try {
        if (!launcherApps.hasShortcutHostPermission()) emptyList()
        else launcherApps.getShortcuts(LauncherApps.ShortcutQuery().apply { if (pkg != null) setPackage(pkg) }.setQueryFlags(pinFlag), user) ?: emptyList()
    } catch (_: Exception) {
        emptyList()
    }

    private fun pinned(apps: List<AppEntry>, base: Bitmap, ring: Bitmap): List<AppEntry> =
        userManager.userProfiles.flatMap { user ->
            pinnedOf(null, user).mapNotNull { s ->
                val owner = apps.firstOrNull { it.packageName == s.`package` && it.user == user } ?: return@mapNotNull null
                val d = runCatching { launcherApps.getShortcutIconDrawable(s, ctx.resources.displayMetrics.densityDpi) }.getOrNull()
                AppEntry(
                    key = shortcutKey(ctx, s),
                    label = (s.shortLabel ?: s.longLabel ?: owner.label).toString(),
                    packageName = s.`package`,
                    component = owner.component,
                    user = user,
                    icon = if (d != null) composeIcon(d, base, ring).asImageBitmap() else owner.icon,
                    custom = false,
                    category = owner.category,
                    shortcut = s,
                )
            }
        }

    // pinShortcuts は「そのアプリの固定一覧」を丸ごと置き換えるので、今ある分も一緒に渡す
    fun pin(s: android.content.pm.ShortcutInfo): String? = try {
        val ids = pinnedOf(s.`package`, s.userHandle).map { it.id }
        launcherApps.pinShortcuts(s.`package`, (ids + s.id).distinct(), s.userHandle)
        shortcutKey(ctx, s)
    } catch (_: Exception) {
        null
    }

    fun unpin(app: AppEntry) {
        val s = app.shortcut ?: return
        try {
            launcherApps.pinShortcuts(s.`package`, pinnedOf(s.`package`, s.userHandle).map { it.id } - s.id, s.userHandle)
        } catch (_: Exception) {
        }
    }

    companion object {
        // 最後に読み込んだ一覧（クイックドローと共用）
        @Volatile var latest: List<AppEntry> = emptyList()

        fun shortcutKey(ctx: Context, s: android.content.pm.ShortcutInfo): String =
            "sc:" + s.`package` + "/" + s.id + "#" + ctx.getSystemService(UserManager::class.java).getSerialNumberForUser(s.userHandle)
    }

    // 枠付きアイコンは作るのに時間がかかるので保存しておく。
    // アプリが更新されると sourceDir が変わるので、そのとき作り直す
    private fun cachedIcon(
        info: LauncherActivityInfo, serial: Long, dir: java.io.File, used: MutableSet<String>, make: () -> Bitmap,
    ): Bitmap {
        val id = info.componentName.flattenToString() + "#" + serial + "#" + (info.applicationInfo?.sourceDir ?: "")
        val name = java.security.MessageDigest.getInstance("MD5").digest(id.toByteArray())
            .joinToString("") { "%02x".format(it) } + ".png"
        used += name
        val f = java.io.File(dir, name)
        if (f.exists()) BitmapFactory.decodeFile(f.path)?.let { return it }
        val b = make()
        try {
            val tmp = java.io.File.createTempFile("ic", ".tmp", dir)
            tmp.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            tmp.renameTo(f)
        } catch (_: Exception) {
        }
        return b
    }

    fun launch(app: AppEntry, view: android.view.View? = null, from: Rect? = null) {
        try {
            val opts = if (view != null && from != null) {
                android.app.ActivityOptions.makeScaleUpAnimation(view, from.left, from.top, from.width(), from.height()).toBundle()
            } else null
            if (app.shortcut != null) launcherApps.startShortcut(app.shortcut, from, opts)
            else launcherApps.startMainActivity(app.component, app.user, from, opts)
            Usage.record(app.key)
            Progress.shot()
            QuickDraw.launched(app)
        } catch (_: Exception) {
        }
    }

    fun shortcuts(app: AppEntry): List<android.content.pm.ShortcutInfo> {
        return try {
            if (app.shortcut != null || !launcherApps.hasShortcutHostPermission()) return emptyList()
            val q = LauncherApps.ShortcutQuery()
                .setPackage(app.packageName)
                .setQueryFlags(
                    LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                        LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                        LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED
                )
            (launcherApps.getShortcuts(q, app.user) ?: emptyList()).filter { it.isEnabled }.take(5)
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun startShortcut(s: android.content.pm.ShortcutInfo) {
        try {
            launcherApps.startShortcut(s, null, null)
        } catch (_: Exception) {
        }
    }

    // グループ(シリンダー)用アイコン: 枠の中に最初の4アプリを小さく並べる
    fun groupIcon(apps: List<AppEntry>): ImageBitmap {
        val size = iconSize
        val opts = BitmapFactory.Options().apply { inScaled = false }
        val base = BitmapFactory.decodeResource(ctx.resources, R.drawable.rv_frame_base, opts)
        val ring = BitmapFactory.decodeResource(ctx.resources, R.drawable.rv_frame_ring, opts)
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val full = Rect(0, 0, size, size)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        c.drawBitmap(base, null, full, paint)
        val dark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.argb(170, 8, 9, 11) }
        c.drawCircle(size / 2f, size / 2f, size * 0.31f, dark)
        val cell = size * 0.25f
        val gap = size * 0.02f
        val start = size / 2f - cell - gap / 2f
        apps.take(4).forEachIndexed { i, a ->
            val x = start + (i % 2) * (cell + gap)
            val y = start + (i / 2) * (cell + gap)
            c.drawBitmap(a.icon.asAndroidBitmap(), null, android.graphics.RectF(x, y, x + cell, y + cell), paint)
        }
        c.drawBitmap(ring, null, full, paint)
        return out.asImageBitmap()
    }

    fun showInfo(app: AppEntry) {
        try {
            launcherApps.startAppDetailsActivity(app.component, app.user, null, null)
        } catch (_: Exception) {
        }
    }

    fun registerChanges(onChange: () -> Unit): LauncherApps.Callback {
        val cb = object : LauncherApps.Callback() {
            override fun onPackageRemoved(packageName: String?, user: UserHandle?) = onChange()
            override fun onPackageAdded(packageName: String?, user: UserHandle?) = onChange()
            override fun onPackageChanged(packageName: String?, user: UserHandle?) = onChange()
            override fun onPackagesAvailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) = onChange()
            override fun onPackagesUnavailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) = onChange()
        }
        launcherApps.registerCallback(cb, android.os.Handler(android.os.Looper.getMainLooper()))
        return cb
    }

    fun unregister(cb: LauncherApps.Callback) = launcherApps.unregisterCallback(cb)

    private fun decodeScaled(res: Int, opts: BitmapFactory.Options): Bitmap {
        val b = BitmapFactory.decodeResource(ctx.resources, res, opts)
        return Bitmap.createScaledBitmap(b, iconSize, iconSize, true)
    }

    private fun composeIcon(drawable: android.graphics.drawable.Drawable, base: Bitmap, ring: Bitmap): Bitmap {
        val size = iconSize
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val full = Rect(0, 0, size, size)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        c.drawBitmap(base, null, full, paint)
        val inner = (size * 0.6f).toInt()
        val src = drawable.toBitmap(inner, inner, Bitmap.Config.ARGB_8888)
        val off = (size - inner) / 2f
        val clip = Path().apply { addCircle(size / 2f, size / 2f, inner / 2f, Path.Direction.CW) }
        val muted = Paint(paint).apply {
            colorFilter = ColorMatrixColorFilter(ColorMatrix().apply {
                setSaturation(0.72f)
                postConcat(ColorMatrix().apply { setScale(0.9f, 0.88f, 0.84f, 1f) })
            })
        }
        c.save()
        c.clipPath(clip)
        c.drawBitmap(src, off, off, muted)
        c.restore()
        c.drawBitmap(ring, null, full, paint)
        return out
    }
}
