import SwiftUI
import UIKit

// MARK: - デザインシステム（DESIGN.md の SNS 型）
//
// カレンダー以外の画面はここの色・部品だけで組む。カレンダーは `Theme`（旧来の値）のまま。
//
// ## 使い方（日記画面などから再利用する部品）
//
// ```swift
// VStack(spacing: 0) {
//     AppTopBar("日記") {                       // 左に 28/600 のタイトル、右にボタン（trailing は省略可）
//         TopBarIconButton("gearshape") { showSettings = true }
//     }
//     UnderlineTabs(selection: $mode)           // SegmentOption の全ケースを文字タブ＋下線で並べる
//     UnderlineTabs(selection: $mode, scrollable: true) { $0 == .penPal ? unread : 0 }  // 4 つ以上・バッジ付き
//     content
// }
// .toolbar(.hidden, for: .navigationBar)        // NavigationStack の中で自前のバーを使うとき
// ```
//
// - `AppTopBar(title, trailing:)`: 高さ 52、左右 16。`trailing` には `TopBarIconButton` を並べる
// - `UnderlineTabs(selection:scrollable:badge:)`: 3 つまでは等幅、`scrollable: true` で文字幅に合わせて横スクロール。
//   badge が 0 より大きいとクリムゾンの丸に数字
// - `InlineTopBar(title:)`: push した詳細画面用。戻る矢印＋中央のタイトル（`dismiss` で戻る）
// - そのほか `Avatar`・`StoryAvatar`・`PostRow`・`PrimaryButton`・`SecondaryButton`・`SearchField`・`TagChip`・
//   `EmptyState`・`LiveDot`・`Hairline`・`SectionHeader`

/// 色（ライト / ダーク）
enum DS {
    static let background = dynamic(light: 0xFFFFFF, dark: 0x000000)
    /// 一段上の面（入力欄・チップ・二次ボタン）
    static let raised = dynamic(light: 0xEFEFEF, dark: 0x262626)
    static let text = dynamic(light: 0x0A0A0A, dark: 0xF5F5F5)
    static let textSecondary = dynamic(light: 0x737373, dark: 0xA8A8A8)
    static let textMuted = dynamic(light: 0xA3A3A3, dark: 0x737373)
    /// アクセント。主ボタン・いまの丸・未読バッジ・選んだハートだけに使う
    static let accent = dynamic(light: 0xCB1B3B, dark: 0xE0324F)
    static let hairline = Color(UIColor { trait in
        trait.userInterfaceStyle == .dark ? UIColor(white: 0.96, alpha: 0.12) : UIColor(white: 0.04, alpha: 0.10)
    })

    static let screenPadding: CGFloat = 16

    private static func dynamic(light: UInt32, dark: UInt32) -> Color {
        Color(UIColor { trait in
            let v = trait.userInterfaceStyle == .dark ? dark : light
            return UIColor(
                red: CGFloat((v >> 16) & 0xFF) / 255,
                green: CGFloat((v >> 8) & 0xFF) / 255,
                blue: CGFloat(v & 0xFF) / 255,
                alpha: 1
            )
        })
    }
}

/// 文字の 6 段（DESIGN.md）。12 未満は使わない
enum DSFont {
    static let screenTitle = Font.system(size: 28, weight: .semibold)
    static let section = Font.system(size: 17, weight: .semibold)
    static let name = Font.system(size: 15, weight: .semibold)
    static let body = Font.system(size: 15)
    static let caption = Font.system(size: 13)
    static let meta = Font.system(size: 12).monospacedDigit()
}

// MARK: - 上部バー

struct AppTopBar<Trailing: View>: View {
    let title: String
    @ViewBuilder var trailing: () -> Trailing

    init(_ title: String, @ViewBuilder trailing: @escaping () -> Trailing) {
        self.title = title
        self.trailing = trailing
    }

    var body: some View {
        HStack(spacing: 16) {
            Text(title)
                .font(DSFont.screenTitle)
                .foregroundStyle(DS.text)
                .lineLimit(1)
            Spacer(minLength: 8)
            trailing()
        }
        .padding(.horizontal, DS.screenPadding)
        .frame(height: 52)
        .background(DS.background)
    }
}

extension AppTopBar where Trailing == EmptyView {
    init(_ title: String) {
        self.init(title) { EmptyView() }
    }
}

/// 上部バーの右に置く線アイコンのボタン（24pt）
struct TopBarIconButton: View {
    let systemName: String
    var badge: Bool = false
    let action: () -> Void

    init(_ systemName: String, badge: Bool = false, action: @escaping () -> Void) {
        self.systemName = systemName
        self.badge = badge
        self.action = action
    }

    var body: some View {
        Button(action: action) {
            Image(systemName: systemName)
                .font(.system(size: 22, weight: .regular))
                .foregroundStyle(DS.text)
                .frame(width: 32, height: 32)
                .overlay(alignment: .topTrailing) {
                    if badge { LiveDot().offset(x: 2, y: -2) }
                }
                .contentShape(Rectangle())
        }
        .buttonStyle(PressableStyle())
    }
}

/// push した詳細画面用の上部バー（戻る＋中央タイトル）
struct InlineTopBar<Trailing: View>: View {
    let title: String
    @ViewBuilder var trailing: () -> Trailing
    @Environment(\.dismiss) private var dismiss

    init(_ title: String, @ViewBuilder trailing: @escaping () -> Trailing) {
        self.title = title
        self.trailing = trailing
    }

    var body: some View {
        ZStack {
            Text(title)
                .font(DSFont.section)
                .foregroundStyle(DS.text)
                .lineLimit(1)
                .padding(.horizontal, 64)
            HStack {
                Button { dismiss() } label: {
                    Image(systemName: "chevron.left")
                        .font(.system(size: 20, weight: .regular))
                        .foregroundStyle(DS.text)
                        .frame(width: 32, height: 32)
                        .contentShape(Rectangle())
                }
                .buttonStyle(PressableStyle())
                .accessibilityLabel("戻る")
                Spacer()
                trailing()
            }
            .padding(.horizontal, 12)
        }
        .frame(height: 48)
        .background(DS.background)
        .overlay(alignment: .bottom) { Hairline() }
    }
}

extension InlineTopBar where Trailing == EmptyView {
    init(_ title: String) {
        self.init(title) { EmptyView() }
    }
}

// MARK: - 文字のタブ＋下線

/// SegmentOption を文字タブ＋下線で並べる（Instagram のプロフィールのタブ / Threads の切り替え）
struct UnderlineTabs<Option: SegmentOption>: View {
    @Binding var selection: Option
    /// 4 つ以上は true（文字幅に合わせて横スクロール）
    var scrollable = false
    var badge: (Option) -> Int = { _ in 0 }

    @Namespace private var underline

    var body: some View {
        Group {
            if scrollable {
                ScrollViewReader { proxy in
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 24) {
                            ForEach(Option.allCases) { option in
                                tab(option).id(option)
                            }
                        }
                        .padding(.horizontal, DS.screenPadding)
                    }
                    .onAppear { proxy.scrollTo(selection, anchor: .center) }
                    .onChange(of: selection) { _, new in
                        withAnimation(.easeOut(duration: 0.25)) { proxy.scrollTo(new, anchor: .center) }
                    }
                }
            } else {
                HStack(spacing: 0) {
                    ForEach(Option.allCases) { option in
                        tab(option).frame(maxWidth: .infinity)
                    }
                }
            }
        }
        .frame(height: 44)
        .background(DS.background)
        .overlay(alignment: .bottom) { Hairline() }
    }

    private func tab(_ option: Option) -> some View {
        let selected = option == selection
        let count = badge(option)
        return Button {
            withAnimation(.easeOut(duration: 0.2)) { selection = option }
        } label: {
            HStack(spacing: 6) {
                Text(option.label)
                    .font(.system(size: 15, weight: selected ? .semibold : .regular))
                    .foregroundStyle(selected ? DS.text : DS.textSecondary)
                if count > 0 {
                    CountBadge(count: count)
                }
            }
            .padding(.horizontal, scrollable ? 0 : 8)
            .frame(maxHeight: .infinity)
            .overlay(alignment: .bottom) {
                if selected {
                    Rectangle()
                        .fill(DS.text)
                        .frame(height: 2)
                        .matchedGeometryEffect(id: "underline", in: underline)
                }
            }
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}

/// クリムゾンの丸に数字（未読数）
struct CountBadge: View {
    let count: Int

    var body: some View {
        Text(count > 99 ? "99+" : "\(count)")
            .font(.system(size: 12, weight: .semibold).monospacedDigit())
            .foregroundStyle(.white)
            .padding(.horizontal, 6)
            .frame(minWidth: 20, minHeight: 20)
            .background(DS.accent, in: Capsule())
    }
}

/// 「いま」を表すクリムゾンの小さな丸（しるし。ひま中・使用中・未読にだけ使う）
struct LiveDot: View {
    var size: CGFloat = 8

    var body: some View {
        Circle()
            .fill(DS.accent)
            .frame(width: size, height: size)
    }
}

struct Hairline: View {
    var body: some View {
        Rectangle().fill(DS.hairline).frame(height: 0.5)
    }
}

/// セクション見出し（17/600 ＋ 右に補足）
struct SectionHeader<Trailing: View>: View {
    let title: String
    @ViewBuilder var trailing: () -> Trailing

    init(_ title: String, @ViewBuilder trailing: @escaping () -> Trailing) {
        self.title = title
        self.trailing = trailing
    }

    var body: some View {
        HStack(alignment: .firstTextBaseline) {
            Text(title).font(DSFont.section).foregroundStyle(DS.text)
            Spacer()
            trailing()
        }
        .padding(.horizontal, DS.screenPadding)
    }
}

extension SectionHeader where Trailing == EmptyView {
    init(_ title: String) {
        self.init(title) { EmptyView() }
    }
}

// MARK: - アバター

/// 丸いアバター。写真がなければ一段上の面に頭文字
struct Avatar: View {
    let name: String
    var url: String? = nil
    var size: CGFloat = 40

    var body: some View {
        Group {
            if let url, let parsed = URL(string: url) {
                AsyncImage(url: parsed) { image in
                    image.resizable().scaledToFill()
                } placeholder: {
                    initials
                }
            } else {
                initials
            }
        }
        .frame(width: size, height: size)
        .clipShape(Circle())
        .overlay(Circle().stroke(DS.hairline, lineWidth: 0.5))
    }

    private var initials: some View {
        ZStack {
            Circle().fill(DS.raised)
            Text(String(name.prefix(1)))
                .font(.system(size: max(12, size * 0.4), weight: .semibold))
                .foregroundStyle(DS.textSecondary)
        }
    }
}

/// ストーリー列の 1 人分（64 のアバターにクリムゾンの輪、下に名前）
struct StoryAvatar: View {
    let name: String
    var url: String? = nil
    var ringed = true
    /// 自分の「＋」
    var showsPlus = false

    var body: some View {
        VStack(spacing: 6) {
            Avatar(name: name, url: url, size: 64)
                .padding(4)
                .overlay {
                    if ringed {
                        Circle().stroke(DS.accent, lineWidth: 2)
                    }
                }
                .overlay(alignment: .bottomTrailing) {
                    if showsPlus {
                        Image(systemName: "plus")
                            .font(.system(size: 12, weight: .semibold))
                            .foregroundStyle(.white)
                            .frame(width: 22, height: 22)
                            .background(DS.text, in: Circle())
                            .overlay(Circle().stroke(DS.background, lineWidth: 2))
                    }
                }
            Text(name)
                .font(.system(size: 12))
                .foregroundStyle(DS.text)
                .lineLimit(1)
                .frame(width: 72)
        }
    }
}

// MARK: - 投稿の行（Threads 風）

/// 左にアバター 40、右に「名前・時刻」と本文。カードにせず、下に細線
struct PostRow<Content: View>: View {
    let name: String
    var avatarUrl: String? = nil
    var meta: String = ""
    var live = false
    @ViewBuilder var content: () -> Content

    var body: some View {
        HStack(alignment: .top, spacing: 12) {
            Avatar(name: name, url: avatarUrl, size: 40)
                .overlay(alignment: .bottomTrailing) {
                    if live {
                        LiveDot(size: 12)
                            .overlay(Circle().stroke(DS.background, lineWidth: 2))
                    }
                }
            VStack(alignment: .leading, spacing: 4) {
                HStack(spacing: 6) {
                    Text(name)
                        .font(DSFont.name)
                        .foregroundStyle(DS.text)
                        .lineLimit(1)
                    if !meta.isEmpty {
                        Text(meta)
                            .font(DSFont.meta)
                            .foregroundStyle(DS.textMuted)
                            .lineLimit(1)
                    }
                }
                content()
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .padding(.horizontal, DS.screenPadding)
        .padding(.vertical, 12)
        .overlay(alignment: .bottom) { Hairline().padding(.leading, DS.screenPadding + 52) }
    }
}

// MARK: - ボタン

/// 押したら少し縮むだけのスタイル
struct PressableStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed ? 0.97 : 1)
            .opacity(configuration.isPressed ? 0.85 : 1)
            .animation(.easeOut(duration: 0.15), value: configuration.isPressed)
    }
}

enum DSButtonSize {
    /// シートなどの大きなボタン（44）
    case large
    /// 行の中のボタン（36）
    case regular
    /// 行の右端の小さなボタン（30）
    case small

    var height: CGFloat {
        switch self {
        case .large: return 44
        case .regular: return 36
        case .small: return 30
        }
    }

    var font: Font {
        switch self {
        case .large: return .system(size: 15, weight: .semibold)
        case .regular, .small: return .system(size: 13, weight: .semibold)
        }
    }
}

/// 主ボタン（アクセントの塗り・白文字）
struct PrimaryButton: View {
    let title: String
    var systemImage: String? = nil
    var size: DSButtonSize = .large
    var fullWidth = true
    var loading = false
    let action: () -> Void

    init(_ title: String, systemImage: String? = nil, size: DSButtonSize = .large, fullWidth: Bool = true,
         loading: Bool = false, action: @escaping () -> Void) {
        self.title = title
        self.systemImage = systemImage
        self.size = size
        self.fullWidth = fullWidth
        self.loading = loading
        self.action = action
    }

    @Environment(\.isEnabled) private var isEnabled

    var body: some View {
        Button(action: action) {
            HStack(spacing: 6) {
                if loading {
                    ProgressView().tint(.white).controlSize(.small)
                } else if let systemImage {
                    Image(systemName: systemImage).font(size.font)
                }
                Text(title).font(size.font)
            }
            .foregroundStyle(.white)
            .padding(.horizontal, 16)
            .frame(maxWidth: fullWidth ? .infinity : nil)
            .frame(height: size.height)
            .background(DS.accent.opacity(isEnabled ? 1 : 0.4), in: RoundedRectangle(cornerRadius: 10, style: .continuous))
        }
        .buttonStyle(PressableStyle())
    }
}

/// 二次ボタン（一段上の面・文字（主））
struct SecondaryButton: View {
    let title: String
    var systemImage: String? = nil
    var size: DSButtonSize = .large
    var fullWidth = true
    /// 選んだ状態（「気になる」済みなど）。アイコンだけアクセントにする
    var active = false
    let action: () -> Void

    init(_ title: String, systemImage: String? = nil, size: DSButtonSize = .large, fullWidth: Bool = true,
         active: Bool = false, action: @escaping () -> Void) {
        self.title = title
        self.systemImage = systemImage
        self.size = size
        self.fullWidth = fullWidth
        self.active = active
        self.action = action
    }

    @Environment(\.isEnabled) private var isEnabled

    var body: some View {
        Button(action: action) {
            HStack(spacing: 6) {
                if let systemImage {
                    Image(systemName: systemImage)
                        .font(size.font)
                        .foregroundStyle(active ? DS.accent : DS.text)
                }
                Text(title).font(size.font).foregroundStyle(DS.text)
            }
            .padding(.horizontal, 16)
            .frame(maxWidth: fullWidth ? .infinity : nil)
            .frame(height: size.height)
            .background(DS.raised, in: RoundedRectangle(cornerRadius: 10, style: .continuous))
            .opacity(isEnabled ? 1 : 0.5)
        }
        .buttonStyle(PressableStyle())
    }
}

// MARK: - 入力

/// 検索欄（一段上の面・角 10・高さ 40）
struct SearchField: View {
    let placeholder: String
    @Binding var text: String
    var onSubmit: () -> Void = {}

    var body: some View {
        HStack(spacing: 8) {
            Image(systemName: "magnifyingglass")
                .font(.system(size: 15))
                .foregroundStyle(DS.textSecondary)
            TextField(placeholder, text: $text)
                .font(DSFont.body)
                .foregroundStyle(DS.text)
                .submitLabel(.search)
                .onSubmit(onSubmit)
                .autocorrectionDisabled()
            if !text.isEmpty {
                Button {
                    text = ""
                } label: {
                    Image(systemName: "xmark.circle.fill")
                        .font(.system(size: 15))
                        .foregroundStyle(DS.textMuted)
                }
                .buttonStyle(.plain)
                .accessibilityLabel("消す")
            }
        }
        .padding(.horizontal, 12)
        .frame(height: 40)
        .background(DS.raised, in: RoundedRectangle(cornerRadius: 10, style: .continuous))
    }
}

/// 一段上の面の入力欄（複数行も可）
struct DSTextField: View {
    let placeholder: String
    @Binding var text: String
    var axis: Axis = .horizontal

    var body: some View {
        TextField(placeholder, text: $text, axis: axis)
            .font(DSFont.body)
            .foregroundStyle(DS.text)
            .padding(.horizontal, 12)
            .padding(.vertical, 10)
            .frame(minHeight: 40)
            .background(DS.raised, in: RoundedRectangle(cornerRadius: 10, style: .continuous))
    }
}

/// チップ（タグ）。選んだら文字（主）の塗り
struct TagChip: View {
    let title: String
    var selected = false
    var systemImage: String? = nil
    var removable = false

    var body: some View {
        HStack(spacing: 4) {
            if let systemImage {
                Image(systemName: systemImage).font(.system(size: 12))
            }
            Text(title).font(DSFont.caption).lineLimit(1)
            if removable {
                Image(systemName: "xmark").font(.system(size: 12))
            }
        }
        .foregroundStyle(selected ? DS.background : DS.text)
        .padding(.horizontal, 10)
        .frame(height: 28)
        .background(selected ? DS.text : DS.raised, in: RoundedRectangle(cornerRadius: 8, style: .continuous))
    }
}

// MARK: - 空の状態

struct EmptyState<Action: View>: View {
    let systemImage: String
    let message: String
    @ViewBuilder var action: () -> Action

    init(_ systemImage: String, _ message: String, @ViewBuilder action: @escaping () -> Action) {
        self.systemImage = systemImage
        self.message = message
        self.action = action
    }

    var body: some View {
        VStack(spacing: 12) {
            Image(systemName: systemImage)
                .font(.system(size: 32, weight: .light))
                .foregroundStyle(DS.textMuted)
            Text(message)
                .font(DSFont.body)
                .foregroundStyle(DS.textSecondary)
                .multilineTextAlignment(.center)
            action()
        }
        .frame(maxWidth: .infinity)
        .padding(.horizontal, 32)
        .padding(.vertical, 48)
    }
}

extension EmptyState where Action == EmptyView {
    init(_ systemImage: String, _ message: String) {
        self.init(systemImage, message) { EmptyView() }
    }
}

// MARK: - シート

/// シートの上部（中央タイトル・右上に閉じる）
struct SheetHeader<Leading: View>: View {
    let title: String
    var closeTitle: String? = nil
    @ViewBuilder var leading: () -> Leading
    @Environment(\.dismiss) private var dismiss

    init(_ title: String, closeTitle: String? = nil, @ViewBuilder leading: @escaping () -> Leading) {
        self.title = title
        self.closeTitle = closeTitle
        self.leading = leading
    }

    var body: some View {
        ZStack {
            Text(title).font(DSFont.section).foregroundStyle(DS.text).lineLimit(1).padding(.horizontal, 72)
            HStack {
                leading()
                Spacer()
                Button { dismiss() } label: {
                    if let closeTitle {
                        Text(closeTitle).font(DSFont.body).foregroundStyle(DS.text)
                    } else {
                        Image(systemName: "xmark")
                            .font(.system(size: 17))
                            .foregroundStyle(DS.text)
                            .frame(width: 32, height: 32)
                            .contentShape(Rectangle())
                    }
                }
                .buttonStyle(.plain)
                .accessibilityLabel("閉じる")
            }
            .padding(.horizontal, DS.screenPadding)
        }
        .frame(height: 52)
        .overlay(alignment: .bottom) { Hairline() }
    }
}

extension SheetHeader where Leading == EmptyView {
    init(_ title: String, closeTitle: String? = nil) {
        self.init(title, closeTitle: closeTitle) { EmptyView() }
    }
}

/// フォームの 1 項目（ラベル 13 ＋ 中身）
struct FieldBlock<Content: View>: View {
    let label: String
    var note: String? = nil
    @ViewBuilder var content: () -> Content

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text(label).font(DSFont.caption).foregroundStyle(DS.textSecondary)
            content()
            if let note {
                Text(note).font(DSFont.meta).foregroundStyle(DS.textMuted)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

/// 設定などの行（線アイコン 22 ＋ 文字 15 ＋ 右に補足と矢印）
struct ListRow: View {
    let systemImage: String
    let title: String
    var value: String? = nil
    var chevron = true
    var destructive = false

    var body: some View {
        HStack(spacing: 12) {
            Image(systemName: systemImage)
                .font(.system(size: 20))
                .foregroundStyle(destructive ? DS.accent : DS.text)
                .frame(width: 28)
            Text(title)
                .font(DSFont.body)
                .foregroundStyle(destructive ? DS.accent : DS.text)
            Spacer(minLength: 8)
            if let value {
                Text(value).font(DSFont.caption).foregroundStyle(DS.textSecondary).lineLimit(1)
            }
            if chevron {
                Image(systemName: "chevron.right")
                    .font(.system(size: 13))
                    .foregroundStyle(DS.textMuted)
            }
        }
        .padding(.horizontal, DS.screenPadding)
        .frame(minHeight: 52)
        .contentShape(Rectangle())
    }
}

/// 参加者などの小さなアバターの重なり
struct AvatarStack: View {
    let people: [(name: String, url: String?)]
    var size: CGFloat = 24
    var limit = 5

    var body: some View {
        HStack(spacing: -size * 0.3) {
            ForEach(Array(people.prefix(limit).enumerated()), id: \.offset) { _, person in
                Avatar(name: person.name, url: person.url, size: size)
                    .overlay(Circle().stroke(DS.background, lineWidth: 2))
            }
        }
    }
}

// MARK: - 写真

/// 四角い写真（顔写真を大きく見せるとき）。写真がなければ一段上の面に大きな頭文字
struct PhotoTile: View {
    let name: String
    var url: String? = nil

    var body: some View {
        ZStack {
            DS.raised
            Text(String(name.prefix(1)))
                .font(.system(size: 72, weight: .semibold))
                .foregroundStyle(DS.textMuted)
            if let url, let parsed = URL(string: url) {
                AsyncImage(url: parsed) { phase in
                    if let image = phase.image {
                        image.resizable().scaledToFill()
                    }
                }
            }
        }
        .clipped()
    }
}
