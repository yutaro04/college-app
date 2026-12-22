import SwiftUI

/// Web 版 `InfoView.tsx` の移植。本文中の URL はタップできるリンクにする。
struct InfoScreen: View {
    @State private var openTitle: String?

    /// 設定の NavigationStack 内に push して表示する
    var body: some View {
        VStack(spacing: 0) {
            InlineTopBar("各種情報")
            ScrollView {
                LazyVStack(spacing: 0) {
                    ForEach(CollegeInfo.sections) { section in
                        sectionRow(section)
                    }
                }
                .padding(.bottom, 32)
            }
        }
        .background(DS.background)
        .toolbar(.hidden, for: .navigationBar)
    }

    private func sectionRow(_ section: InfoSection) -> some View {
        let isOpen = openTitle == section.title
        return VStack(spacing: 0) {
            Button {
                withAnimation(.easeOut(duration: 0.25)) {
                    openTitle = isOpen ? nil : section.title
                }
            } label: {
                HStack(spacing: 8) {
                    Text(section.title)
                        .font(DSFont.name)
                        .foregroundStyle(DS.text)
                        .multilineTextAlignment(.leading)
                    Spacer(minLength: 0)
                    DisclosureChevron(isOpen: isOpen, color: DS.textMuted)
                }
                .padding(.horizontal, DS.screenPadding)
                .frame(minHeight: 52)
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)

            if isOpen {
                Text(linkified(section.body))
                    .font(DSFont.body)
                    .lineSpacing(4)
                    .foregroundStyle(DS.textSecondary)
                    .tint(DS.accent)
                    .textSelection(.enabled)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(.horizontal, DS.screenPadding)
                    .padding(.bottom, 16)
            }
            Hairline()
        }
    }

    /// Web 版の `linkify()` 相当。本文中の http(s) URL だけを AttributedString のリンクにする。
    private func linkified(_ text: String) -> AttributedString {
        let nsText = text as NSString
        let detector = try? NSDataDetector(types: NSTextCheckingResult.CheckingType.link.rawValue)
        let matches = (detector?.matches(in: text, range: NSRange(location: 0, length: nsText.length)) ?? [])
            .filter { match in
                guard let scheme = match.url?.scheme?.lowercased() else { return false }
                return scheme == "http" || scheme == "https"
            }

        var result = AttributedString()
        var cursor = 0
        for match in matches {
            if match.range.location > cursor {
                let plain = nsText.substring(with: NSRange(location: cursor, length: match.range.location - cursor))
                result += AttributedString(plain)
            }
            var link = AttributedString(nsText.substring(with: match.range))
            link.link = match.url
            link.underlineStyle = .single
            result += link
            cursor = match.range.location + match.range.length
        }
        if cursor < nsText.length {
            result += AttributedString(nsText.substring(from: cursor))
        }
        return result
    }
}
