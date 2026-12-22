import Foundation

/// ランドリーのインメモリ状態（`laundry_machines` に対応）
struct MockLaundryState {
    struct Row {
        let id: String
        let room: LaundryMachine.Room
        let kind: LaundryMachine.Kind
        let number: Int
        /// 保存する状態（finished は持たない。active で終了予定を過ぎたものを finished として返す）
        var status: LaundryMachine.Status = .available
        var finishedAt: Date?
        var comment: String?
        var startedBy: String?
        var updatedAt = Date()
    }

    var rows: [Row] = []
    var seeded = false
}

/// `/laundry-machines`（自己申告式のランドリー）。ルールは `services/api/application/laundry.ts` と同じ
extension MockBackend {
    func laundryAPI(method: String, path: [String], input: [String: Any]) -> Reply {
        seedLaundryIfNeeded()
        let rest = Array(path.dropFirst())
        let id = rest.first ?? ""
        let action = rest.count > 1 ? rest[1] : ""

        if method == "GET", rest.isEmpty {
            return json(["machines": laundry.rows.map(laundryJSON)])
        }
        guard let index = laundry.rows.firstIndex(where: { $0.id == id }) else { return error(404, "その機械は見つかりません") }
        let now = Date()
        var row = laundry.rows[index]

        switch (method, action) {
        case ("POST", "start"):
            guard row.status == .available else { return error(409, "この機械はいま使えません") }
            row.status = .active
            row.finishedAt = now.addingTimeInterval(TimeInterval(row.kind.durationMinutes * 60))
            row.startedBy = myId

        case ("POST", "pickup"):
            guard row.status == .active else { return error(409, "この機械は使用中ではありません") }
            row.status = .available
            row.finishedAt = nil
            row.comment = nil
            row.startedBy = nil

        case ("PATCH", ""):
            let hasComment = input.keys.contains("comment")
            let hasStatus = input.keys.contains("status")
            guard hasComment || hasStatus else { return error(400, "変更する項目がありません") }
            if hasComment {
                let text = (input["comment"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                guard text.count <= 100 else { return error(400, "コメントは100文字以内にしてください") }
                row.comment = text.isEmpty ? nil : text
            }
            if hasStatus {
                let next: LaundryMachine.Status
                switch input["status"] as? String {
                case "available": next = .available
                case "error": next = .error
                case "outOfOrder": next = .outOfOrder
                default: return error(400, "status は available・error・outOfOrder のどれかです")
                }
                row.status = next
                row.finishedAt = nil
                row.startedBy = nil
                if next == .available, !hasComment { row.comment = nil }
            }

        default:
            return notFound()
        }
        row.updatedAt = now
        laundry.rows[index] = row
        return json(["machine": laundryJSON(row)])
    }

    private func laundryJSON(_ row: MockLaundryState.Row) -> [String: Any] {
        let finished = row.status == .active && (row.finishedAt.map { $0 <= Date() } ?? false)
        return [
            "id": row.id, "room": row.room.rawValue, "kind": row.kind.rawValue, "number": row.number,
            "status": finished ? LaundryMachine.Status.finished.rawValue : row.status.rawValue,
            "finishedAt": row.finishedAt.map(ISODate.string(from:)) ?? NSNull(),
            "comment": row.comment ?? NSNull(),
            "startedByMe": row.startedBy == myId,
            "updatedAt": ISODate.string(from: row.updatedAt),
        ]
    }

    /// 全 34 台（男女別に洗濯機 S 9 台・A 4 台・乾燥機 4 台）。いくつかを使用中・完了・使用不可にしておく
    private func seedLaundryIfNeeded() {
        guard !laundry.seeded else { return }
        laundry.seeded = true
        let now = Date()
        for room in LaundryMachine.Room.allCases {
            for (kind, prefix, count) in [
                (LaundryMachine.Kind.washerS, "washer-s", 9), (.washerA, "washer-a", 4), (.dryer, "dryer-", 4),
            ] {
                for number in 1...count {
                    laundry.rows.append(.init(id: "\(room.rawValue)-\(prefix)\(number)", room: room, kind: kind, number: number))
                }
            }
        }
        func set(_ id: String, _ change: (inout MockLaundryState.Row) -> Void) {
            guard let i = laundry.rows.firstIndex(where: { $0.id == id }) else { return }
            change(&laundry.rows[i])
        }
        let other = MockSeed.residents.first { $0.id != myId }?.id
        // 自分が使用中（あと 12 分）
        set("men-washer-s2") { $0.status = .active; $0.finishedAt = now.addingTimeInterval(12 * 60); $0.startedBy = self.myId }
        // 他の人が使用中
        set("men-washer-s3") { $0.status = .active; $0.finishedAt = now.addingTimeInterval(41 * 60); $0.startedBy = other }
        set("men-washer-a1") { $0.status = .active; $0.finishedAt = now.addingTimeInterval(5 * 60); $0.startedBy = other }
        set("men-dryer-1") { $0.status = .active; $0.finishedAt = now.addingTimeInterval(73 * 60); $0.startedBy = other }
        // 終わったのに取り出されていない
        set("men-washer-s5") {
            $0.status = .active; $0.finishedAt = now.addingTimeInterval(-25 * 60); $0.startedBy = other
            $0.comment = "取り出し忘れていたら声をかけてください"
        }
        set("men-washer-s7") { $0.status = .outOfOrder; $0.comment = "ドアが閉まらない" }
        set("men-dryer-3") { $0.status = .error; $0.comment = "E3 が出て止まる" }
        set("women-washer-s1") { $0.status = .active; $0.finishedAt = now.addingTimeInterval(30 * 60); $0.startedBy = other }
        set("women-dryer-2") { $0.status = .active; $0.finishedAt = now.addingTimeInterval(-5 * 60); $0.startedBy = other }
    }
}
