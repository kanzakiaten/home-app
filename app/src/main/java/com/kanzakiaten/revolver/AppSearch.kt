package com.kanzakiaten.revolver

import java.text.Normalizer

// アプリ検索。ひらがな・カタカナ・ローマ字・英字のどれで打っても見つかるように、
// 名前も入力もいったん同じローマ字の形にそろえてから比べる
object AppSearch {
    // 英語名や漢字の名前を読みで探すための対応表
    private val READINGS: List<Pair<String, String>> = listOf(
        "youtube" to "ユーチューブ ようつべ", "line" to "ライン", "instagram" to "インスタグラム", "tiktok" to "ティックトック",
        "facebook" to "フェイスブック", "threads" to "スレッズ", "discord" to "ディスコード", "zoom" to "ズーム",
        "google" to "グーグル", "chrome" to "クローム", "gmail" to "ジーメール メール", "play" to "プレイ", "galaxy" to "ギャラクシー",
        "samsung" to "サムスン", "notes" to "ノート メモ", "amazon" to "アマゾン", "paypay" to "ペイペイ", "yahoo" to "ヤフー",
        "spotify" to "スポティファイ", "netflix" to "ネットフリックス ネトフリ", "chatgpt" to "チャット チャットgpt ジーピーティー", "claude" to "クロード",
        "gemini" to "ジェミニ", "pinterest" to "ピンタレスト", "reddit" to "レディット", "bluesky" to "ブルースカイ",
        "telegram" to "テレグラム", "whatsapp" to "ワッツアップ", "messenger" to "メッセンジャー", "teams" to "チームズ",
        "slack" to "スラック", "pixiv" to "ピクシブ", "prime" to "プライム", "video" to "ビデオ", "tver" to "ティーバー",
        "abema" to "アベマ", "u-next" to "ユーネクスト", "disney" to "ディズニー", "music" to "ミュージック", "twitch" to "ツイッチ",
        "suica" to "スイカ", "wallet" to "ウォレット", "uber" to "ウーバー", "eats" to "イーツ", "keep" to "キープ",
        "outlook" to "アウトルック", "microsoft" to "マイクロソフト", "notion" to "ノーション", "dropbox" to "ドロップボックス",
        "pokemon" to "ポケモン", "kindle" to "キンドル", "zozo" to "ゾゾ", "shein" to "シーイン", "temu" to "テム",
        "smartnews" to "スマートニュース", "internet" to "インターネット", "camera" to "カメラ", "store" to "ストア",
        "設定" to "せってい", "電話" to "でんわ", "連絡先" to "れんらくさき", "時計" to "とけい", "電卓" to "でんたく 計算機 けいさんき",
        "天気" to "てんき", "翻訳" to "ほんやく", "楽天" to "らくてん", "市場" to "いちば", "乗換" to "のりかえ", "原神" to "げんしん",
        "出前館" to "でまえかん", "払い" to "ばらい", "食べログ" to "たべろぐ", "写真" to "しゃしん", "地図" to "ちず",
        "銀行" to "ぎんこう", "証券" to "しょうけん", "漫画" to "まんが", "動画" to "どうが", "音楽" to "おんがく", "録音" to "ろくおん",
        "懐中電灯" to "かいちゅうでんとう", "電子書籍" to "でんししょせき", "家計簿" to "かけいぼ", "辞書" to "じしょ", "健康" to "けんこう",
        "予約" to "よやく", "郵便" to "ゆうびん", "三井住友" to "みついすみとも", "三菱" to "みつびし", "公式" to "こうしき",
        "カード" to "card", "マップ" to "map 地図 ちず", "ギャラリー" to "写真 しゃしん", "フォト" to "photo 写真 しゃしん",
        "カメラ" to "camera", "メッセージ" to "sms", "ファイル" to "file",
    )
    private val X_READING = "エックス ツイッター twitter"

    private val DIGRAPH = mapOf(
        "キャ" to "kya", "キュ" to "kyu", "キョ" to "kyo", "シャ" to "sya", "シュ" to "syu", "ショ" to "syo", "シェ" to "sye",
        "チャ" to "tya", "チュ" to "tyu", "チョ" to "tyo", "チェ" to "tye", "ニャ" to "nya", "ニュ" to "nyu", "ニョ" to "nyo",
        "ヒャ" to "hya", "ヒュ" to "hyu", "ヒョ" to "hyo", "ミャ" to "mya", "ミュ" to "myu", "ミョ" to "myo",
        "リャ" to "rya", "リュ" to "ryu", "リョ" to "ryo", "ギャ" to "gya", "ギュ" to "gyu", "ギョ" to "gyo",
        "ジャ" to "zya", "ジュ" to "zyu", "ジョ" to "zyo", "ジェ" to "zye", "ビャ" to "bya", "ビュ" to "byu", "ビョ" to "byo",
        "ピャ" to "pya", "ピュ" to "pyu", "ピョ" to "pyo", "ファ" to "fa", "フィ" to "fi", "フェ" to "fe", "フォ" to "fo",
        "ティ" to "ti", "ディ" to "di", "トゥ" to "tu", "ドゥ" to "du", "ウィ" to "wi", "ウェ" to "we", "ウォ" to "wo",
        "ヴァ" to "ba", "ヴィ" to "bi", "ヴェ" to "be", "ヴォ" to "bo", "ツァ" to "tua",
    )
    private val MONO: Map<Char, String> = buildMap {
        fun row(kana: String, vararg r: String) = kana.forEachIndexed { i, c -> put(c, r[i]) }
        row("アイウエオ", "a", "i", "u", "e", "o"); row("ァィゥェォ", "a", "i", "u", "e", "o")
        row("カキクケコ", "ka", "ki", "ku", "ke", "ko"); row("サシスセソ", "sa", "si", "su", "se", "so")
        row("タチツテト", "ta", "ti", "tu", "te", "to"); row("ナニヌネノ", "na", "ni", "nu", "ne", "no")
        row("ハヒフヘホ", "ha", "hi", "fu", "he", "ho"); row("マミムメモ", "ma", "mi", "mu", "me", "mo")
        row("ヤユヨ", "ya", "yu", "yo"); row("ャュョ", "ya", "yu", "yo"); row("ラリルレロ", "ra", "ri", "ru", "re", "ro")
        row("ワヲン", "wa", "o", "n"); row("ガギグゲゴ", "ga", "gi", "gu", "ge", "go")
        row("ザジズゼゾ", "za", "zi", "zu", "ze", "zo"); row("ダヂヅデド", "da", "zi", "zu", "de", "do")
        row("バビブベボ", "ba", "bi", "bu", "be", "bo"); row("パピプペポ", "pa", "pi", "pu", "pe", "po")
        put('ヴ', "bu")
    }

    // 比較用の形。記号・空白・長音・促音は無視する
    fun fold(s: String): String {
        val t = Normalizer.normalize(s, Normalizer.Form.NFKC).lowercase()
            .replace("é", "e")
            .map { if (it in 'ぁ'..'ゖ') it + 0x60 else it }.joinToString("")
        val b = StringBuilder()
        var i = 0
        while (i < t.length) {
            val two = if (i + 1 < t.length) DIGRAPH[t.substring(i, i + 2)] else null
            if (two != null) { b.append(two); i += 2; continue }
            val c = t[i]
            val m = MONO[c]
            when {
                m != null -> b.append(m)
                c == 'ー' || c == 'ッ' -> {}
                c.isLetterOrDigit() -> b.append(c)
            }
            i++
        }
        // ローマ字のつづりの違いをそろえる
        var r = b.toString()
        for ((from, to) in SPELL) r = r.replace(from, to)
        val out = StringBuilder()
        for (c in r) if (out.isEmpty() || out.last() != c || c.isDigit()) out.append(c)
        return out.toString()
    }

    private val SPELL = listOf(
        "tch" to "ch", "sha" to "sya", "shu" to "syu", "sho" to "syo", "she" to "sye", "shi" to "si",
        "cha" to "tya", "chu" to "tyu", "cho" to "tyo", "che" to "tye", "chi" to "ti",
        "ja" to "zya", "ju" to "zyu", "jo" to "zyo", "je" to "zye", "ji" to "zi",
        "tsu" to "tu", "hu" to "fu",
    )

    private val cache = HashMap<String, List<String>>()

    // アプリ名から検索用の言葉のならびを作る（先頭ほど優先）
    fun keys(label: String): List<String> = synchronized(cache) {
        cache.getOrPut(label) {
            val low = Normalizer.normalize(label, Normalizer.Form.NFKC).lowercase().replace("é", "e")
            val out = LinkedHashSet<String>()
            out += fold(label)
            var read = low
            if (low.trim() == "x") X_READING.split(' ').forEach { out += fold(it) }
            for ((word, r) in READINGS) {
                if (word in low) {
                    val alts = r.split(' ')
                    read = read.replace(word, alts[0])
                    alts.forEach { out += fold(it) }
                }
            }
            out += fold(read)
            label.split(' ', '　', '-', '・').forEach { out += fold(it) }
            out.filter { it.isNotEmpty() }
        }
    }

    // 0 = 完全一致, 1 = 前方一致, 2 = 読みの前方一致, 3 = 途中一致, -1 = 不一致
    fun score(label: String, query: String): Int {
        val raw = query.trim()
        if (label.equals(raw, ignoreCase = true)) return 0
        val q = fold(raw)
        if (q.isEmpty()) return if (label.contains(raw, ignoreCase = true)) 3 else -1
        val ks = keys(label)
        return when {
            ks.any { it == q } -> 0
            ks.firstOrNull()?.startsWith(q) == true -> 1
            ks.any { it.startsWith(q) } -> 2
            q.length >= 2 && ks.any { q in it } -> 3
            else -> -1
        }
    }

    fun <T> search(items: List<T>, query: String, label: (T) -> String, weight: (T) -> Float = { 0f }): List<T> {
        if (query.isBlank()) return items
        return items.map { it to score(label(it), query) }.filter { it.second >= 0 }
            .sortedWith(compareBy<Pair<T, Int>> { it.second }.thenByDescending { weight(it.first) })
            .map { it.first }
    }
}
