import Foundation

/// ランドリー（4 階。男女別）の 1 台。使用状況は寮生が自分で「開始」「取り出した」を押す自己申告式。
/// 誰が使っているかはサーバーが返さない（自分かどうかの `startedByMe` だけ）
struct LaundryMachine: Codable, Identifiable, Hashable {
    enum Room: String, Codable, CaseIterable, Identifiable {
        case men, women
        var id: String { rawValue }
        var label: String { self == .men ? "男子" : "女子" }
    }

    enum Kind: String, Codable, CaseIterable {
        case washerS, washerA, dryer
        /// 1 回の運転の長さ（サーバーと同じ。洗濯機 60 分・乾燥機 90 分）
        var durationMinutes: Int { self == .dryer ? 90 : 60 }
    }

    enum Status: String, Codable {
        case available, active, finished, error, outOfOrder
    }

    let id: String
    let room: Room
    let kind: Kind
    let number: Int
    let status: Status
    let finishedAt: String?
    let comment: String?
    let startedByMe: Bool
    let updatedAt: String

    var finishDate: Date? { finishedAt.flatMap(ISODate.parse) }

    /// 使用中で終了予定を過ぎたものは「完了」として扱う（サーバーも同じ判定。取得後に時間が経ったとき用）
    func currentStatus(now: Date = Date()) -> Status {
        if status == .active, let end = finishDate, end <= now { return .finished }
        return status
    }

    /// 残り時間（分。切り上げ）。使用中でなければ nil
    func remainingMinutes(now: Date = Date()) -> Int? {
        guard currentStatus(now: now) == .active, let end = finishDate else { return nil }
        return max(1, Int((end.timeIntervalSince(now) / 60).rounded(.up)))
    }

    /// 見取り図のセルの名前（旧 Web 版の「洗濯機 (S)」に番号を足したもの。「洗濯機 (S1)」「乾燥機 (3)」）
    var floorLabel: String {
        switch kind {
        case .washerS: return "洗濯機 (S\(number))"
        case .washerA: return "洗濯機 (A\(number))"
        case .dryer: return "乾燥機 (\(number))"
        }
    }

    /// 正式な名前（「洗濯機 S1」「乾燥機 2」）
    var name: String {
        switch kind {
        case .washerS: return "洗濯機 S\(number)"
        case .washerA: return "洗濯機 A\(number)"
        case .dryer: return "乾燥機 \(number)"
        }
    }
}
