import PhotosUI
import SwiftUI

/// 自分の図鑑プロフィール（画像・名前・自己紹介 + 属性タグ）の編集
struct MyDirectoryProfileView: View {
    @Environment(DirectoryStore.self) private var store
    @Environment(ToastCenter.self) private var toast

    @State private var name = ""
    @State private var savingName = false
    @State private var avatarItem: PhotosPickerItem?
    @State private var updatingAvatar = false
    @State private var bio = ""
    @State private var savingBio = false
    @State private var addingCategory: AttributeCategory?
    @State private var myRecommendations: [Recommendation] = []
    @State private var addingRecommendation = false
    @State private var addingWish = false
    @Environment(RecommendationsStore.self) private var recommendations
    @Environment(InviteWishesStore.self) private var wishes

    var body: some View {
        VStack(spacing: 0) {
            InlineTopBar("プロフィール編集")
            ScrollView {
                VStack(alignment: .leading, spacing: 0) {
                    avatarHeader

                    VStack(alignment: .leading, spacing: 20) {
                        FieldBlock(label: "名前") {
                            HStack(spacing: 8) {
                                DSTextField(placeholder: "名前", text: $name)
                                    .onChange(of: name) { _, new in
                                        if new.count > 40 { name = String(new.prefix(40)) }
                                    }
                                SecondaryButton(savingName ? "保存中" : "保存", size: .regular, fullWidth: false) {
                                    Task { await saveName() }
                                }
                                .disabled(!canSaveName)
                            }
                        }
                        FieldBlock(label: "自己紹介") {
                            VStack(alignment: .trailing, spacing: 8) {
                                DSTextField(placeholder: "どんな人か、話しかけてほしい話題など", text: $bio, axis: .vertical)
                                    .lineLimit(3...8)
                                SecondaryButton(savingBio ? "保存中" : "保存", size: .regular, fullWidth: false) {
                                    Task { await saveBio() }
                                }
                                .disabled(savingBio || bio == (store.me?.bio ?? ""))
                            }
                        }
                    }
                    .padding(.horizontal, DS.screenPadding)
                    .padding(.bottom, 8)

                    SectionHeader("タグ")
                        .padding(.top, 16)
                    Text("自由に追加できます。同じタグを持つ人が図鑑の「共通点が多い人」に出ます。押すと外せます")
                        .font(DSFont.meta)
                        .foregroundStyle(DS.textMuted)
                        .padding(.horizontal, DS.screenPadding)
                        .padding(.top, 4)
                        .padding(.bottom, 8)
                    ForEach(store.categories) { category in
                        categoryRow(category)
                    }

                    sectionHeader("こんなことあったら誘って") { addingWish = true }
                    ForEach(wishes.mine(myId: store.me?.id)) { wish in
                        HStack(spacing: 12) {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(wish.title)
                                    .font(DSFont.body)
                                    .foregroundStyle(DS.text)
                                if let note = wish.note {
                                    Text(note)
                                        .font(DSFont.caption)
                                        .foregroundStyle(DS.textSecondary)
                                }
                            }
                            Spacer()
                            deleteButton {
                                try await wishes.delete(wish)
                            }
                        }
                        .padding(.horizontal, DS.screenPadding)
                        .padding(.vertical, 12)
                        .overlay(alignment: .bottom) { Hairline().padding(.leading, DS.screenPadding) }
                    }

                    sectionHeader("おすすめの店") { addingRecommendation = true }
                    ForEach(myRecommendations) { recommendation in
                        RecommendationCard(recommendation: recommendation) {
                            Task {
                                do {
                                    try await recommendations.delete(recommendation)
                                    myRecommendations.removeAll { $0.id == recommendation.id }
                                } catch {
                                    toast.show("削除できませんでした")
                                }
                            }
                        }
                    }

                    Label("空き時間は「ひま」タブの「空き時間」から登録できます", systemImage: "clock")
                        .font(DSFont.meta)
                        .foregroundStyle(DS.textMuted)
                        .padding(.horizontal, DS.screenPadding)
                        .padding(.top, 24)
                }
                .padding(.bottom, 32)
            }
        }
        .background(DS.background)
        .toolbar(.hidden, for: .navigationBar)
        .task {
            if store.me == nil { await store.load() }
            name = store.me?.displayName ?? ""
            bio = store.me?.bio ?? ""
            await wishes.load()
            await reloadRecommendations()
        }
        .onChange(of: avatarItem) { _, item in
            guard let item else { return }
            Task { await updateAvatar(item) }
        }
        .sheet(isPresented: $addingRecommendation) {
            AddRecommendationSheet { await reloadRecommendations() }
        }
        .sheet(isPresented: $addingWish) { AddInviteWishSheet() }
        .sheet(item: $addingCategory) { category in
            AddAttributeSheet(category: category)
        }
    }

    private var trimmedName: String { name.trimmingCharacters(in: .whitespacesAndNewlines) }
    private var canSaveName: Bool { !savingName && !trimmedName.isEmpty && trimmedName != store.me?.displayName }

    /// プロフィール画像（Instagram の「プロフィールを編集」のように中央に大きく）
    private var avatarHeader: some View {
        VStack(spacing: 12) {
            PhotosPicker(selection: $avatarItem, matching: .images) {
                ResidentAvatar(
                    id: store.me?.id ?? "", name: store.me?.displayName ?? name,
                    avatarUrl: store.me?.avatarUrl, size: 88
                )
                .overlay {
                    if updatingAvatar {
                        Circle().fill(.black.opacity(0.35))
                        ProgressView().tint(.white)
                    }
                }
            }
            .buttonStyle(.plain)
            .disabled(updatingAvatar)

            HStack(spacing: 20) {
                PhotosPicker(selection: $avatarItem, matching: .images) {
                    Text("写真を変更")
                        .font(.system(size: 13, weight: .semibold))
                        .foregroundStyle(DS.text)
                }
                if store.me?.avatarUrl != nil {
                    Button("写真を外す") {
                        Task { await removeAvatar() }
                    }
                    .font(.system(size: 13, weight: .semibold))
                    .foregroundStyle(DS.accent)
                }
            }
            .disabled(updatingAvatar)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 20)
    }

    private func updateAvatar(_ item: PhotosPickerItem) async {
        updatingAvatar = true
        defer {
            updatingAvatar = false
            avatarItem = nil
        }
        do {
            guard let data = try await item.loadTransferable(type: Data.self), let image = UIImage(data: data) else {
                toast.show("画像を読み込めませんでした")
                return
            }
            try await store.updateAvatar(image)
            toast.show("プロフィール画像を変更しました")
        } catch {
            toast.show(error.localizedDescription)
        }
    }

    private func removeAvatar() async {
        updatingAvatar = true
        defer { updatingAvatar = false }
        do {
            try await store.removeAvatar()
            toast.show("プロフィール画像を外しました")
        } catch {
            toast.show(error.localizedDescription)
        }
    }

    private func saveName() async {
        savingName = true
        defer { savingName = false }
        do {
            try await store.updateDisplayName(trimmedName)
            name = store.me?.displayName ?? name
            toast.show("名前を保存しました")
        } catch {
            toast.show(error.localizedDescription)
        }
    }

    private func categoryRow(_ category: AttributeCategory) -> some View {
        let tags = store.me?.attributes(in: category.key) ?? []
        return VStack(alignment: .leading, spacing: 8) {
            HStack {
                Text(category.label)
                    .font(DSFont.caption)
                    .foregroundStyle(DS.textSecondary)
                Spacer()
                Button {
                    addingCategory = category
                } label: {
                    Label("追加", systemImage: "plus")
                        .font(.system(size: 13, weight: .semibold))
                        .foregroundStyle(DS.text)
                }
                .buttonStyle(PressableStyle())
            }
            if tags.isEmpty {
                Text("未設定")
                    .font(DSFont.caption)
                    .foregroundStyle(DS.textMuted)
            } else {
                FlowLayout(spacing: 6) {
                    ForEach(tags) { tag in
                        Button {
                            Task {
                                do {
                                    try await store.removeMyAttribute(tag)
                                } catch {
                                    toast.show("外せませんでした")
                                }
                            }
                        } label: {
                            AttributeChip(attribute: tag, removable: true)
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
        }
        .padding(.horizontal, DS.screenPadding)
        .padding(.vertical, 12)
        .overlay(alignment: .bottom) { Hairline().padding(.leading, DS.screenPadding) }
    }

    private func reloadRecommendations() async {
        guard let id = store.me?.id else { return }
        myRecommendations = (try? await CollegeAPI.recommendations(residentId: id)) ?? myRecommendations
    }

    private func sectionHeader(_ title: String, onAdd: @escaping () -> Void) -> some View {
        SectionHeader(title) {
            Button(action: onAdd) {
                Label("追加", systemImage: "plus")
                    .font(.system(size: 13, weight: .semibold))
                    .foregroundStyle(DS.text)
            }
            .buttonStyle(PressableStyle())
        }
        .padding(.top, 32)
        .padding(.bottom, 4)
    }

    private func deleteButton(_ action: @escaping () async throws -> Void) -> some View {
        Button {
            Task {
                do { try await action() } catch { toast.show("削除できませんでした") }
            }
        } label: {
            Image(systemName: "trash")
                .font(.system(size: 17))
                .foregroundStyle(DS.textSecondary)
                .frame(width: 32, height: 32)
        }
        .buttonStyle(.plain)
        .accessibilityLabel("削除")
    }

    private func saveBio() async {
        savingBio = true
        defer { savingBio = false }
        do {
            try await store.updateBio(bio)
            toast.show("自己紹介を保存しました")
        } catch {
            toast.show("保存できませんでした")
        }
    }
}

/// タグ追加シート。既存タグを候補に出しつつ、無ければ新規作成できる（フリータグ）
private struct AddAttributeSheet: View {
    let category: AttributeCategory

    @Environment(DirectoryStore.self) private var store
    @Environment(ToastCenter.self) private var toast
    @Environment(\.dismiss) private var dismiss

    @State private var text = ""
    @State private var suggestions: [ResidentAttribute] = []

    private var trimmed: String { text.trimmingCharacters(in: .whitespacesAndNewlines) }
    private var mine: Set<String> { Set(store.me?.attributes.map(\.id) ?? []) }

    var body: some View {
        VStack(spacing: 0) {
            SheetHeader("\(category.label)を追加", closeTitle: "閉じる")
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    DSTextField(placeholder: "\(category.label)を入力", text: $text)
                        .submitLabel(.done)
                        .onSubmit { add(trimmed) }

                    if !trimmed.isEmpty, !suggestions.contains(where: { $0.value.lowercased() == trimmed.lowercased() }) {
                        Button {
                            add(trimmed)
                        } label: {
                            Label("「\(trimmed)」を新しいタグとして追加", systemImage: "plus.circle")
                                .font(.system(size: 13, weight: .semibold))
                                .foregroundStyle(DS.text)
                        }
                        .buttonStyle(PressableStyle())
                    }

                    if !suggestions.isEmpty {
                        Text(trimmed.isEmpty ? "みんなが使っているタグ" : "あるタグ")
                            .font(DSFont.caption)
                            .foregroundStyle(DS.textSecondary)
                        FlowLayout(spacing: 6) {
                            ForEach(suggestions.filter { !mine.contains($0.id) }) { tag in
                                Button {
                                    add(tag.value)
                                } label: {
                                    AttributeChip(attribute: tag)
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }
                }
                .padding(DS.screenPadding)
            }
        }
        .background(DS.background)
        .presentationDetents([.medium, .large])
        .presentationDragIndicator(.visible)
        .task(id: text) {
            suggestions = await store.suggestAttributes(categoryKey: category.key, q: trimmed)
        }
    }

    private func add(_ value: String) {
        guard !value.isEmpty else { return }
        Task {
            do {
                try await store.addMyAttribute(categoryKey: category.key, value: value)
                toast.show("「\(value)」を追加しました")
                dismiss()
            } catch {
                toast.show(error.localizedDescription)
            }
        }
    }
}
