import SwiftUI

/// ランドリータブ。旧 Web 版（collegeCalendar/frontend の `LaundryRoom.tsx`）と同じく、
/// 4 階のランドリーの実際の並び（左の壁・通路・右の壁・入口）で洗濯機と乾燥機を見せる。
/// 使用状況は寮生が自分で「開始」「取り出した」を押す自己申告式。
/// 開いている間は 60 秒ごとに読み直し、残り時間は 30 秒ごとに手元で進める
struct LaundryScreen: View {
    @Environment(AuthStore.self) private var auth
    @Environment(LaundryStore.self) private var store

    @State private var selected: SelectedMachine?
    @State private var shownComment: String?

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                AppTopBar("ランドリー") {
                    if auth.isSignedIn {
                        TopBarIconButton("arrow.clockwise") { Task { await store.load() } }
                            .accessibilityLabel("再読み込み")
                    }
                }
                if auth.isSignedIn {
                    UnderlineTabs(selection: Bindable(store).room)
                    page
                } else {
                    LoginView()
                }
            }
            .background(DS.background)
            .toolbar(.hidden, for: .navigationBar)
            .sheet(item: $selected) { selection in
                LaundryMachineSheet(machineId: selection.id)
            }
            .alert("コメント", isPresented: Binding(
                get: { shownComment != nil },
                set: { if !$0 { shownComment = nil } }
            )) {
                Button("閉じる", role: .cancel) {}
            } message: {
                Text(shownComment ?? "")
            }
        }
        // 開いている間だけ 60 秒ごとに読み直す（タブを離れると task が止まる）
        .task(id: auth.session?.user.id) {
            guard auth.isSignedIn else { return }
            while !Task.isCancelled {
                await store.load()
                try? await Task.sleep(for: .seconds(60))
            }
        }
    }

    private var page: some View {
        TimelineView(.periodic(from: .now, by: 30)) { context in
            ScrollView {
                VStack(spacing: 0) {
                    if store.loading && store.machines.isEmpty {
                        ProgressView()
                            .padding(.vertical, 64)
                    } else if let error = store.error, store.machines.isEmpty {
                        VStack(spacing: 12) {
                            Text(error)
                                .font(DSFont.body)
                                .foregroundStyle(DS.textSecondary)
                                .multilineTextAlignment(.center)
                            SecondaryButton("再試行", size: .regular, fullWidth: false) { Task { await store.load() } }
                        }
                        .padding(.vertical, 64)
                    } else {
                        FloorPlan(
                            room: store.room,
                            machines: store.machines,
                            now: context.date,
                            onSelect: { selected = SelectedMachine(id: $0.id) },
                            onShowComment: { shownComment = $0 }
                        )
                    }
                }
                .padding(.horizontal, DS.screenPadding)
                .padding(.top, 16)
                .padding(.bottom, 32)
                .frame(maxWidth: 720)
                .frame(maxWidth: .infinity)
            }
            .refreshable { await store.load() }
        }
    }
}

/// 男子 / 女子 を文字のタブ＋下線で切り替える（DESIGN.md の骨組み）
extension LaundryMachine.Room: SegmentOption {}

private struct SelectedMachine: Identifiable {
    let id: String
}

/// 実際のランドリーの並び。左の壁は洗濯機 S と乾燥機が互い違い、右の壁は洗濯機 A1〜A4 と S6〜S9、手前が入口
private struct FloorPlan: View {
    let room: LaundryMachine.Room
    let machines: [LaundryMachine]
    let now: Date
    let onSelect: (LaundryMachine) -> Void
    let onShowComment: (String) -> Void

    private enum Side { case leading, trailing }

    /// 左の壁（上から）。S は通路側、乾燥機は壁側に寄せる
    private static let leftWall: [(suffix: String, side: Side)] = [
        ("washer-s1", .trailing), ("dryer-1", .leading),
        ("washer-s2", .trailing), ("dryer-2", .leading),
        ("washer-s3", .trailing), ("dryer-3", .leading),
        ("washer-s4", .trailing), ("dryer-4", .leading),
        ("washer-s5", .trailing),
    ]

    /// 右の壁（上から）
    private static let rightWall = [
        "washer-a1", "washer-a2", "washer-a3", "washer-a4",
        "washer-s6", "washer-s7", "washer-s8", "washer-s9",
    ]

    private func machine(_ suffix: String) -> LaundryMachine? {
        let id = "\(room.rawValue)-\(suffix)"
        return machines.first { $0.id == id }
    }

    var body: some View {
        VStack(spacing: 12) {
            HStack(alignment: .top, spacing: 12) {
                VStack(spacing: 6) {
                    ForEach(Self.leftWall, id: \.suffix) { slot in
                        if let machine = machine(slot.suffix) {
                            GeometryReader { geo in
                                cell(machine)
                                    .frame(width: geo.size.width * 0.85)
                                    .frame(maxWidth: .infinity, alignment: slot.side == .leading ? .leading : .trailing)
                            }
                            .frame(height: MachineCell.height)
                        }
                    }
                }
                .frame(maxWidth: .infinity)

                Aisle()
                    .frame(width: 32)

                VStack(spacing: 6) {
                    ForEach(Self.rightWall, id: \.self) { suffix in
                        if let machine = machine(suffix) {
                            cell(machine)
                        }
                    }
                }
                .frame(maxWidth: .infinity)
            }

            Entrance()
        }
        .padding(12)
        .padding(.bottom, 4)
        .background(DS.background, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).stroke(DS.hairline, lineWidth: 1))
    }

    private func cell(_ machine: LaundryMachine) -> some View {
        MachineCell(machine: machine, now: now, onShowComment: onShowComment)
            .contentShape(Rectangle())
            .onTapGesture { onSelect(machine) }
    }
}

/// 中央の通路（細い線と縦書きの「通路」）
private struct Aisle: View {
    var body: some View {
        VStack(spacing: 0) {
            line
            VStack(spacing: 3) {
                Text("通")
                Text("路")
            }
            .font(.system(size: 9))
            .foregroundStyle(Color(.quaternaryLabel))
            .padding(.vertical, 8)
            line
        }
        .padding(.vertical, 8)
    }

    private var line: some View {
        Rectangle()
            .fill(Color(.separator).opacity(0.5))
            .frame(width: 1)
            .frame(maxHeight: .infinity)
    }
}

/// 手前の入口（「—— 入口 ——」）
private struct Entrance: View {
    var body: some View {
        HStack(spacing: 8) {
            Rectangle().fill(Color(.separator)).frame(width: 48, height: 1)
            Text("入口")
                .font(.system(size: 10))
                .foregroundStyle(Color(.quaternaryLabel))
            Rectangle().fill(Color(.separator)).frame(width: 48, height: 1)
        }
    }
}

/// 状態ごとの色（旧 Web 版の Tailwind の色）
enum LaundryStatusStyle {
    static let gray = Color(red: 0.612, green: 0.639, blue: 0.686)   // gray-400
    static let blue = Color(red: 0.231, green: 0.510, blue: 0.965)   // blue-500
    static let blueIcon = Color(red: 0.376, green: 0.647, blue: 0.980) // blue-400
    static let green = Color(red: 0.133, green: 0.773, blue: 0.369)  // green-500
    static let amber = Color(red: 0.961, green: 0.620, blue: 0.043)  // amber-500
    static let amberIcon = Color(red: 0.984, green: 0.749, blue: 0.141) // amber-400
    static let red = Color(red: 0.937, green: 0.267, blue: 0.267)    // red-500

    static func text(_ status: LaundryMachine.Status) -> Color {
        switch status {
        case .available: return gray
        case .active: return blue
        case .finished: return green
        case .error: return amber
        case .outOfOrder: return red
        }
    }

    /// セルの地の色（ダークモードでも馴染むよう、状態の色を薄く敷く）
    static func background(_ status: LaundryMachine.Status) -> Color {
        switch status {
        case .available: return DS.raised.opacity(0.6)
        case .active: return blue.opacity(0.10)
        case .finished: return green.opacity(0.10)
        case .error: return amberIcon.opacity(0.14)
        case .outOfOrder: return red.opacity(0.10)
        }
    }

    static func label(_ status: LaundryMachine.Status) -> String {
        switch status {
        case .available: return "空き"
        case .active: return "使用中"
        case .finished: return "完了"
        case .error: return "エラー"
        case .outOfOrder: return "使用不可"
        }
    }
}

/// 1 台のセル（丸い状態アイコン・名前・状態）
private struct MachineCell: View {
    static let height: CGFloat = 44

    let machine: LaundryMachine
    let now: Date
    let onShowComment: (String) -> Void

    var body: some View {
        let status = machine.currentStatus(now: now)
        HStack(spacing: 8) {
            StatusIcon(status: status)
            VStack(alignment: .leading, spacing: 1) {
                Text(machine.floorLabel)
                    .font(.system(size: 11, weight: .medium))
                    .foregroundStyle(DS.text.opacity(0.85))
                if status == .active, let remaining = machine.remainingMinutes(now: now) {
                    Text("残り \(remaining)分")
                        .font(.system(size: 10, weight: .medium))
                        .foregroundStyle(LaundryStatusStyle.blue)
                } else {
                    Text(LaundryStatusStyle.label(status))
                        .font(.system(size: 10))
                        .foregroundStyle(LaundryStatusStyle.text(status))
                }
            }
            .lineLimit(1)
            .minimumScaleFactor(0.7)
            Spacer(minLength: 0)
            if let comment = machine.comment {
                Button {
                    onShowComment(comment)
                } label: {
                    Image(systemName: "bubble.left")
                        .font(.system(size: 12))
                        .foregroundStyle(LaundryStatusStyle.gray)
                        .frame(width: 22, height: 22)
                }
                .buttonStyle(.plain)
                .accessibilityLabel("コメントを見る")
            }
        }
        .padding(.horizontal, 8)
        .frame(height: Self.height)
        .background(LaundryStatusStyle.background(status), in: RoundedRectangle(cornerRadius: 8, style: .continuous))
    }
}

/// 丸い状態アイコン（空き: ▶、使用中: 回る弧、完了: ✓、使用不可: 禁止、エラー: ⚠︎）
private struct StatusIcon: View {
    let status: LaundryMachine.Status

    var body: some View {
        ZStack {
            switch status {
            case .available:
                Circle().fill(DS.background)
                Circle().strokeBorder(Color(.systemGray4), lineWidth: 1)
                Image(systemName: "play.fill")
                    .font(.system(size: 10))
                    .foregroundStyle(Color(.systemGray3))
                    .offset(x: 1)
            case .active:
                Circle().fill(LaundryStatusStyle.blueIcon)
                Spinner()
            case .finished:
                Circle().fill(LaundryStatusStyle.green)
                Image(systemName: "checkmark")
                    .font(.system(size: 12, weight: .bold))
                    .foregroundStyle(.white)
            case .outOfOrder:
                Circle().fill(LaundryStatusStyle.red)
                Image(systemName: "nosign")
                    .font(.system(size: 14, weight: .semibold))
                    .foregroundStyle(.white)
            case .error:
                Circle().fill(LaundryStatusStyle.amberIcon)
                Image(systemName: "exclamationmark.triangle")
                    .font(.system(size: 12, weight: .semibold))
                    .foregroundStyle(.white)
            }
        }
        .frame(width: 32, height: 32)
    }
}

/// 使用中のアイコンの中で回り続ける 2 本の弧
private struct Spinner: View {
    @State private var spinning = false

    var body: some View {
        ZStack {
            Circle().trim(from: 0, to: 0.25)
                .stroke(.white, style: StrokeStyle(lineWidth: 1.6, lineCap: .round))
                .frame(width: 13, height: 13)
            Circle().trim(from: 0, to: 0.25)
                .stroke(.white, style: StrokeStyle(lineWidth: 1.6, lineCap: .round))
                .frame(width: 7, height: 7)
        }
        .rotationEffect(.degrees(spinning ? 360 : 0))
        .onAppear {
            withAnimation(.linear(duration: 1).repeatForever(autoreverses: false)) { spinning = true }
        }
    }
}

/// 1 台を押したときのシート（旧 Web 版の `MachinePopup` と同じ流れ）。
/// メニュー → コメント / ステータス変更。完了した機械は「取り出しましたか？」から始める。操作したら閉じる
private struct LaundryMachineSheet: View {
    let machineId: String

    @Environment(LaundryStore.self) private var store
    @Environment(ToastCenter.self) private var toast
    @Environment(\.dismiss) private var dismiss

    private enum Page { case main, comment, status, confirmPickup }

    @State private var page: Page?
    @State private var comment = ""
    @State private var busy = false
    @State private var height: CGFloat = 300

    var body: some View {
        Group {
            if let machine = store.machines.first(where: { $0.id == machineId }) {
                content(machine)
            } else {
                ProgressView().padding(40)
            }
        }
        .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { height = $0 }
        .presentationDetents([.height(height)])
        .presentationDragIndicator(.hidden)
        .presentationCornerRadius(16)
    }

    private func content(_ machine: LaundryMachine) -> some View {
        let status = machine.currentStatus()
        let current = page ?? (status == .finished ? .confirmPickup : .main)
        return VStack(alignment: .leading, spacing: 16) {
            HStack(alignment: .top) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(machine.floorLabel)
                        .font(.system(size: 15, weight: .bold))
                        .foregroundStyle(DS.text)
                    Text(machine.id)
                        .font(.system(size: 12))
                        .foregroundStyle(DS.textMuted)
                }
                Spacer()
                Button {
                    dismiss()
                } label: {
                    Image(systemName: "xmark")
                        .font(.system(size: 15, weight: .medium))
                        .foregroundStyle(DS.textMuted)
                        .frame(width: 28, height: 28)
                }
                .accessibilityLabel("閉じる")
            }

            switch current {
            case .main: mainMenu(machine, status: status)
            case .comment: commentEditor(machine)
            case .status: statusMenu(machine)
            case .confirmPickup: confirmPickup(machine)
            }
        }
        .padding(.horizontal, 20)
        .padding(.top, 20)
        .padding(.bottom, 32)
        .disabled(busy)
        .onAppear { comment = machine.comment ?? "" }
    }

    @ViewBuilder
    private func mainMenu(_ machine: LaundryMachine, status: LaundryMachine.Status) -> some View {
        VStack(spacing: 8) {
            if status == .active {
                MenuButton("取り出した") { page = .confirmPickup }
            }
            if status == .available {
                MenuButton("開始（\(machine.kind.durationMinutes)分）") {
                    run("開始しました。終わる時刻に通知します") { try await store.start(machine) }
                }
            }
            MenuButton(machine.comment == nil ? "コメント追加" : "コメント編集") { page = .comment }
            MenuButton("ステータス変更") { page = .status }
        }
        if let comment = machine.comment {
            Text(comment)
                .font(DSFont.caption)
                .foregroundStyle(DS.textSecondary)
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(12)
                .background(DS.raised.opacity(0.6), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
        }
    }

    private func commentEditor(_ machine: LaundryMachine) -> some View {
        let trimmed = comment.trimmingCharacters(in: .whitespacesAndNewlines)
        return VStack(alignment: .trailing, spacing: 6) {
            TextField("コメント", text: $comment, axis: .vertical)
                .font(.system(size: 14))
                .lineLimit(4, reservesSpace: true)
                .padding(12)
                .background(DS.raised, in: RoundedRectangle(cornerRadius: 10, style: .continuous))
            Text("\(trimmed.count)/100")
                .font(DSFont.meta)
                .foregroundStyle(trimmed.count > 100 ? LaundryStatusStyle.red : DS.textMuted)
            HStack(spacing: 8) {
                PairButton("戻る", primary: false) { page = .main }
                PairButton("保存", primary: true) {
                    run("コメントを保存しました") { try await store.updateComment(machine, comment: trimmed) }
                }
                .disabled(trimmed.count > 100)
            }
        }
    }

    private func statusMenu(_ machine: LaundryMachine) -> some View {
        VStack(spacing: 8) {
            MenuButton("エラー", dot: LaundryStatusStyle.amberIcon) {
                run("エラーにしました") { try await store.change(machine, to: .error) }
            }
            MenuButton("使用不可", dot: LaundryStatusStyle.red) {
                run("使用不可にしました") { try await store.change(machine, to: .outOfOrder) }
            }
            MenuButton("利用可能", dot: Color(.systemGray4)) {
                run("利用可能にしました") { try await store.change(machine, to: .available) }
            }
            PairButton("戻る", primary: false) { page = .main }
                .padding(.top, 4)
        }
    }

    private func confirmPickup(_ machine: LaundryMachine) -> some View {
        VStack(spacing: 16) {
            Text("洗濯物を取り出しましたか？")
                .font(.system(size: 15))
                .foregroundStyle(DS.text)
                .frame(maxWidth: .infinity)
            HStack(spacing: 8) {
                PairButton("いいえ", primary: false) {
                    if machine.currentStatus() == .finished { dismiss() } else { page = .main }
                }
                PairButton("はい", primary: true) {
                    run("空きに戻しました") { try await store.pickUp(machine) }
                }
            }
        }
    }

    /// 操作して閉じ、結果をトーストで知らせる。失敗したらサーバーのメッセージを出し、一覧を読み直す
    private func run(_ success: String, _ action: @escaping () async throws -> Void) {
        busy = true
        Task {
            do {
                try await action()
                dismiss()
                toast.show(success)
            } catch {
                dismiss()
                toast.show(error.localizedDescription)
                await store.load()
            }
            busy = false
        }
    }
}

/// シートのメニューの 1 行（灰色の地・左寄せ。ステータスの色の丸を付けられる）
private struct MenuButton: View {
    let title: String
    var dot: Color?
    let action: () -> Void

    init(_ title: String, dot: Color? = nil, action: @escaping () -> Void) {
        self.title = title
        self.dot = dot
        self.action = action
    }

    var body: some View {
        Button(action: action) {
            HStack(spacing: 8) {
                if let dot {
                    Circle().fill(dot).frame(width: 12, height: 12)
                }
                Text(title)
                    .font(.system(size: 14, weight: .medium))
                    .foregroundStyle(DS.text.opacity(0.85))
                Spacer()
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 12)
            .background(DS.raised.opacity(0.6), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}

/// 「戻る / 保存」「いいえ / はい」の横並びボタン
private struct PairButton: View {
    let title: String
    let primary: Bool
    let action: () -> Void

    init(_ title: String, primary: Bool, action: @escaping () -> Void) {
        self.title = title
        self.primary = primary
        self.action = action
    }

    var body: some View {
        Button(action: action) {
            Text(title)
                .font(.system(size: 14, weight: .medium))
                .foregroundStyle(primary ? .white : DS.textSecondary)
                .frame(maxWidth: .infinity)
                .padding(.vertical, 10)
                .background(primary ? DS.accent : DS.raised,
                            in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}
