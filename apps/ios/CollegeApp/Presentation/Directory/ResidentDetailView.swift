import SwiftUI

/// 図鑑の個人ページ。プロフィール・属性・コーヒーチャット申請
struct ResidentDetailView: View {
    let residentId: String

    @Environment(DirectoryStore.self) private var directory
    @Environment(CoffeeChatStore.self) private var coffeeChat
    @Environment(ToastCenter.self) private var toast

    @State private var resident: Resident?
    @State private var error: String?
    @State private var composing = false
    @State private var recommendations: [Recommendation] = []
    @State private var wishes: [InviteWish] = []
    @State private var freeSlots: [FreeSlot] = []
    @State private var inviting: InviteWish?
    @State private var liked = false
    @Environment(LikesStore.self) private var likes

    private var isMe: Bool { residentId == directory.me?.id }
    private var myAttributes: Set<ResidentAttribute> { Set(directory.me?.attributes ?? []) }

    var body: some View {
        VStack(spacing: 0) {
            InlineTopBar(currentResident?.displayName ?? "") {
                if isMe {
                    NavigationLink { MyDirectoryProfileView() } label: {
                        Text("編集")
                            .font(DSFont.body)
                            .foregroundStyle(DS.text)
                    }
                }
            }
            Group {
                // 自分のページは、編集画面で変えた内容（directory.me）をすぐ出す
                if let resident = currentResident {
                    content(resident)
                } else if let error {
                    ErrorRetryView(message: error) { Task { await load() } }
                } else {
                    LoadingView()
                }
            }
            .frame(maxHeight: .infinity)
        }
        .background(DS.background)
        .toolbar(.hidden, for: .navigationBar)
        .task { await load() }
        .sheet(item: $inviting) { WishInviteSheet(wish: $0) }
        .sheet(isPresented: $composing) {
            if let resident {
                CoffeeChatComposeSheet(recipient: resident.ref) { message in
                    do {
                        try await coffeeChat.send(to: resident.id, message: message)
                        toast.show("コーヒーチャットを申請しました")
                        return true
                    } catch {
                        toast.show(error.localizedDescription)
                        return false
                    }
                }
            }
        }
    }

    private var currentResident: Resident? { isMe ? (directory.me ?? resident) : resident }

    private func load() async {
        error = nil
        do {
            async let resident = directory.resident(id: residentId)
            async let recommendations = CollegeAPI.recommendations(residentId: residentId)
            async let wishes = CollegeAPI.inviteWishes(residentId: residentId)
            async let freeSlots = CollegeAPI.freeSlots(residentId: residentId)
            self.resident = try await resident
            // 付随情報は取れなくても個人ページ自体は表示する
            self.recommendations = (try? await recommendations) ?? []
            self.wishes = (try? await wishes) ?? []
            self.freeSlots = (try? await freeSlots) ?? []
        } catch {
            self.error = error.localizedDescription
        }
    }

    private func sendLike() async {
        do {
            let matched = try await CollegeAPI.like(residentId: residentId, kind: "like", topic: nil)
            liked = true
            toast.show(matched ? "マッチしました。交流タブの「気になる」で確認できます" : "「気になる」を送りました。相手も気になったらマッチします")
            await likes.load()
        } catch {
            toast.show(error.localizedDescription)
        }
    }

    // MARK: - Instagram のプロフィール風

    private func content(_ resident: Resident) -> some View {
        let shared = isMe ? [] : resident.attributes.filter(myAttributes.contains)
        return ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                // 左にアバター 88、右に数字
                HStack(spacing: 24) {
                    ResidentAvatar(id: resident.id, name: resident.displayName, avatarUrl: resident.avatarUrl, size: 88)
                    HStack(spacing: 0) {
                        stat("\(resident.attributes.count)", "タグ")
                        stat("\(recommendations.count)", "おすすめ")
                        stat(isMe ? "\(wishes.count)" : "\(shared.count)", isMe ? "誘って" : "共通")
                    }
                }
                .padding(.horizontal, DS.screenPadding)
                .padding(.top, 12)

                VStack(alignment: .leading, spacing: 4) {
                    Text(resident.displayName)
                        .font(DSFont.name)
                        .foregroundStyle(DS.text)
                    if let affiliation = resident.affiliation {
                        Text(affiliation)
                            .font(DSFont.caption)
                            .foregroundStyle(DS.textSecondary)
                    }
                    if let bio = resident.bio, !bio.isEmpty {
                        Text(bio)
                            .font(DSFont.body)
                            .foregroundStyle(DS.text)
                            .fixedSize(horizontal: false, vertical: true)
                            .padding(.top, 4)
                    }
                }
                .padding(.horizontal, DS.screenPadding)
                .padding(.top, 12)

                actions(resident)
                    .padding(.horizontal, DS.screenPadding)
                    .padding(.top, 16)

                if !shared.isEmpty {
                    SectionHeader("あなたとの共通点")
                        .padding(.top, 24)
                        .padding(.bottom, 8)
                    FlowLayout(spacing: 6) {
                        ForEach(shared) { AttributeChip(attribute: $0, highlighted: true) }
                    }
                    .padding(.horizontal, DS.screenPadding)
                }

                SectionHeader("タグ")
                    .padding(.top, 24)
                    .padding(.bottom, 8)
                VStack(alignment: .leading, spacing: 16) {
                    ForEach(directory.categories) { category in
                        let tags = resident.attributes(in: category.key)
                        if !tags.isEmpty {
                            VStack(alignment: .leading, spacing: 8) {
                                Text(category.label)
                                    .font(DSFont.caption)
                                    .foregroundStyle(DS.textSecondary)
                                FlowLayout(spacing: 6) {
                                    ForEach(tags) { AttributeChip(attribute: $0) }
                                }
                            }
                        }
                    }
                    if resident.attributes.isEmpty {
                        Text("タグはまだありません").font(DSFont.caption).foregroundStyle(DS.textMuted)
                    }
                }
                .padding(.horizontal, DS.screenPadding)

                if !wishes.isEmpty {
                    SectionHeader("こんなことあったら誘って")
                        .padding(.top, 24)
                        .padding(.bottom, 4)
                    ForEach(wishes) { wish in
                        WishCard(wish: wish, isMine: isMe, showsOwner: false) { inviting = wish }
                    }
                }

                SectionHeader("空いている時間")
                    .padding(.top, 24)
                    .padding(.bottom, 12)
                FreeSlotWeekView(slots: freeSlots)
                    .padding(.horizontal, DS.screenPadding)

                if !recommendations.isEmpty {
                    SectionHeader("おすすめの店")
                        .padding(.top, 24)
                        .padding(.bottom, 4)
                    ForEach(recommendations) { RecommendationCard(recommendation: $0) }
                }
            }
            .padding(.bottom, 32)
        }
        .refreshable { await load() }
    }

    private func stat(_ value: String, _ label: String) -> some View {
        VStack(spacing: 2) {
            Text(value)
                .font(.system(size: 17, weight: .semibold).monospacedDigit())
                .foregroundStyle(DS.text)
            Text(label)
                .font(DSFont.caption)
                .foregroundStyle(DS.textSecondary)
        }
        .frame(maxWidth: .infinity)
    }

    @ViewBuilder
    private func actions(_ resident: Resident) -> some View {
        if isMe {
            NavigationLink { MyDirectoryProfileView() } label: {
                Text("プロフィールを編集")
                    .font(.system(size: 13, weight: .semibold))
                    .foregroundStyle(DS.text)
                    .frame(maxWidth: .infinity)
                    .frame(height: 36)
                    .background(DS.raised, in: RoundedRectangle(cornerRadius: 10, style: .continuous))
            }
            .buttonStyle(PressableStyle())
        } else {
            HStack(spacing: 8) {
                if let pending = coffeeChat.pendingRequest(with: resident.id) {
                    SecondaryButton(pending.requesterId == resident.id ? "申請が届いています" : "返事待ち",
                                    systemImage: "clock", size: .regular) {}
                        .disabled(true)
                } else {
                    PrimaryButton("コヒチャを申し込む", systemImage: "cup.and.saucer", size: .regular) {
                        composing = true
                    }
                }
                SecondaryButton("気になる", systemImage: liked ? "heart.fill" : "heart", size: .regular, active: liked) {
                    Task { await sendLike() }
                }
                .disabled(liked)
            }
        }
    }
}

/// コーヒーチャット申請の入力シート
struct CoffeeChatComposeSheet: View {
    let recipient: ResidentRef
    /// 送信に成功したら true を返す
    let onSend: (String) async -> Bool

    @Environment(\.dismiss) private var dismiss
    @State private var message = ""
    @State private var sending = false

    private let presets = ["お茶しながらお話ししませんか", "研究や仕事の話を聞かせてください", "共通の趣味の話をしましょう"]

    var body: some View {
        VStack(spacing: 0) {
            SheetHeader("コーヒーチャット", closeTitle: "キャンセル")
            ScrollView {
                VStack(alignment: .leading, spacing: 20) {
                    HStack(spacing: 12) {
                        recipient.avatar(size: 40)
                        VStack(alignment: .leading, spacing: 2) {
                            Text("\(recipient.displayName)さんに")
                                .font(DSFont.name)
                                .foregroundStyle(DS.text)
                            Text("1on1 のコーヒーチャットを申し込みます")
                                .font(DSFont.caption)
                                .foregroundStyle(DS.textSecondary)
                        }
                    }

                    DSTextField(placeholder: "ひとこと（任意）", text: $message, axis: .vertical)
                        .lineLimit(3...6)

                    FlowLayout(spacing: 8) {
                        ForEach(presets, id: \.self) { preset in
                            Button { message = preset } label: {
                                TagChip(title: preset, selected: message == preset)
                            }
                            .buttonStyle(PressableStyle())
                        }
                    }

                    Text("日程や場所は、承諾されたあと直接やり取りして決めてください")
                        .font(DSFont.meta)
                        .foregroundStyle(DS.textMuted)

                    PrimaryButton(sending ? "送信中" : "申し込む", loading: sending) {
                        Task {
                            sending = true
                            if await onSend(message) { dismiss() }
                            sending = false
                        }
                    }
                    .disabled(sending)
                }
                .padding(DS.screenPadding)
            }
        }
        .background(DS.background)
        .presentationDetents([.medium, .large])
        .presentationDragIndicator(.visible)
    }
}
