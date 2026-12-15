package com.kanzakiaten.revolver

import android.content.pm.ApplicationInfo

// アプリ一覧のジャンル分け
object Genres {
    val NAMES = listOf("SNS・連絡", "動画", "音楽", "写真", "ゲーム", "買い物・決済", "地図・移動", "ニュース・読書", "仕事", "暮らし", "ツール", "その他")
    const val OTHER = 11

    private val byPackage: Map<String, Int> = mapOf(
        "jp.naver.line.android" to 0,
        "com.twitter.android" to 0,
        "com.instagram.android" to 0,
        "com.zhiliaoapp.musically" to 0,
        "com.ss.android.ugc.trill" to 0,
        "com.google.android.youtube" to 1,
        "com.facebook.katana" to 0,
        "com.instagram.barcelona" to 0,
        "com.discord" to 0,
        "us.zoom.videomeetings" to 8,
        "com.google.android.googlequicksearchbox" to 10,
        "com.android.chrome" to 10,
        "com.google.android.gm" to 8,
        "com.google.android.apps.maps" to 6,
        "com.android.vending" to 10,
        "com.samsung.android.dialer" to 0,
        "com.google.android.dialer" to 0,
        "com.samsung.android.app.contacts" to 0,
        "com.google.android.contacts" to 0,
        "com.samsung.android.messaging" to 0,
        "com.google.android.apps.messaging" to 0,
        "com.sec.android.app.camera" to 3,
        "com.sec.android.gallery3d" to 3,
        "com.android.settings" to 10,
        "com.sec.android.app.clockpackage" to 10,
        "com.google.android.deskclock" to 10,
        "com.samsung.android.calendar" to 8,
        "com.google.android.calendar" to 8,
        "com.sec.android.app.popupcalculator" to 10,
        "com.google.android.calculator" to 10,
        "com.sec.android.daemonapp" to 9,
        "com.samsung.android.app.notes" to 8,
        "com.sec.android.app.myfiles" to 10,
        "com.sec.android.app.samsungapps" to 10,
        "com.amazon.mShop.android.shopping" to 5,
        "jp.co.rakuten.android" to 5,
        "jp.ne.paypay.android.app" to 5,
        "com.kouzoh.mercari" to 5,
        "jp.co.yahoo.android.yjtop" to 7,
        "com.spotify.music" to 2,
        "com.netflix.mediaclient" to 1,
        "com.openai.chatgpt" to 10,
        "com.anthropic.claude" to 10,
        "com.pinterest" to 0,
        "com.reddit.frontpage" to 0,
        "xyz.blueskyweb.app" to 0,
        "org.telegram.messenger" to 0,
        "com.whatsapp" to 0,
        "com.facebook.orca" to 0,
        "com.microsoft.teams" to 8,
        "com.Slack" to 8,
        "jp.pxv.android" to 0,
        "com.amazon.avod.thirdpartyclient" to 1,
        "jp.hamitv.hamiand1" to 1,
        "tv.abema" to 1,
        "jp.unext.mediaplayer" to 1,
        "com.disney.disneyplus" to 1,
        "com.google.android.apps.youtube.music" to 2,
        "com.amazon.mp3" to 2,
        "tv.twitch.android.app" to 1,
        "jp.nicovideo.android" to 1,
        "jp.co.rakuten.pay" to 5,
        "jp.auone.wallet" to 5,
        "com.google.android.apps.walletnfcrel" to 5,
        "com.samsung.android.spay" to 5,
        "com.ubercab.eats" to 9,
        "jp.co.jorudan.nrkj" to 6,
        "jp.co.yahoo.android.apps.transit" to 6,
        "com.google.android.apps.docs" to 8,
        "com.google.android.apps.photos" to 3,
        "com.google.android.apps.translate" to 10,
        "com.google.android.keep" to 8,
        "com.google.android.apps.bard" to 10,
        "com.microsoft.office.outlook" to 8,
        "com.microsoft.office.officehubrow" to 8,
        "notion.id" to 8,
        "com.dropbox.android" to 8,
        "com.nianticlabs.pokemongo" to 4,
        "jp.co.mixi.monsterstrike" to 4,
        "jp.gungho.pad" to 4,
        "com.miHoYo.GenshinImpact" to 4,
        "com.sega.pjsekai" to 4,
        "com.amazon.kindle" to 7,
        "jp.naver.linemanga.android" to 7,
        "com.kakaojapan.manga" to 7,
        "com.uniqlo.ja.catalogue" to 5,
        "com.zzkko" to 5,
        "com.einnovation.temu" to 5,
        "com.kakaku.tabelog" to 9,
        "com.cookpad.android.activities" to 9,
        "jp.gocro.smartnews.android" to 7,
        "com.samsung.android.app.galaxyfinder" to 10,
        "com.sec.android.app.sbrowser" to 10,
        "com.samsung.android.voc" to 10,
        "com.samsung.android.oneconnect" to 9,
        "com.samsung.android.app.watchmanager" to 10,
    )

    private val byLabel: Map<String, Int> = mapOf(
        "LINE" to 0,
        "X" to 0,
        "Instagram" to 0,
        "TikTok" to 0,
        "YouTube" to 1,
        "Facebook" to 0,
        "Threads" to 0,
        "Discord" to 0,
        "Zoom" to 8,
        "Google" to 10,
        "Chrome" to 10,
        "Gmail" to 8,
        "マップ" to 6,
        "Play ストア" to 10,
        "電話" to 0,
        "連絡先" to 0,
        "メッセージ" to 0,
        "カメラ" to 3,
        "ギャラリー" to 3,
        "設定" to 10,
        "時計" to 10,
        "カレンダー" to 8,
        "電卓" to 10,
        "天気" to 9,
        "Samsung Notes" to 8,
        "マイファイル" to 10,
        "Galaxy Store" to 10,
        "Amazon" to 5,
        "楽天市場" to 5,
        "PayPay" to 5,
        "メルカリ" to 5,
        "Yahoo! JAPAN" to 7,
        "Spotify" to 2,
        "Netflix" to 1,
        "ChatGPT" to 10,
        "Claude" to 10,
        "Pinterest" to 0,
        "Reddit" to 0,
        "Bluesky" to 0,
        "Telegram" to 0,
        "WhatsApp" to 0,
        "Messenger" to 0,
        "Teams" to 8,
        "Slack" to 8,
        "pixiv" to 0,
        "Prime Video" to 1,
        "TVer" to 1,
        "ABEMA" to 1,
        "U-NEXT" to 1,
        "Disney+" to 1,
        "YouTube Music" to 2,
        "Amazon Music" to 2,
        "Twitch" to 1,
        "ニコニコ" to 1,
        "楽天ペイ" to 5,
        "d払い" to 5,
        "au PAY" to 5,
        "Suica" to 5,
        "ウォレット" to 5,
        "Samsung Wallet" to 5,
        "Uber Eats" to 9,
        "出前館" to 9,
        "乗換" to 6,
        "ドライブ" to 8,
        "フォト" to 3,
        "翻訳" to 10,
        "Keep" to 8,
        "Gemini" to 10,
        "Outlook" to 8,
        "Microsoft 365" to 8,
        "Notion" to 8,
        "Dropbox" to 8,
        "Pokémon GO" to 4,
        "モンスト" to 4,
        "パズドラ" to 4,
        "原神" to 4,
        "ドラクエウォーク" to 4,
        "プロセカ" to 4,
        "Kindle" to 7,
        "LINEマンガ" to 7,
        "ピッコマ" to 7,
        "ZOZOTOWN" to 5,
        "ユニクロ" to 5,
        "SHEIN" to 5,
        "Temu" to 5,
        "Yahoo!フリマ" to 5,
        "食べログ" to 9,
        "ホットペッパービューティー" to 9,
        "クックパッド" to 9,
        "SmartNews" to 7,
    )

    // 手動で直したジャンル (アプリのkey → ジャンル番号)
    var overrides: Map<String, Int> = emptyMap()

    fun load(ctx: android.content.Context) {
        val raw = ctx.getSharedPreferences("genres", android.content.Context.MODE_PRIVATE).getString("overrides", null)
        overrides = try {
            val o = org.json.JSONObject(raw ?: "{}")
            o.keys().asSequence().associateWith { o.getInt(it) }
        } catch (_: Exception) { emptyMap() }
    }

    fun set(ctx: android.content.Context, key: String, genre: Int) {
        overrides = overrides + (key to genre)
        val o = org.json.JSONObject()
        overrides.forEach { (k, v) -> o.put(k, v) }
        ctx.getSharedPreferences("genres", android.content.Context.MODE_PRIVATE).edit().putString("overrides", o.toString()).apply()
    }

    // パッケージ名・アプリ名に含まれる言葉での振り分け（上から順に判定）
    private val RULES: List<Pair<Int, List<String>>> = listOf(
        10 to listOf("browser", "chrome", "firefox", "opera", "brave", "duckduckgo", "vivaldi", "microsoft.emmx", "ブラウザ", "インターネット"),
        2 to listOf("music", "spotify", "radiko", "podcast", "awa.", "mp3", "音楽", "ミュージック"),
        1 to listOf("youtube", "netflix", "avod", "abema", "tver", "hulu", "unext", "disney", "dazn", "twitch", "nicovideo", "video", "動画", "ビデオ"),
        3 to listOf("camera", "gallery", "photo", "snapseed", "lightroom", "picsart", "snow", "カメラ", "写真", "ギャラリー"),
        0 to listOf("jp.naver.line.android", "twitter", "instagram", "facebook", "tiktok", "musically", "discord", "threads", "messenger", "whatsapp", "telegram", "snapchat", "bluesky", "mastodon", "misskey", "kakao", "messaging", "dialer", "contacts", "連絡先", "電話", "メッセージ"),
        5 to listOf("mshop", "rakuten", "mercari", "paypay", "wallet", "spay", "suica", "zozo", "uniqlo", "zzkko", "temu", "shopping", "aupay", "dpayment", "楽天", "ショッピング"),
        6 to listOf("maps", "navi", "transit", "norikae", "jorudan", "taxi", "乗換", "ナビ", "地図", "マップ"),
        7 to listOf("news", "gunosy", "yjtop", "kindle", "manga", "piccoma", "comic", "ニュース", "マンガ", "漫画"),
        8 to listOf("office", "outlook", "teams", "slack", "zoom", "notion", "apps.docs", "calendar", "keep", "notes", "gm", "dropbox", "evernote", "カレンダー", "メモ"),
        9 to listOf("weather", "recipe", "cookpad", "tabelog", "hotpepper", "health", "fitness", "eats", "demaecan", "天気", "ヘルス"),
    )

    fun of(app: AppEntry): Int {
        overrides[app.key]?.let { return it }
        byPackage[app.packageName]?.let { return it }
        byLabel[app.label]?.let { return it }
        val pkg = app.packageName.lowercase()
        val lbl = app.label.lowercase()
        for ((g, words) in RULES) {
            for (w in words) {
                if (w == "gm") { if (pkg == "com.google.android.gm") return g else continue }
                if (pkg.contains(w) || lbl.contains(w)) return g
            }
        }
        return when (app.category) {
            ApplicationInfo.CATEGORY_SOCIAL -> 0
            ApplicationInfo.CATEGORY_VIDEO -> 1
            ApplicationInfo.CATEGORY_AUDIO -> 2
            ApplicationInfo.CATEGORY_IMAGE -> 3
            ApplicationInfo.CATEGORY_GAME -> 4
            ApplicationInfo.CATEGORY_MAPS -> 6
            ApplicationInfo.CATEGORY_NEWS -> 7
            ApplicationInfo.CATEGORY_PRODUCTIVITY -> 8
            ApplicationInfo.CATEGORY_ACCESSIBILITY -> 10
            else -> if (app.packageName.startsWith("com.samsung") || app.packageName.startsWith("com.sec.") || app.packageName.startsWith("com.android")) 10 else OTHER
        }
    }
}
