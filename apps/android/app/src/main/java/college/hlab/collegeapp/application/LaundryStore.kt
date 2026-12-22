package college.hlab.collegeapp.application

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import college.hlab.collegeapp.domain.LaundryMachine
import college.hlab.collegeapp.infrastructure.network.CollegeAPI
import college.hlab.collegeapp.infrastructure.network.LaundryStatusChange
import college.hlab.collegeapp.infrastructure.network.laundryMachines
import college.hlab.collegeapp.infrastructure.network.pickUpLaundry
import college.hlab.collegeapp.infrastructure.network.startLaundryMachine
import college.hlab.collegeapp.infrastructure.network.updateLaundryMachine
import college.hlab.collegeapp.infrastructure.notifications.LaundryReminders
import college.hlab.collegeapp.infrastructure.persistence.Defaults

/**
 * ランドリーの使用状況（自己申告式）。
 * 自分が開始した機械は、終了予定時刻に端末内の通知（`LaundryReminders`）を出す
 */
class LaundryStore {
    var machines by mutableStateOf<List<LaundryMachine>>(emptyList())
        private set
    var loading by mutableStateOf(true)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    /** 表示中の部屋（男子 / 女子）。前回の選択を覚えておく */
    var room by mutableStateOf(
        Defaults.prefs.getString(ROOM_KEY, null)
            ?.let { key -> LaundryMachine.Room.entries.firstOrNull { it.name == key } }
            ?: LaundryMachine.Room.men,
    )
        private set

    fun selectRoom(room: LaundryMachine.Room) {
        this.room = room
        Defaults.prefs.edit().putString(ROOM_KEY, room.name).apply()
    }

    fun machines(room: LaundryMachine.Room, kind: LaundryMachine.Kind): List<LaundryMachine> =
        machines.filter { it.room == room && it.kind == kind }

    suspend fun load() {
        try {
            val list = CollegeAPI.laundryMachines()
            machines = list
            error = null
            LaundryReminders.reconcile(list)
        } catch (e: Exception) {
            error = e.message
        }
        loading = false
    }

    suspend fun start(machine: LaundryMachine) = apply(CollegeAPI.startLaundryMachine(machine.id))

    suspend fun pickUp(machine: LaundryMachine) = apply(CollegeAPI.pickUpLaundry(machine.id))

    suspend fun changeStatus(machine: LaundryMachine, status: LaundryStatusChange) =
        apply(CollegeAPI.updateLaundryMachine(machine.id, status = status))

    suspend fun updateComment(machine: LaundryMachine, comment: String) =
        apply(CollegeAPI.updateLaundryMachine(machine.id, comment = comment.trim(), updateComment = true))

    private fun apply(updated: LaundryMachine) {
        machines = machines.map { if (it.id == updated.id) updated else it }
        LaundryReminders.update(updated)
    }

    companion object {
        private const val ROOM_KEY = "laundry.room"
        const val COMMENT_MAX = 100
    }
}
