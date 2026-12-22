import SwiftUI
import UIKit

/// 日記タブの見た目の値。色は共通の `DS`（Shared/DesignSystem.swift）をそのまま使う（ほかのタブとずれないように）
enum DiaryStyle {
    static let background = DS.background
    /// 一段上の面（入力欄・二次ボタン・空のマス）
    static let raised = DS.raised
    static let textPrimary = DS.text
    static let textSecondary = DS.textSecondary
    static let textMuted = DS.textMuted
    static let hairline = DS.hairline
    /// アクセント（カレンダーと同じクリムゾン。ダークでは少し明るく）
    static let accent = DS.accent
    /// カメラ・プレーヤーのクリムゾン（黒地の上なので常に明るい方）
    static let accentOnDark = Color(red: 0xE0 / 255, green: 0x32 / 255, blue: 0x4F / 255)

    /// 動画の縦横比（横画面に固定）
    static let clipAspect: CGFloat = 16 / 9
}

/// 主ボタン（アクセントの塗り・白文字・高さ 44・角 10）
struct DiaryPrimaryButtonStyle: ButtonStyle {
    var height: CGFloat = 44

    func makeBody(configuration: Configuration) -> some View {
        DiaryButtonBody(configuration: configuration, height: height, fill: DiaryStyle.accent, text: .white)
    }
}

/// 二次ボタン（一段上の面・文字（主））
struct DiarySecondaryButtonStyle: ButtonStyle {
    var height: CGFloat = 44

    func makeBody(configuration: Configuration) -> some View {
        DiaryButtonBody(configuration: configuration, height: height, fill: DiaryStyle.raised, text: DiaryStyle.textPrimary)
    }
}

private struct DiaryButtonBody: View {
    let configuration: ButtonStyle.Configuration
    let height: CGFloat
    let fill: Color
    let text: Color

    @Environment(\.isEnabled) private var isEnabled

    var body: some View {
        configuration.label
            .font(.system(size: 15, weight: .semibold))
            .foregroundStyle(text)
            .frame(maxWidth: .infinity)
            .frame(height: height)
            .background(fill, in: RoundedRectangle(cornerRadius: 10, style: .continuous))
            .opacity(isEnabled ? 1 : 0.4)
            .scaleEffect(configuration.isPressed ? 0.97 : 1)
            .animation(.easeOut(duration: 0.15), value: configuration.isPressed)
    }
}

/// 押したら少し縮むだけのボタン（マスやサムネイル用）
struct DiaryPressableStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed ? 0.97 : 1)
            .animation(.easeOut(duration: 0.15), value: configuration.isPressed)
    }
}

/// 丸いアバター（写真がない人は頭文字）
struct DiaryAvatar: View {
    let ref: ResidentRef
    var size: CGFloat = 32

    var body: some View {
        ZStack {
            Circle().fill(DiaryStyle.raised)
            Text(String(ref.displayName.prefix(1)))
                .font(.system(size: size * 0.42, weight: .semibold))
                .foregroundStyle(DiaryStyle.textSecondary)
            if let raw = ref.avatarUrl, let url = URL(string: raw) {
                AsyncImage(url: url) { image in
                    image.resizable().scaledToFill()
                } placeholder: {
                    Color.clear
                }
            }
        }
        .frame(width: size, height: size)
        .clipShape(Circle())
    }
}
