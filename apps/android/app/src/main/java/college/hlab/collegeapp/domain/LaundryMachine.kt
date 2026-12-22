package college.hlab.collegeapp.domain

import college.hlab.collegeapp.shared.ISODate
import kotlinx.serialization.Serializable
import java.util.Date

/**
 * ランドリー（4 階。男女別）の洗濯機・乾燥機 1 台（`GET /laundry-machines`）。
 * 使用状況は寮生が自分で「開始」「取り出した」を押す自己申告式
 */
@Serializable
data class LaundryMachine(
    val id: String,
    val room: Room = Room.men,
    val kind: Kind = Kind.washerS,
    val number: Int = 0,
    val status: Status = Status.available,
    val finishedAt: String? = null,
    val comment: String? = null,
    /** 開始したのが自分か（誰が使っているかは API が返さない） */
    val startedByMe: Boolean = false,
    val updatedAt: String = "",
) {
    @Serializable
    enum class Room(val label: String) {
        men("男子"),
        women("女子"),
    }

    @Serializable
    enum class Kind {
        washerS,
        washerA,
        dryer,
        ;

        val isWasher: Boolean get() = this != dryer
        /** 1 回の運転の長さ（サーバーと同じ。洗濯機 60 分・乾燥機 90 分） */
        val durationMinutes: Int get() = if (this == dryer) 90 else 60
    }

    @Serializable
    enum class Status { available, active, finished, error, outOfOrder }

    val finishedDate: Date? get() = ISODate.parse(finishedAt)

    /** 終了予定を過ぎた使用中は「完了（取り出し待ち）」として扱う（サーバーも同じ判定をするが、表示中に時間が進むため） */
    fun effectiveStatus(now: Date = Date()): Status {
        val end = finishedDate
        return if (status == Status.active && end != null && !end.after(now)) Status.finished else status
    }

    /** 終了までの残り分（使用中のときだけ） */
    fun remainingMinutes(now: Date = Date()): Int? {
        if (effectiveStatus(now) != Status.active) return null
        val end = finishedDate ?: return null
        return ((end.time - now.time + 59_999) / 60_000).toInt().coerceAtLeast(0)
    }

    /** 見取り図のセルの名前（旧 Web 版と同じ書き方。「洗濯機 (S1)」「乾燥機 (3)」） */
    val floorLabel: String
        get() = when (kind) {
            Kind.washerS -> "洗濯機 (S$number)"
            Kind.washerA -> "洗濯機 (A$number)"
            Kind.dryer -> "乾燥機 ($number)"
        }

    /** 詳細・通知での名前（「洗濯機 S1」「乾燥機 2」） */
    val displayName: String
        get() = when (kind) {
            Kind.washerS -> "洗濯機 S$number"
            Kind.washerA -> "洗濯機 A$number"
            Kind.dryer -> "乾燥機 $number"
        }
}
