package college.hlab.collegeapp.infrastructure.mock

import college.hlab.collegeapp.domain.LaundryMachine
import college.hlab.collegeapp.infrastructure.mock.MockBackend.el
import college.hlab.collegeapp.infrastructure.mock.MockBackend.error
import college.hlab.collegeapp.infrastructure.mock.MockBackend.json
import college.hlab.collegeapp.infrastructure.mock.MockBackend.obj
import college.hlab.collegeapp.shared.ISODate
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import java.util.Date

/** ランドリーのインメモリ状態（`laundry_machines` に対応）。startedBy は API と同じく「自分か」に直して返す */
class MockLaundryState {
    data class Row(
        val id: String,
        val room: LaundryMachine.Room,
        val kind: LaundryMachine.Kind,
        val number: Int,
        var status: LaundryMachine.Status = LaundryMachine.Status.available,
        var finishedAt: Date? = null,
        var comment: String? = null,
        var startedBy: String? = null,
        var updatedAt: Date = Date(),
    )

    val machines = mutableListOf<Row>()
    var seeded = false
}

/**
 * `/laundry-machines`（ランドリーの使用状況。自己申告式）。
 * サーバー（`services/api/application/laundry.ts`）と同じ規則・同じエラーを返す
 */
internal fun MockBackend.laundryAPI(method: String, path: List<String>, input: JsonObject): MockBackend.Reply {
    seedLaundryIfNeeded()
    val id = path.getOrNull(1)
    val action = path.getOrNull(2)
    val now = Date()

    if (method == "GET" && id == null) {
        return json(obj("machines" to el(laundry.machines.map { present(it, now) })))
    }
    val row = laundry.machines.firstOrNull { it.id == id } ?: return error(404, "その機械は見つかりません")

    when {
        method == "POST" && action == "start" -> {
            if (row.status != LaundryMachine.Status.available) return error(409, "この機械はいま使えません")
            row.status = LaundryMachine.Status.active
            row.finishedAt = Date(now.time + row.kind.durationMinutes * 60_000L)
            row.startedBy = myId
        }

        method == "POST" && action == "pickup" -> {
            if (row.status != LaundryMachine.Status.active) return error(409, "この機械は使用中ではありません")
            row.status = LaundryMachine.Status.available
            row.finishedAt = null
            row.comment = null
            row.startedBy = null
        }

        method == "PATCH" && action == null -> {
            val hasComment = input.containsKey("comment")
            val hasStatus = input.containsKey("status")
            if (!hasComment && !hasStatus) return error(400, "変更する項目がありません")
            var comment = row.comment
            if (hasComment) {
                val raw = if (input["comment"] is JsonNull) "" else input.str("comment") ?: return error(400, "コメントが不正です")
                val text = raw.trim()
                if (text.length > 100) return error(400, "コメントは100文字以内にしてください")
                comment = text.ifEmpty { null }
            }
            if (hasStatus) {
                val status = when (input.str("status")) {
                    "available" -> LaundryMachine.Status.available
                    "error" -> LaundryMachine.Status.error
                    "outOfOrder" -> LaundryMachine.Status.outOfOrder
                    else -> return error(400, "status は available・error・outOfOrder のどれかです")
                }
                row.status = status
                row.finishedAt = null
                row.startedBy = null
                if (status == LaundryMachine.Status.available && !hasComment) comment = null
            }
            row.comment = comment
        }

        else -> return MockBackend.notFound()
    }
    row.updatedAt = now
    return json(obj("machine" to el(present(row, now))))
}

private fun MockBackend.present(row: MockLaundryState.Row, now: Date): LaundryMachine {
    val end = row.finishedAt
    val finished = row.status == LaundryMachine.Status.active && end != null && !end.after(now)
    return LaundryMachine(
        id = row.id,
        room = row.room,
        kind = row.kind,
        number = row.number,
        status = if (finished) LaundryMachine.Status.finished else row.status,
        finishedAt = end?.let { ISODate.string(it) },
        comment = row.comment,
        startedByMe = row.startedBy != null && row.startedBy == myId,
        updatedAt = ISODate.string(row.updatedAt),
    )
}

/** 男女それぞれ 洗濯機 S 9 台・A 4 台・乾燥機 4 台。いくつかは使用中・完了・使用不可にしておく */
private fun MockBackend.seedLaundryIfNeeded() {
    if (laundry.seeded) return
    laundry.seeded = true
    val prefixes = mapOf(
        LaundryMachine.Kind.washerS to ("washer-s" to 9),
        LaundryMachine.Kind.washerA to ("washer-a" to 4),
        LaundryMachine.Kind.dryer to ("dryer-" to 4),
    )
    for (room in LaundryMachine.Room.entries) {
        for ((kind, spec) in prefixes) {
            for (n in 1..spec.second) {
                laundry.machines += MockLaundryState.Row("${room.name}-${spec.first}$n", room, kind, n)
            }
        }
    }
    val now = Date().time
    fun set(id: String, minutesLeft: Int, mine: Boolean = false, comment: String? = null) {
        val row = laundry.machines.first { it.id == id }
        row.status = LaundryMachine.Status.active
        row.finishedAt = Date(now + minutesLeft * 60_000L)
        row.startedBy = if (mine) myId else "someone-else"
        row.comment = comment
    }
    set("men-washer-s2", 42)
    set("men-washer-s3", 12, mine = true)
    set("men-washer-s5", -25, comment = "取りに行けないので、終わっていたら出しておいてください")
    set("men-washer-a1", 55)
    set("men-dryer-1", 70)
    set("women-washer-s1", 33)
    set("women-washer-s4", -5)
    set("women-dryer-2", 81)
    laundry.machines.first { it.id == "men-washer-s7" }.apply {
        status = LaundryMachine.Status.outOfOrder
        comment = "ドアが閉まらない"
    }
    laundry.machines.first { it.id == "women-dryer-4" }.apply {
        status = LaundryMachine.Status.error
        comment = "E-03 が出ている"
    }
}
