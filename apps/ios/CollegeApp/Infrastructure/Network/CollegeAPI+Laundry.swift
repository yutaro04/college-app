import Foundation

/// ランドリーの使用状況（`/laundry-machines`）
extension CollegeAPI {
    private struct MachineResponse: Decodable { let machine: LaundryMachine }

    /// GET /laundry-machines — 男女両方の全台
    static func laundryMachines() async throws -> [LaundryMachine] {
        struct Response: Decodable { let machines: [LaundryMachine] }
        let body: Response = try await send(path: "/laundry-machines")
        return body.machines
    }

    /// POST /laundry-machines/:id/start — 使い始める（空きのときだけ。終了予定はサーバーが決める）
    static func startLaundryMachine(id: String) async throws -> LaundryMachine {
        let body: MachineResponse = try await send(path: "/laundry-machines/\(id)/start", method: "POST")
        return body.machine
    }

    /// POST /laundry-machines/:id/pickup — 取り出した（使用中・完了 → 空き）
    static func pickUpLaundry(id: String) async throws -> LaundryMachine {
        let body: MachineResponse = try await send(path: "/laundry-machines/\(id)/pickup", method: "POST")
        return body.machine
    }

    /// 状態として選べるもの（`PATCH` の status）
    enum LaundryStatusChange: String, Encodable {
        case available, error, outOfOrder
    }

    /// PATCH /laundry-machines/:id — 状態とコメントを変える（コメントの nil は送らない。消すときは空文字）
    static func updateLaundryMachine(
        id: String, status: LaundryStatusChange? = nil, comment: String? = nil
    ) async throws -> LaundryMachine {
        struct Body: Encodable {
            let status: LaundryStatusChange?
            let comment: String?
        }
        let body: MachineResponse = try await send(
            path: "/laundry-machines/\(id)", method: "PATCH", json: Body(status: status, comment: comment)
        )
        return body.machine
    }
}
