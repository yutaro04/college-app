package college.hlab.collegeapp.infrastructure.mock

import college.hlab.collegeapp.domain.AttributeCategory
import college.hlab.collegeapp.domain.AuthSession
import college.hlab.collegeapp.domain.CalendarEvent
import college.hlab.collegeapp.domain.CoffeeChatRequest
import college.hlab.collegeapp.domain.InviteGroup
import college.hlab.collegeapp.domain.Recommendation
import college.hlab.collegeapp.domain.SessionUser
import college.hlab.collegeapp.shared.DateUtil
import college.hlab.collegeapp.shared.ISODate
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.addJsonObject
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** モックモードの初期データ。人物・会社名はすべて架空。 */
object MockSeed {
    const val myId = "res_me"
    const val myEmail = "taro.shimokita@hlab.college"

    /** 自動ログインに使うダミーセッション */
    val session: AuthSession get() = AuthSession(SessionUser(myId, myEmail))

    // MARK: - 図鑑

    /** `0001_init.sql` の初期データと同じ */
    val categories = listOf(
        AttributeCategory("cat_hobby", "hobby", "趣味", 1),
        AttributeCategory("cat_interest", "interest", "興味", 2),
        AttributeCategory("cat_specialty", "specialty", "専門分野", 3),
        AttributeCategory("cat_university", "university", "大学", 4),
        AttributeCategory("cat_company", "company", "会社", 5),
    )

    data class ResidentSeed(
        val id: String,
        val name: String,
        val email: String,
        val bio: String,
        /** (categoryKey, value) */
        val attributes: List<Pair<String, String>>,
    )

    val residents = listOf(
        ResidentSeed(
            myId, "下北 太郎", myEmail,
            "アプリ開発担当です。朝のコーヒーと週末のボルダリングが日課。気軽に話しかけてください！",
            listOf(
                "university" to "早稲田大学", "specialty" to "ソフトウェア開発",
                "hobby" to "コーヒー", "hobby" to "写真", "hobby" to "ボルダリング", "interest" to "スタートアップ",
            ),
        ),
        ResidentSeed(
            "res_001", "佐藤 美咲", "misaki.sato@hlab.college",
            "人がどう判断するのかを研究しています。フィルムカメラで下北の街を撮るのが好き。",
            listOf(
                "university" to "東京大学", "specialty" to "認知科学",
                "hobby" to "写真", "hobby" to "コーヒー", "interest" to "スタートアップ",
            ),
        ),
        ResidentSeed(
            "res_002", "鈴木 健太", "kenta.suzuki@hlab.college",
            "機械学習の研究をしつつ、いつか起業したい。ジムよりボルダリング派。",
            listOf(
                "university" to "早稲田大学", "specialty" to "機械学習",
                "hobby" to "ボルダリング", "hobby" to "コーヒー", "interest" to "スタートアップ",
            ),
        ),
        ResidentSeed(
            "res_003", "高橋 さくら", "sakura.takahashi@hlab.college",
            "映像を作っています。カレッジのイベント動画も撮らせてください！古着屋巡りも好きです。",
            listOf(
                "university" to "東京藝術大学", "specialty" to "映像制作",
                "hobby" to "写真", "hobby" to "古着", "interest" to "演劇",
            ),
        ),
        ResidentSeed(
            "res_004", "田中 大輔", "daisuke.tanaka@hlab.college",
            "社会人入居者です。PMとして働いています。キャリアの相談などなんでもどうぞ。",
            listOf(
                "company" to "株式会社シモキタラボ", "specialty" to "プロダクトマネジメント",
                "hobby" to "ランニング", "hobby" to "料理", "interest" to "スタートアップ",
            ),
        ),
        ResidentSeed(
            "res_005", "伊藤 葵", "aoi.ito@hlab.college",
            "地域経済のゼミに所属。共用キッチンでよく料理しているので一緒に作りましょう。",
            listOf(
                "university" to "慶應義塾大学", "specialty" to "経済学",
                "hobby" to "ヨガ", "hobby" to "料理", "interest" to "地域活性化",
            ),
        ),
        ResidentSeed(
            "res_006", "渡辺 翔", "sho.watanabe@hlab.college",
            "ロボットを作っています。ボードゲーム会を不定期で開催中。",
            listOf(
                "university" to "東京科学大学", "specialty" to "ロボティクス",
                "hobby" to "ボードゲーム", "interest" to "宇宙",
            ),
        ),
        ResidentSeed(
            "res_007", "山本 ひなた", "hinata.yamamoto@hlab.college",
            "ブランドづくりに興味があります。おすすめのカフェ教えてください。",
            listOf(
                "university" to "一橋大学", "specialty" to "マーケティング",
                "hobby" to "カフェ巡り", "hobby" to "古着", "interest" to "ファッション",
            ),
        ),
        ResidentSeed(
            "res_008", "中村 蓮", "ren.nakamura@hlab.college",
            "フリーランスでUIデザインをしています。曲も作ります。",
            listOf(
                "company" to "フリーランス", "specialty" to "UIデザイン",
                "hobby" to "写真", "hobby" to "音楽制作", "interest" to "演劇",
            ),
        ),
        ResidentSeed(
            "res_009", "小林 結衣", "yui.kobayashi@hlab.college",
            "公衆衛生を勉強中。朝ランの仲間を募集しています。",
            listOf(
                "university" to "東京大学", "specialty" to "公衆衛生",
                "hobby" to "ランニング", "interest" to "国際協力",
            ),
        ),
        ResidentSeed(
            "res_010", "加藤 悠真", "yuma.kato@hlab.college",
            "近所のブルワリーで働いています。発酵の話ならいくらでもできます。",
            listOf(
                "company" to "シモキタブルワリー", "specialty" to "発酵",
                "hobby" to "クラフトビール", "hobby" to "料理", "interest" to "地域活性化",
            ),
        ),
        ResidentSeed(
            "res_011", "吉田 陽菜", "hina.yoshida@hlab.college",
            "建築を学んでいます。銭湯とまちの古い建物が好き。",
            listOf(
                "university" to "早稲田大学", "specialty" to "建築",
                "hobby" to "銭湯巡り", "hobby" to "カフェ巡り", "interest" to "まちづくり",
            ),
        ),
        ResidentSeed(
            "res_012", "Alex Kim", "alex.kim@hlab.college",
            "Exchange student from Seoul. 日本語勉強中です！Let's talk in English or Japanese.",
            listOf(
                "university" to "慶應義塾大学", "specialty" to "国際関係",
                "hobby" to "ボルダリング", "hobby" to "コーヒー", "interest" to "国際協力",
            ),
        ),
    )

    // MARK: - コーヒーチャット

    data class CoffeeChatSeed(
        val id: String,
        val from: String,
        val to: String,
        val status: CoffeeChatRequest.Status,
        val message: String?,
        val minutesAgo: Int,
    )

    val coffeeChats = listOf(
        CoffeeChatSeed("req_001", "res_001", myId, CoffeeChatRequest.Status.pending,
            "写真の話を聞きたいです！今週どこかでお茶しませんか？", 120),
        CoffeeChatSeed("req_002", "res_004", myId, CoffeeChatRequest.Status.pending,
            "スタートアップ界隈の話、ぜひしましょう", 60 * 26),
        CoffeeChatSeed("req_003", myId, "res_002", CoffeeChatRequest.Status.pending,
            "機械学習の研究の話を聞かせてください！", 300),
        CoffeeChatSeed("req_004", myId, "res_003", CoffeeChatRequest.Status.accepted,
            "イベント動画の撮り方を教えてほしいです", 60 * 72),
        CoffeeChatSeed("req_005", "res_006", myId, CoffeeChatRequest.Status.declined, null, 60 * 120),
    )

    // MARK: - 交流機能（店名・ペンネームなどはすべて架空）

    val penNames = listOf(
        "夜更かしのフクロウ", "春の風見鶏", "迷子の灯台", "ひなたぼっこ", "雨上がりの猫",
        "真夜中のパン屋", "旅するペンギン", "静かな本棚", "月見団子", "青いポスト",
    )

    val penPalReplies = listOf(
        "お手紙ありがとう！読んでいてほっこりしました。最近は寒くなってきたので、温かい飲み物が手放せません。",
        "返事が遅くなってごめんなさい。実は同じことを考えていました。今度はあなたのおすすめも教えてください。",
        "とても素敵な話ですね。わたしは最近、屋上で夕焼けを見るのが日課です。",
        "なるほど…！その考え方、真似してみます。ところで最近読んだ本はありますか？",
    )

    fun social(now: Date): MockSocialState {
        val state = MockSocialState()
        val today = DateUtil.startOfDay(now)
        fun at(dayOffset: Int, hour: Int, minute: Int = 0): Date =
            Date(today.time + ((dayOffset * 24L * 60 + hour * 60 + minute) * 60_000))

        data class Rec(val r: String, val n: String, val g: Recommendation.Genre, val a: String, val c: String, val m: Int)
        state.recommendations += listOf(
            Rec("res_001", "喫茶ミモザ", Recommendation.Genre.cafe, "下北沢 南口", "固めのプリンと深煎りコーヒー。窓際の席は写真映えします", 30),
            Rec("res_002", "Roast Lab 北沢", Recommendation.Genre.cafe, "下北沢 北口", "浅煎りのハンドドリップが絶品。電源あり・作業しやすい", 120),
            Rec("res_004", "定食こむぎ", Recommendation.Genre.restaurant, "東北沢", "日替わり定食が900円で量が多い。平日の昼におすすめ", 300),
            Rec("res_005", "スパイスロード", Recommendation.Genre.restaurant, "下北沢", "3種あいがけカレー。辛さを選べるので辛いのが苦手でも大丈夫", 600),
            Rec("res_010", "ビアスタンド発酵所", Recommendation.Genre.bar, "世田谷代田", "クラフトビールが常時10種類。発酵食品のおつまみも", 900),
            Rec("res_003", "古着屋ひとつめ", Recommendation.Genre.shop, "下北沢", "70年代の古着が多め。店主さんが優しくて話しやすい", 1500),
            Rec("res_007", "Café Lumière", Recommendation.Genre.cafe, "池ノ上", "静かで読書向き。チーズケーキが好き", 2000),
            Rec("res_011", "代田の湯", Recommendation.Genre.other, "世田谷代田", "昔ながらの銭湯。タイル絵がきれいで建築好きにも", 2600),
            Rec("res_me", "珈琲ほとり", Recommendation.Genre.cafe, "下北沢", "朝8時から開いてる。モーニングのトーストがおすすめ", 3000),
            Rec("res_008", "レコード屋ノイズ", Recommendation.Genre.shop, "下北沢", "インディーズの品揃えがすごい。試聴もできる", 4000),
        ).mapIndexed { index, r ->
            MockSocialState.RecommendationRow(
                "rec_${index + 1}", r.r, r.n, r.g, r.a, r.c, null, iso(minutesAgo = r.m),
            )
        }

        state.likes += listOf(
            MockSocialState.LikeRow("res_001", myId, "like", "コーヒー", iso(minutesAgo = 600)),
            MockSocialState.LikeRow(myId, "res_001", "like", "写真", iso(minutesAgo = 300)),
            MockSocialState.LikeRow("res_002", myId, "like", "ボルダリング", iso(minutesAgo = 200)),
            MockSocialState.LikeRow("res_008", myId, "like", "写真", iso(minutesAgo = 100)),
            MockSocialState.LikeRow(myId, "res_006", "pass", null, iso(minutesAgo = 1000)),
        )

        data class W(val r: String, val t: String, val n: String?, val m: Int)
        state.wishes += listOf(
            W("res_011", "銭湯行くなら誘って", "平日の夜ならだいたいOK", 60),
            W("res_006", "ボドゲやるなら誘って", "重ゲーも歓迎です", 180),
            W("res_009", "朝ランするなら誘って", null, 400),
            W("res_012", "英語で話したい人いたら誘って", "Language exchange 大歓迎！", 700),
            W("res_003", "撮影のモデル探してたら誘って", null, 1200),
            W("res_010", "飲みに行くなら誘って", "ビールならなんでも", 1600),
            W(myId, "ボルダリング行くなら誘って", "週末なら行けます", 2000),
            W("res_005", "料理会やるなら誘って", null, 2500),
        ).mapIndexed { index, w ->
            MockSocialState.WishRow("wish_${index + 1}", w.r, w.t, w.n, iso(minutesAgo = w.m))
        }
        state.wishInvitations += MockSocialState.WishInvitationRow(
            "winv_1", "wish_7", "res_002", "今週の土曜、北沢のジム行きませんか？", iso(minutesAgo = 90),
        )

        // 空き時間: 人ごとに少しずつずらして 1 週間分作る
        val hours = listOf(10, 13, 15, 18, 19, 20)
        residents.forEachIndexed { i, resident ->
            for (day in 0 until 7) {
                if ((i + day) % 3 == 0) continue
                val start = at(day, hours[(i * 2 + day) % hours.size])
                val end = Date(start.time + (2 + (i + day) % 2) * 3_600_000L)
                if (!end.after(now)) continue
                state.slots += MockSocialState.SlotRow("slot_${resident.id}_$day", resident.id, start, end, null)
            }
        }

        val nextHour = Calendar.getInstance().apply {
            time = Date(now.time + 3_600_000L)
            set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.time
        state.gatherings += listOf(
            MockSocialState.GatheringRow(
                "gath_1", "res_006", "ボドゲやる人〜", "ラウンジ",
                nextHour, Date(nextHour.time + 3 * 3_600_000L), 5,
                "初心者向けの軽いゲームから始めます", mutableListOf("res_002", "res_012"),
            ),
            MockSocialState.GatheringRow(
                "gath_2", "res_005", "共用キッチンで餃子パーティー", "共用キッチン",
                at(1, 18, 30), at(1, 21), 6,
                "材料費 300 円くらい", mutableListOf("res_010", "res_004", "res_009"),
            ),
            MockSocialState.GatheringRow(
                "gath_3", "res_009", "朝ラン 5km", "1F エントランス",
                at(2, 6, 30), at(2, 7, 30), null, null, mutableListOf(),
            ),
        )

        state.threads += listOf(
            MockSocialState.ThreadRow("pp_1", myId, "res_007", "夜更かしのフクロウ", "春の風見鶏", iso(minutesAgo = 60 * 48)),
            MockSocialState.ThreadRow("pp_2", "res_009", myId, "ひなたぼっこ", "迷子の灯台", iso(minutesAgo = 180)),
        )
        state.letters += listOf(
            MockSocialState.LetterRow(
                "ltr_1", "pp_1", myId,
                "はじめまして。カレッジに住んでいる誰かさんへ。最近ハマっていることはありますか？",
                iso(minutesAgo = 60 * 48), iso(minutesAgo = 60 * 30),
            ),
            MockSocialState.LetterRow(
                "ltr_2", "pp_1", "res_007",
                "はじめまして！最近は朝の散歩にハマっています。下北の朝は静かで好きです。あなたは？",
                iso(minutesAgo = 60 * 24), iso(minutesAgo = 60 * 20),
            ),
            MockSocialState.LetterRow(
                "ltr_3", "pp_2", "res_009",
                "突然のお手紙すみません。最近ちょっと疲れ気味で…元気が出ることって何かありますか？",
                iso(minutesAgo = 180), null,
            ),
        )
        return state
    }

    // MARK: - いまひま・カレンダー招待

    data class HimaStatusRow(
        val id: String,
        val residentId: String,
        val message: String,
        val expiresAt: Date,
        val createdAt: Date,
    )

    data class HimaInviteRow(
        val id: String,
        val statusId: String,
        val inviterId: String,
        val message: String,
        val createdAt: Date,
    )

    val himaInviters = listOf(
        "res_011" to "銭湯行きません？",
        "res_005" to "一緒に夕飯作りましょう〜",
        "res_002" to "ラウンジでコーヒー飲もう",
    )

    fun himaStatuses(): List<HimaStatusRow> = listOf(
        hima("res_002", "ラウンジでコーヒー飲んでます", minutesAgo = 10, expiresInMinutes = 120),
        hima("res_005", "夕飯一緒に作る人〜", minutesAgo = 30, expiresInMinutes = 180),
        hima("res_010", "屋上で一杯どうですか", minutesAgo = 5, expiresInMinutes = 60),
    )

    private fun hima(residentId: String, message: String, minutesAgo: Int, expiresInMinutes: Int): HimaStatusRow {
        val now = System.currentTimeMillis()
        return HimaStatusRow(
            "hima_$residentId", residentId, message,
            Date(now + expiresInMinutes * 60_000L), Date(now - minutesAgo * 60_000L),
        )
    }

    val inviteGroups = listOf(
        InviteGroup("grp_001", "3F のみんな", listOf("misaki.sato@hlab.college", "kenta.suzuki@hlab.college")),
    )

    // MARK: - カレンダー

    private val calendarOptions = listOf(
        "event" to "000_イベントカレンダー",
        "house" to "001_ハウス/委員会",
        "private" to "プライベート",
    )

    val postConfig: JsonObject = buildJsonObject {
        put("calendars", buildJsonArray {
            calendarOptions.forEach { (key, name) -> addJsonObject { put("key", key); put("name", name) } }
        })
        put("rooms", buildJsonArray {
            listOf(
                "ラウンジ" to "lounge@hlab.college",
                "シアタールーム" to "theater@hlab.college",
                "屋上" to "rooftop@hlab.college",
            ).forEach { (label, email) -> addJsonObject { put("label", label); put("email", email) } }
        })
    }

    fun calendarName(key: String): String = calendarOptions.firstOrNull { it.first == key }?.second ?: key

    private data class EventSpec(
        val day: Int, val start: String, val end: String, val title: String,
        val location: String, val house: Boolean, val color: String,
    )

    /** 今日を起点に 2 週間分のイベントを作る */
    fun events(): MutableList<CalendarEvent> {
        val specs = listOf(
            // 過去のイベント（日記タブの「イベント」でクリップを撮る対象）
            EventSpec(-1, "19:00", "21:30", "鍋パーティー", "共用キッチン", false, "#F59E0B"),
            EventSpec(-4, "14:00", "17:00", "下北沢 古着屋めぐり", "1F エントランス集合", false, "#10B981"),
            EventSpec(-8, "18:00", "21:00", "屋上で月見会", "屋上", false, "#8B5CF6"),
            EventSpec(0, "19:00", "20:30", "【全員】ハウスミーティング", "ラウンジ", true, "#CB1B3B"),
            EventSpec(0, "21:00", "23:00", "映画上映会『下北沢物語』", "シアタールーム", false, "#3B82F6"),
            EventSpec(1, "07:00", "08:00", "朝ヨガ", "屋上", false, "#10B981"),
            EventSpec(2, "19:30", "21:00", "コーヒーチャット交流会", "ラウンジ", false, "#8B5CF6"),
            EventSpec(3, "18:00", "21:00", "料理会：スパイスカレー", "共用キッチン", false, "#F59E0B"),
            EventSpec(4, "20:00", "22:00", "ボードゲームナイト", "ラウンジ", false, "#3B82F6"),
            EventSpec(5, "13:00", "16:00", "下北沢まち歩き", "1F エントランス集合", false, "#10B981"),
            EventSpec(7, "10:00", "12:00", "【新入生】オリエンテーション", "ラウンジ", true, "#CB1B3B"),
            EventSpec(8, "19:00", "20:30", "読書会", "ライブラリー", false, "#8B5CF6"),
            EventSpec(10, "17:00", "20:00", "屋上BBQ", "屋上", false, "#F59E0B"),
            EventSpec(12, "19:00", "21:00", "広報委員会", "会議室", true, "#64748B"),
            EventSpec(13, "18:30", "20:30", "思い出ビデオ上映会", "シアタールーム", false, "#3B82F6"),
        )
        val today = DateUtil.startOfDay(Date())
        val events = specs.mapIndexed { index, spec ->
            val key = DateUtil.dateKey(DateUtil.addDays(today, spec.day))
            CalendarEvent(
                id = "evt_" + String.format(Locale.US, "%03d", index + 1),
                calendarName = if (spec.house) "001_ハウス/委員会" else "000_イベントカレンダー",
                title = spec.title,
                description = "モックデータのイベントです。",
                location = spec.location,
                startISO = DateUtil.iso(key, spec.start),
                endISO = DateUtil.iso(key, spec.end),
                dateKey = key, startTime = spec.start, endTime = spec.end,
                displayDate = displayDate(key), isAllDay = false, color = spec.color,
            )
        }.toMutableList()
        val allDayKey = DateUtil.dateKey(DateUtil.addDays(today, 6))
        events += CalendarEvent(
            id = "evt_allday", calendarName = "001_ハウス/委員会", title = "大掃除デー",
            description = "共用部の大掃除です。", location = "全館",
            startISO = DateUtil.iso(allDayKey, "00:00"), endISO = DateUtil.iso(allDayKey, "23:59"),
            dateKey = allDayKey, startTime = "", endTime = "", displayDate = displayDate(allDayKey),
            isAllDay = true, color = "#64748B",
        )
        return events
    }

    // MARK: - ユーティリティ

    fun iso(minutesAgo: Int): String = ISODate.string(Date(System.currentTimeMillis() - minutesAgo * 60_000L))

    /** yyyy-MM-dd → M/d */
    fun displayDate(dateKey: String): String {
        val parts = dateKey.split("-").mapNotNull { it.toIntOrNull() }
        if (parts.size != 3) return ""
        return "${parts[1]}/${parts[2]}"
    }

    /** ISO → HH:mm（ローカル時刻） */
    fun hhmm(iso: String): String {
        val date = ISODate.parse(iso) ?: return ""
        return DateUtil.format(date, "HH:mm")
    }
}
