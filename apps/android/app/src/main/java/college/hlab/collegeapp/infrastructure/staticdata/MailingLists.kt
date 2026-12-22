package college.hlab.collegeapp.infrastructure.staticdata

/** Web 版 `src/lib/mailingLists.ts` の移植。イベント招待の予測変換に使う */
data class MailingList(val category: String, val label: String, val email: String) {
    val id: String get() = email
}

object MailingLists {
    val all: List<MailingList> = listOf(
        MailingList("カレッジコミュニティ", "カレッジ生", "scholars@hlab.college"),
        MailingList("カレッジコミュニティ", "チューター", "tutors‐shimokita@hlab.college"),
        MailingList("カレッジコミュニティ", "コーディネーター", "coordinators‐shimokita@hlab.college"),
        MailingList("カレッジコミュニティ", "HLABスタッフ", "staff@h-lab.co"),
        MailingList("ハウス", "ハウスA", "house-a-shimokita@hlab.college"),
        MailingList("ハウス", "ハウスB", "house-b-shimokita@hlab.college"),
        MailingList("ハウス", "ハウスC", "house-c-shimokita@hlab.college"),
        MailingList("ハウス", "ハウスD", "house-d-shimokita@hlab.college"),
        MailingList("ハウス", "ハウスE", "house-e-shimokita@hlab.college"),
        MailingList("ハウス", "ハウスF", "house-f-shimokita@hlab.college"),
        MailingList("ハウス", "ハウスG", "house-g-shimokita@hlab.college"),
        MailingList("カレッジ委員会", "CIC", "incubator-capital-shimokita@hlab.college"),
        MailingList("カレッジ委員会", "シモキタ連携", "shimokita-collab-shimokita@hlab.college"),
        MailingList("カレッジ委員会", "シーズンイベント", "event-shimokita@hlab.college"),
        MailingList("カレッジ委員会", "アラムナイマネジメント", "alumni‐management-shimokita@hlab.college"),
        MailingList("カレッジ委員会", "ウェルカム", "welcome-shimokita@hlab.college"),
        MailingList("カレッジ委員会", "図書", "books-shimokita@hlab.college"),
        MailingList("カレッジ委員会", "タレント省", "talent-shimokita@hlab.college"),
        MailingList("カレッジ委員会", "Archive?", "archive-shimokita@hlab.college"),
    )
}
