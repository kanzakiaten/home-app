package com.kanzakiaten.revolver

// リボルバーアイコンパックとアプリの対応表
// 照合: 1) パッケージ名  2) アプリ名(一致・前方一致)

data class IconEntry(val label: String, val packages: List<String>, val drawable: Int)

object RevolverIcons {
    val entries = listOf(
        IconEntry("LINE", listOf("jp.naver.line.android"), R.drawable.rv_line),
        IconEntry("X", listOf("com.twitter.android"), R.drawable.rv_x),
        IconEntry("Instagram", listOf("com.instagram.android"), R.drawable.rv_instagram),
        IconEntry("TikTok", listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill"), R.drawable.rv_tiktok),
        IconEntry("YouTube", listOf("com.google.android.youtube"), R.drawable.rv_youtube),
        IconEntry("Facebook", listOf("com.facebook.katana"), R.drawable.rv_facebook),
        IconEntry("Threads", listOf("com.instagram.barcelona"), R.drawable.rv_threads),
        IconEntry("Discord", listOf("com.discord"), R.drawable.rv_discord),
        IconEntry("Zoom", listOf("us.zoom.videomeetings"), R.drawable.rv_zoom),
        IconEntry("Google", listOf("com.google.android.googlequicksearchbox"), R.drawable.rv_google),
        IconEntry("Chrome", listOf("com.android.chrome"), R.drawable.rv_chrome),
        IconEntry("Gmail", listOf("com.google.android.gm"), R.drawable.rv_gmail),
        IconEntry("マップ", listOf("com.google.android.apps.maps"), R.drawable.rv_google_maps),
        IconEntry("Play ストア", listOf("com.android.vending"), R.drawable.rv_play_store),
        IconEntry("電話", listOf("com.samsung.android.dialer", "com.google.android.dialer"), R.drawable.rv_phone),
        IconEntry("連絡先", listOf("com.samsung.android.app.contacts", "com.google.android.contacts"), R.drawable.rv_contacts),
        IconEntry("メッセージ", listOf("com.samsung.android.messaging", "com.google.android.apps.messaging"), R.drawable.rv_messages),
        IconEntry("カメラ", listOf("com.sec.android.app.camera"), R.drawable.rv_camera),
        IconEntry("ギャラリー", listOf("com.sec.android.gallery3d"), R.drawable.rv_gallery),
        IconEntry("設定", listOf("com.android.settings"), R.drawable.rv_settings),
        IconEntry("時計", listOf("com.sec.android.app.clockpackage", "com.google.android.deskclock"), R.drawable.rv_clock),
        IconEntry("カレンダー", listOf("com.samsung.android.calendar", "com.google.android.calendar"), R.drawable.rv_calendar),
        IconEntry("電卓", listOf("com.sec.android.app.popupcalculator", "com.google.android.calculator"), R.drawable.rv_calculator),
        IconEntry("天気", listOf("com.sec.android.daemonapp"), R.drawable.rv_weather),
        IconEntry("Samsung Notes", listOf("com.samsung.android.app.notes"), R.drawable.rv_samsung_notes),
        IconEntry("マイファイル", listOf("com.sec.android.app.myfiles"), R.drawable.rv_my_files),
        IconEntry("Galaxy Store", listOf("com.sec.android.app.samsungapps"), R.drawable.rv_galaxy_store),
        IconEntry("Amazon", listOf("com.amazon.mShop.android.shopping"), R.drawable.rv_amazon),
        IconEntry("楽天市場", listOf("jp.co.rakuten.android"), R.drawable.rv_rakuten_ichiba),
        IconEntry("PayPay", listOf("jp.ne.paypay.android.app"), R.drawable.rv_paypay),
        IconEntry("メルカリ", listOf("com.kouzoh.mercari"), R.drawable.rv_mercari),
        IconEntry("Yahoo! JAPAN", listOf("jp.co.yahoo.android.yjtop"), R.drawable.rv_yahoo_japan),
        IconEntry("Spotify", listOf("com.spotify.music"), R.drawable.rv_spotify),
        IconEntry("Netflix", listOf("com.netflix.mediaclient"), R.drawable.rv_netflix),
        IconEntry("ChatGPT", listOf("com.openai.chatgpt"), R.drawable.rv_chatgpt),
        IconEntry("Claude", listOf("com.anthropic.claude"), R.drawable.rv_claude),
        IconEntry("Pinterest", listOf("com.pinterest"), R.drawable.rv_pinterest),
        IconEntry("Reddit", listOf("com.reddit.frontpage"), R.drawable.rv_reddit),
        IconEntry("Bluesky", listOf("xyz.blueskyweb.app"), R.drawable.rv_bluesky),
        IconEntry("Telegram", listOf("org.telegram.messenger"), R.drawable.rv_telegram),
        IconEntry("WhatsApp", listOf("com.whatsapp"), R.drawable.rv_whatsapp),
        IconEntry("Messenger", listOf("com.facebook.orca"), R.drawable.rv_messenger),
        IconEntry("Teams", listOf("com.microsoft.teams"), R.drawable.rv_teams),
        IconEntry("Slack", listOf("com.Slack"), R.drawable.rv_slack),
        IconEntry("pixiv", listOf("jp.pxv.android"), R.drawable.rv_pixiv),
        IconEntry("Prime Video", listOf("com.amazon.avod.thirdpartyclient"), R.drawable.rv_prime_video),
        IconEntry("TVer", listOf("jp.hamitv.hamiand1"), R.drawable.rv_tver),
        IconEntry("ABEMA", listOf("tv.abema"), R.drawable.rv_abema),
        IconEntry("U-NEXT", listOf("jp.unext.mediaplayer"), R.drawable.rv_unext),
        IconEntry("Disney+", listOf("com.disney.disneyplus"), R.drawable.rv_disney_plus),
        IconEntry("YouTube Music", listOf("com.google.android.apps.youtube.music"), R.drawable.rv_youtube_music),
        IconEntry("Amazon Music", listOf("com.amazon.mp3"), R.drawable.rv_amazon_music),
        IconEntry("Twitch", listOf("tv.twitch.android.app"), R.drawable.rv_twitch),
        IconEntry("ニコニコ", listOf("jp.nicovideo.android"), R.drawable.rv_niconico),
        IconEntry("楽天ペイ", listOf("jp.co.rakuten.pay"), R.drawable.rv_rakuten_pay),
        IconEntry("d払い", listOf(), R.drawable.rv_d_barai),
        IconEntry("au PAY", listOf("jp.auone.wallet"), R.drawable.rv_au_pay),
        IconEntry("Suica", listOf(), R.drawable.rv_mobile_suica),
        IconEntry("ウォレット", listOf("com.google.android.apps.walletnfcrel"), R.drawable.rv_google_wallet),
        IconEntry("Samsung Wallet", listOf("com.samsung.android.spay"), R.drawable.rv_samsung_wallet),
        IconEntry("Uber Eats", listOf("com.ubercab.eats"), R.drawable.rv_uber_eats),
        IconEntry("出前館", listOf(), R.drawable.rv_demaecan),
        IconEntry("乗換", listOf("jp.co.jorudan.nrkj", "jp.co.yahoo.android.apps.transit"), R.drawable.rv_norikae),
        IconEntry("ドライブ", listOf("com.google.android.apps.docs"), R.drawable.rv_google_drive),
        IconEntry("フォト", listOf("com.google.android.apps.photos"), R.drawable.rv_google_photos),
        IconEntry("翻訳", listOf("com.google.android.apps.translate"), R.drawable.rv_google_translate),
        IconEntry("Keep", listOf("com.google.android.keep"), R.drawable.rv_google_keep),
        IconEntry("Gemini", listOf("com.google.android.apps.bard"), R.drawable.rv_gemini),
        IconEntry("Outlook", listOf("com.microsoft.office.outlook"), R.drawable.rv_outlook),
        IconEntry("Microsoft 365", listOf("com.microsoft.office.officehubrow"), R.drawable.rv_microsoft_365),
        IconEntry("Notion", listOf("notion.id"), R.drawable.rv_notion),
        IconEntry("Dropbox", listOf("com.dropbox.android"), R.drawable.rv_dropbox),
        IconEntry("Pokémon GO", listOf("com.nianticlabs.pokemongo"), R.drawable.rv_pokemon_go),
        IconEntry("モンスト", listOf("jp.co.mixi.monsterstrike"), R.drawable.rv_monst),
        IconEntry("パズドラ", listOf("jp.gungho.pad"), R.drawable.rv_puzzdra),
        IconEntry("原神", listOf("com.miHoYo.GenshinImpact"), R.drawable.rv_genshin),
        IconEntry("ドラクエウォーク", listOf(), R.drawable.rv_dq_walk),
        IconEntry("プロセカ", listOf("com.sega.pjsekai"), R.drawable.rv_pjsekai),
        IconEntry("Kindle", listOf("com.amazon.kindle"), R.drawable.rv_kindle),
        IconEntry("LINEマンガ", listOf("jp.naver.linemanga.android"), R.drawable.rv_line_manga),
        IconEntry("ピッコマ", listOf("com.kakaojapan.manga"), R.drawable.rv_piccoma),
        IconEntry("ZOZOTOWN", listOf(), R.drawable.rv_zozotown),
        IconEntry("ユニクロ", listOf("com.uniqlo.ja.catalogue"), R.drawable.rv_uniqlo),
        IconEntry("SHEIN", listOf("com.zzkko"), R.drawable.rv_shein),
        IconEntry("Temu", listOf("com.einnovation.temu"), R.drawable.rv_temu),
        IconEntry("Yahoo!フリマ", listOf(), R.drawable.rv_yahoo_furima),
        IconEntry("食べログ", listOf("com.kakaku.tabelog"), R.drawable.rv_tabelog),
        IconEntry("ホットペッパービューティー", listOf(), R.drawable.rv_hotpepper_beauty),
        IconEntry("クックパッド", listOf("com.cookpad.android.activities"), R.drawable.rv_cookpad),
        IconEntry("SmartNews", listOf("jp.gocro.smartnews.android"), R.drawable.rv_smartnews),
    )

    private val byPackage: Map<String, Int> =
        entries.flatMap { e -> e.packages.map { it to e.drawable } }.toMap()

    // 同じ会社の別アプリ（Google Home など）が同じ絵になって見分けられなくなるのを防ぐ
    private val EXACT_ONLY = setOf("LINE", "Google", "Amazon", "YouTube", "Facebook", "Instagram", "Zoom", "Netflix", "Spotify", "Claude", "Keep")

    fun find(packageName: String, appLabel: String): Int? {
        byPackage[packageName]?.let { return it }
        val l = appLabel.trim().lowercase()
        if (l.isEmpty()) return null
        return entries.firstOrNull { e ->
            val k = e.label.lowercase()
            l == k || e.label !in EXACT_ONLY && k.length >= 2 && l.startsWith(k) || l.length >= 2 && k.startsWith(l))
        }?.drawable
    }
}
