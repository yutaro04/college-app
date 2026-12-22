import SwiftUI

/// 居住者の丸いアバター（DESIGN.md の `Avatar`。写真がなければ一段上の面に頭文字）
struct ResidentAvatar: View {
    let id: String
    let name: String
    var avatarUrl: String? = nil
    var size: CGFloat = 44

    var body: some View {
        Avatar(name: name, url: avatarUrl, size: size)
    }
}

extension ResidentRef {
    func avatar(size: CGFloat) -> ResidentAvatar {
        ResidentAvatar(id: id, name: displayName, avatarUrl: avatarUrl, size: size)
    }
}

extension Resident {
    var ref: ResidentRef { ResidentRef(id: id, displayName: displayName, avatarUrl: avatarUrl) }

    /// 一覧で名前の下に出す「所属」（大学 or 会社）
    var affiliation: String? {
        (attributes(in: "university") + attributes(in: "company")).map(\.value).first
    }
}

/// 属性カテゴリごとのアイコン（色は付けない。DESIGN.md: アイコンは文字の色）
enum CategoryStyle {
    static func icon(_ key: String) -> String {
        switch key {
        case "hobby": return "heart"
        case "interest": return "eye"
        case "specialty": return "lightbulb"
        case "university": return "building.columns"
        case "company": return "briefcase"
        default: return "tag"
        }
    }
}

/// 属性タグのチップ（`TagChip`。共通のタグは文字（主）の塗りで目立たせる）
struct AttributeChip: View {
    let attribute: ResidentAttribute
    var highlighted = false
    var removable = false

    var body: some View {
        TagChip(
            title: attribute.value,
            selected: highlighted,
            systemImage: CategoryStyle.icon(attribute.categoryKey),
            removable: removable
        )
    }
}
