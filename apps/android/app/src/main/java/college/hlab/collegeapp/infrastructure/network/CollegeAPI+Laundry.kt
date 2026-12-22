package college.hlab.collegeapp.infrastructure.network

import college.hlab.collegeapp.domain.LaundryMachine
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

// ランドリーの使用状況（`/laundry-machines`）

@Serializable
private data class LaundryMachinesResponse(val machines: List<LaundryMachine> = emptyList())

@Serializable
private data class LaundryMachineResponse(val machine: LaundryMachine)

/** GET /laundry-machines — 男女両方の全台 */
suspend fun CollegeAPI.laundryMachines(): List<LaundryMachine> =
    send<LaundryMachinesResponse>("/laundry-machines").machines

/** POST /laundry-machines/:id/start — 使い始める（空きのときだけ。終了予定はサーバーが決める） */
suspend fun CollegeAPI.startLaundryMachine(id: String): LaundryMachine =
    send<LaundryMachineResponse>("/laundry-machines/$id/start", "POST").machine

/** POST /laundry-machines/:id/pickup — 取り出した（使用中・完了 → 空き） */
suspend fun CollegeAPI.pickUpLaundry(id: String): LaundryMachine =
    send<LaundryMachineResponse>("/laundry-machines/$id/pickup", "POST").machine

/** 「状態を変える」で選べる状態 */
enum class LaundryStatusChange { available, error, outOfOrder }

/**
 * PATCH /laundry-machines/:id — 状態（空き・エラー・使用不可）とコメントを変える。
 * comment を変えないときは `updateComment = false`。空文字を送るとコメントを消す
 */
suspend fun CollegeAPI.updateLaundryMachine(
    id: String,
    status: LaundryStatusChange? = null,
    comment: String? = null,
    updateComment: Boolean = false,
): LaundryMachine =
    send<LaundryMachineResponse>("/laundry-machines/$id", "PATCH", json = buildJsonObject {
        if (status != null) put("status", status.name)
        if (updateComment) {
            if (comment == null) put("comment", JsonNull) else put("comment", comment)
        }
    }).machine
