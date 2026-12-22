import Foundation
import Observation

/// ランドリーの使用状況。画面を開いている間は 60 秒ごとに読み直す（`LaundryScreen`）。
/// 自分が開始した機械は、終了予定の時刻にローカル通知を出す（`LaundryReminders`）
@MainActor
@Observable
final class LaundryStore {
    private(set) var machines: [LaundryMachine] = []
    private(set) var loading = true
    private(set) var error: String?

    private static let roomKey = "laundry.room"

    /// 表示する部屋（男子 / 女子）。前回選んだものを覚えておく
    var room: LaundryMachine.Room = UserDefaults.standard.string(forKey: LaundryStore.roomKey)
        .flatMap(LaundryMachine.Room.init) ?? .men {
        didSet { UserDefaults.standard.set(room.rawValue, forKey: Self.roomKey) }
    }

    func machines(in room: LaundryMachine.Room, kind: LaundryMachine.Kind) -> [LaundryMachine] {
        machines.filter { $0.room == room && $0.kind == kind }
    }

    func load() async {
        error = nil
        do {
            machines = try await CollegeAPI.laundryMachines()
            await LaundryReminders.reconcile(machines)
        } catch {
            self.error = error.localizedDescription
        }
        loading = false
    }

    func start(_ machine: LaundryMachine) async throws {
        let updated = try await CollegeAPI.startLaundryMachine(id: machine.id)
        replace(updated)
        await LaundryReminders.schedule(updated)
    }

    func pickUp(_ machine: LaundryMachine) async throws {
        replace(try await CollegeAPI.pickUpLaundry(id: machine.id))
        LaundryReminders.cancel(machineId: machine.id)
    }

    func change(_ machine: LaundryMachine, to status: CollegeAPI.LaundryStatusChange) async throws {
        replace(try await CollegeAPI.updateLaundryMachine(id: machine.id, status: status))
        LaundryReminders.cancel(machineId: machine.id)
    }

    func updateComment(_ machine: LaundryMachine, comment: String) async throws {
        replace(try await CollegeAPI.updateLaundryMachine(id: machine.id, comment: comment))
    }

    private func replace(_ machine: LaundryMachine) {
        if let index = machines.firstIndex(where: { $0.id == machine.id }) {
            machines[index] = machine
        } else {
            machines.append(machine)
        }
    }
}
