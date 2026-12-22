import SwiftUI

extension Recommendation.Genre {
    /// 線アイコン（DESIGN.md: アイコンは線。ドメインの icon は塗りなので外す）
    var lineIcon: String { icon.replacingOccurrences(of: ".fill", with: "") }
}

/// 投稿欄の入口（Threads の「スレッドを開始」のような 1 行）
struct ComposePrompt: View {
    let placeholder: String
    var systemImage = "plus.circle"
    let action: () -> Void

    @Environment(AuthStore.self) private var auth

    var body: some View {
        Button(action: action) {
            HStack(spacing: 12) {
                Avatar(name: auth.profile?.display_name ?? "", url: auth.profile?.avatar_url, size: 40)
                Text(placeholder)
                    .font(DSFont.body)
                    .foregroundStyle(DS.textMuted)
                    .lineLimit(1)
                Spacer()
                Image(systemName: systemImage)
                    .font(.system(size: 22))
                    .foregroundStyle(DS.text)
            }
            .padding(.horizontal, DS.screenPadding)
            .padding(.vertical, 12)
            .contentShape(Rectangle())
        }
        .buttonStyle(PressableStyle())
        .overlay(alignment: .bottom) { Hairline() }
    }
}

// MARK: - おすすめの店

/// みんなのおすすめの店
struct RecommendationsListView: View {
    @Environment(RecommendationsStore.self) private var store

    @State private var adding = false

    var body: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 0) {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        genreChip(nil, label: "すべて", icon: nil)
                        ForEach(Recommendation.Genre.allCases) { genre in
                            genreChip(genre, label: genre.label, icon: genre.lineIcon)
                        }
                    }
                    .padding(.horizontal, DS.screenPadding)
                    .padding(.vertical, 12)
                }

                ComposePrompt(placeholder: "おすすめの店を教える") { adding = true }

                if store.all.isEmpty, !store.loading {
                    EmptyState("fork.knife", "まだおすすめがありません")
                }

                ForEach(store.all) { recommendation in
                    RecommendationCard(recommendation: recommendation, showsPoster: true)
                }
            }
            .padding(.bottom, 32)
        }
        .refreshable { await store.load() }
        .task { await store.load() }
        .sheet(isPresented: $adding) { AddRecommendationSheet() }
    }

    private func genreChip(_ genre: Recommendation.Genre?, label: String, icon: String?) -> some View {
        Button {
            store.genre = genre
            Task { await store.load() }
        } label: {
            TagChip(title: label, selected: store.genre == genre, systemImage: icon)
        }
        .buttonStyle(PressableStyle())
    }
}

/// おすすめの店の投稿。`showsPoster` が false（個人ページ・自分の編集画面）のときはアバターを出さずに中身だけ
struct RecommendationCard: View {
    let recommendation: Recommendation
    var showsPoster = false
    var onDelete: (() -> Void)?

    var body: some View {
        if showsPoster {
            PostRow(name: recommendation.resident.displayName, avatarUrl: recommendation.resident.avatarUrl,
                    meta: DateUtil.relativePast(recommendation.createdAt)) {
                detail
            }
            .overlay(alignment: .topLeading) {
                NavigationLink { ResidentDetailView(residentId: recommendation.resident.id) } label: {
                    Color.clear.frame(width: 56, height: 56)
                }
                .buttonStyle(.plain)
            }
        } else {
            detail
                .padding(.horizontal, DS.screenPadding)
                .padding(.vertical, 12)
                .frame(maxWidth: .infinity, alignment: .leading)
                .overlay(alignment: .bottom) { Hairline().padding(.leading, DS.screenPadding) }
        }
    }

    private var detail: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(alignment: .top, spacing: 8) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(recommendation.name)
                        .font(DSFont.name)
                        .foregroundStyle(DS.text)
                    HStack(spacing: 4) {
                        Image(systemName: recommendation.genre.lineIcon)
                        Text([recommendation.genre.label, recommendation.area].compactMap { $0 }.joined(separator: "・"))
                    }
                    .font(DSFont.caption)
                    .foregroundStyle(DS.textSecondary)
                }
                Spacer()
                if let onDelete {
                    Button(action: onDelete) {
                        Image(systemName: "trash")
                            .font(.system(size: 17))
                            .foregroundStyle(DS.textSecondary)
                            .frame(width: 32, height: 32)
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("削除")
                }
            }
            if let comment = recommendation.comment {
                Text(comment)
                    .font(DSFont.body)
                    .foregroundStyle(DS.text)
                    .fixedSize(horizontal: false, vertical: true)
            }
            if let urlString = recommendation.url, let url = URL(string: urlString) {
                Link(destination: url) {
                    Label("リンクを開く", systemImage: "arrow.up.right")
                        .font(.system(size: 13, weight: .semibold))
                        .foregroundStyle(DS.text)
                }
            }
        }
    }
}

struct AddRecommendationSheet: View {
    @Environment(RecommendationsStore.self) private var store
    @Environment(ToastCenter.self) private var toast
    @Environment(\.dismiss) private var dismiss

    /// 追加後に呼ぶ（図鑑プロフィール編集画面で自分の一覧を取り直す用）
    var onAdded: (() async -> Void)?

    @State private var name = ""
    @State private var genre: Recommendation.Genre = .cafe
    @State private var area = ""
    @State private var comment = ""
    @State private var url = ""

    var body: some View {
        VStack(spacing: 0) {
            SheetHeader("おすすめの店", closeTitle: "キャンセル")
            ScrollView {
                VStack(alignment: .leading, spacing: 20) {
                    FieldBlock(label: "店名") { DSTextField(placeholder: "店名", text: $name) }
                    FieldBlock(label: "ジャンル") {
                        FlowLayout(spacing: 8) {
                            ForEach(Recommendation.Genre.allCases) { option in
                                Button { genre = option } label: {
                                    TagChip(title: option.label, selected: genre == option, systemImage: option.lineIcon)
                                }
                                .buttonStyle(PressableStyle())
                            }
                        }
                    }
                    FieldBlock(label: "エリア（任意）") { DSTextField(placeholder: "例: 下北沢 南口", text: $area) }
                    FieldBlock(label: "おすすめポイント（任意）") {
                        DSTextField(placeholder: "どこが好きか", text: $comment, axis: .vertical).lineLimit(3...6)
                    }
                    FieldBlock(label: "URL（任意）") {
                        DSTextField(placeholder: "https://", text: $url)
                            .keyboardType(.URL)
                            .textInputAutocapitalization(.never)
                    }
                    PrimaryButton("追加") { Task { await submit() } }
                        .disabled(name.trimmingCharacters(in: .whitespaces).isEmpty)
                }
                .padding(DS.screenPadding)
            }
        }
        .background(DS.background)
        .presentationDragIndicator(.visible)
    }

    private func submit() async {
        func optional(_ s: String) -> String? {
            let t = s.trimmingCharacters(in: .whitespacesAndNewlines)
            return t.isEmpty ? nil : t
        }
        do {
            try await store.add(.init(
                name: name.trimmingCharacters(in: .whitespaces), genre: genre,
                area: optional(area), comment: optional(comment), url: optional(url)
            ))
            await onAdded?()
            toast.show("おすすめを追加しました")
            dismiss()
        } catch {
            toast.show(error.localizedDescription)
        }
    }
}

// MARK: - 〇〇あったら誘って

/// 「〇〇あったら誘って」掲示板
struct InviteWishesListView: View {
    @Environment(AuthStore.self) private var auth
    @Environment(InviteWishesStore.self) private var store

    @State private var adding = false
    @State private var inviting: InviteWish?

    var body: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 0) {
                ComposePrompt(placeholder: "〇〇あったら誘って、を出す") { adding = true }

                if !store.receivedInvitations.isEmpty {
                    SectionHeader("あなたへの誘い") {
                        Text("\(store.receivedInvitations.count)件").font(DSFont.meta).foregroundStyle(DS.textMuted)
                    }
                    .padding(.top, 16)
                    .padding(.bottom, 4)
                    ForEach(store.receivedInvitations) { invitation in
                        NavigationLink {
                            ResidentDetailView(residentId: invitation.inviter.id)
                        } label: {
                            PostRow(name: invitation.inviter.displayName, avatarUrl: invitation.inviter.avatarUrl,
                                    meta: DateUtil.relativePast(invitation.createdAt), live: true) {
                                VStack(alignment: .leading, spacing: 4) {
                                    Text("「\(invitation.wishTitle)」に誘っています")
                                        .font(DSFont.caption)
                                        .foregroundStyle(DS.textSecondary)
                                    Text(invitation.message)
                                        .font(DSFont.body)
                                        .foregroundStyle(DS.text)
                                        .multilineTextAlignment(.leading)
                                }
                            }
                        }
                        .buttonStyle(.plain)
                    }
                    SectionHeader("みんなの「誘って」")
                        .padding(.top, 24)
                        .padding(.bottom, 4)
                }

                if store.wishes.isEmpty {
                    EmptyState("hand.wave", "まだ誰も出していません")
                }

                ForEach(store.wishes) { wish in
                    WishCard(wish: wish, isMine: wish.resident.id == auth.user?.id) {
                        inviting = wish
                    }
                }
            }
            .padding(.bottom, 32)
        }
        .refreshable { await store.load() }
        .task { await store.load() }
        .sheet(isPresented: $adding) { AddInviteWishSheet() }
        .sheet(item: $inviting) { WishInviteSheet(wish: $0) }
    }
}

/// 「誘って」の投稿。`showsOwner` が false（個人ページ）のときはアバターを出さない
struct WishCard: View {
    let wish: InviteWish
    let isMine: Bool
    var showsOwner = true
    let onInvite: () -> Void

    var body: some View {
        if showsOwner {
            PostRow(name: isMine ? "あなた" : wish.resident.displayName, avatarUrl: wish.resident.avatarUrl,
                    meta: DateUtil.relativePast(wish.createdAt)) {
                detail
            }
            .overlay(alignment: .topLeading) {
                NavigationLink { ResidentDetailView(residentId: wish.resident.id) } label: {
                    Color.clear.frame(width: 56, height: 56)
                }
                .buttonStyle(.plain)
            }
        } else {
            detail
                .padding(.horizontal, DS.screenPadding)
                .padding(.vertical, 12)
                .frame(maxWidth: .infinity, alignment: .leading)
                .overlay(alignment: .bottom) { Hairline().padding(.leading, DS.screenPadding) }
        }
    }

    private var detail: some View {
        HStack(alignment: .center, spacing: 12) {
            VStack(alignment: .leading, spacing: 4) {
                Text(wish.title)
                    .font(DSFont.body)
                    .foregroundStyle(DS.text)
                    .fixedSize(horizontal: false, vertical: true)
                if let note = wish.note {
                    Text(note)
                        .font(DSFont.caption)
                        .foregroundStyle(DS.textSecondary)
                }
            }
            Spacer(minLength: 0)
            if !isMine {
                PrimaryButton("誘う", size: .small, fullWidth: false, action: onInvite)
            }
        }
    }
}

struct AddInviteWishSheet: View {
    @Environment(InviteWishesStore.self) private var store
    @Environment(ToastCenter.self) private var toast
    @Environment(\.dismiss) private var dismiss

    @State private var title = ""
    @State private var note = ""

    private let presets = ["銭湯行くなら誘って", "飲みに行くなら誘って", "映画行くなら誘って", "ご飯作るなら誘って", "散歩するなら誘って"]

    var body: some View {
        VStack(spacing: 0) {
            SheetHeader("誘ってほしいこと", closeTitle: "キャンセル")
            ScrollView {
                VStack(alignment: .leading, spacing: 20) {
                    FieldBlock(label: "何に誘ってほしい？") {
                        DSTextField(placeholder: "例: 銭湯行くなら誘って", text: $title)
                    }
                    FlowLayout(spacing: 8) {
                        ForEach(presets, id: \.self) { preset in
                            Button { title = preset } label: {
                                TagChip(title: preset, selected: title == preset)
                            }
                            .buttonStyle(PressableStyle())
                        }
                    }
                    FieldBlock(label: "ひとこと（任意）") {
                        DSTextField(placeholder: "例: 平日の夜なら行けます", text: $note)
                    }
                    PrimaryButton("追加") {
                        Task {
                            do {
                                try await store.add(title: title.trimmingCharacters(in: .whitespaces), note: note)
                                toast.show("追加しました")
                                dismiss()
                            } catch {
                                toast.show(error.localizedDescription)
                            }
                        }
                    }
                    .disabled(title.trimmingCharacters(in: .whitespaces).isEmpty)
                }
                .padding(DS.screenPadding)
            }
        }
        .background(DS.background)
        .presentationDetents([.medium, .large])
        .presentationDragIndicator(.visible)
    }
}

struct WishInviteSheet: View {
    let wish: InviteWish

    @Environment(InviteWishesStore.self) private var store
    @Environment(ToastCenter.self) private var toast
    @Environment(\.dismiss) private var dismiss

    @State private var message = ""
    @State private var sending = false

    var body: some View {
        VStack(spacing: 0) {
            SheetHeader("誘う", closeTitle: "キャンセル")
            VStack(alignment: .leading, spacing: 16) {
                HStack(spacing: 12) {
                    wish.resident.avatar(size: 40)
                    VStack(alignment: .leading, spacing: 2) {
                        Text("\(wish.resident.displayName)さん")
                            .font(DSFont.name)
                            .foregroundStyle(DS.text)
                        Text("「\(wish.title)」")
                            .font(DSFont.caption)
                            .foregroundStyle(DS.textSecondary)
                    }
                }
                DSTextField(placeholder: "いつ・どこで・何をするか", text: $message, axis: .vertical)
                    .lineLimit(3...6)
                PrimaryButton(sending ? "送信中" : "誘う", systemImage: "paperplane", loading: sending) {
                    Task {
                        sending = true
                        defer { sending = false }
                        do {
                            try await store.invite(wish, message: message)
                            toast.show("誘いを送りました")
                            dismiss()
                        } catch {
                            toast.show(error.localizedDescription)
                        }
                    }
                }
                .disabled(sending || message.trimmingCharacters(in: .whitespaces).isEmpty)
                Spacer(minLength: 0)
            }
            .padding(DS.screenPadding)
        }
        .background(DS.background)
        .presentationDetents([.medium])
        .presentationDragIndicator(.visible)
    }
}
