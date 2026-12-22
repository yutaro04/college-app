import SwiftUI

/// カレッジ生図鑑（交流タブの「図鑑」）。居住者一覧・タグ絞り込み・共通点の多い人（マッチング）。
/// 交流タブ（`ConnectScreen`）の NavigationStack の中に置くので、自分では NavigationStack を持たない。
/// DESIGN.md: 検索欄 → 「共通点が多い人」の横スクロール → みんなの行
struct DirectoryPeopleView: View {
    @Environment(AuthStore.self) private var auth
    @Environment(DirectoryStore.self) private var store

    @State private var showingFilter = false

    var body: some View {
        @Bindable var store = store
        VStack(spacing: 0) {
            HStack(spacing: 8) {
                SearchField(placeholder: "名前・タグで検索", text: $store.query) {
                    Task { try? await store.search() }
                }
                Button {
                    showingFilter = true
                } label: {
                    Image(systemName: "line.3.horizontal.decrease")
                        .font(.system(size: 17))
                        .foregroundStyle(store.selectedAttributes.isEmpty ? DS.text : DS.background)
                        .frame(width: 40, height: 40)
                        .background(store.selectedAttributes.isEmpty ? DS.raised : DS.text,
                                    in: RoundedRectangle(cornerRadius: 10, style: .continuous))
                }
                .buttonStyle(PressableStyle())
                .accessibilityLabel("タグで絞り込む")
            }
            .padding(.horizontal, DS.screenPadding)
            .padding(.vertical, 8)

            Group {
                if store.loading {
                    LoadingView()
                } else if let error = store.error, store.residents.isEmpty {
                    ErrorRetryView(message: error) { Task { await store.load() } }
                } else {
                    content
                }
            }
            .frame(maxHeight: .infinity)
        }
        .onChange(of: store.query) { _, new in
            // 消して空になったときは全件に戻す
            if new.isEmpty { Task { try? await store.search() } }
        }
        .sheet(isPresented: $showingFilter) {
            AttributeFilterSheet()
        }
        .task(id: auth.session?.user.id) {
            guard auth.isSignedIn else { return }
            await store.load()
        }
    }

    private var content: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 0) {
                if !store.selectedAttributes.isEmpty {
                    selectedFilters
                } else if store.query.isEmpty, !store.matches.isEmpty {
                    matchesSection
                }

                SectionHeader(store.selectedAttributes.isEmpty && store.query.isEmpty ? "みんな" : "検索結果") {
                    Text("\(store.residents.count)人").font(DSFont.meta).foregroundStyle(DS.textMuted)
                }
                .padding(.top, 16)
                .padding(.bottom, 4)

                if store.residents.isEmpty {
                    EmptyState("person.2", "該当する人がいません")
                } else {
                    ForEach(store.residents) { resident in
                        NavigationLink {
                            ResidentDetailView(residentId: resident.id)
                        } label: {
                            ResidentRow(resident: resident, myAttributes: Set(store.me?.attributes ?? []), isMe: resident.id == store.me?.id)
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
            .padding(.bottom, 32)
        }
        .refreshable { await store.load() }
    }

    private var matchesSection: some View {
        VStack(alignment: .leading, spacing: 12) {
            SectionHeader("共通点が多い人")
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach(store.matches) { match in
                        NavigationLink {
                            ResidentDetailView(residentId: match.resident.id)
                        } label: {
                            MatchCard(match: match)
                        }
                        .buttonStyle(PressableStyle())
                    }
                }
                .padding(.horizontal, DS.screenPadding)
            }
        }
        .padding(.top, 8)
    }

    private var selectedFilters: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                Text("タグで絞り込み中（どれかに一致）")
                    .font(DSFont.caption)
                    .foregroundStyle(DS.textSecondary)
                Spacer()
                Button("クリア") { Task { await store.clearFilters() } }
                    .font(.system(size: 13, weight: .semibold))
                    .foregroundStyle(DS.text)
            }
            FlowLayout(spacing: 6) {
                ForEach(store.selectedAttributes) { attribute in
                    Button {
                        Task { await store.toggleFilter(attribute) }
                    } label: {
                        AttributeChip(attribute: attribute, highlighted: true, removable: true)
                    }
                    .buttonStyle(.plain)
                }
            }
        }
        .padding(.horizontal, DS.screenPadding)
        .padding(.top, 8)
    }
}

/// 一覧の 1 行（アバター 56、名前、所属・タグ 1 行）
private struct ResidentRow: View {
    let resident: Resident
    let myAttributes: Set<ResidentAttribute>
    let isMe: Bool

    private var sharedCount: Int {
        isMe ? 0 : resident.attributes.filter { myAttributes.contains($0) }.count
    }

    private var subtitle: String {
        if let bio = resident.bio, !bio.isEmpty { return bio }
        let tags = resident.attributes.filter { $0.categoryKey != "university" && $0.categoryKey != "company" }
        return tags.prefix(4).map(\.value).joined(separator: "・")
    }

    var body: some View {
        HStack(spacing: 12) {
            ResidentAvatar(id: resident.id, name: resident.displayName, avatarUrl: resident.avatarUrl, size: 56)
            VStack(alignment: .leading, spacing: 2) {
                HStack(spacing: 6) {
                    Text(resident.displayName)
                        .font(DSFont.name)
                        .foregroundStyle(DS.text)
                        .lineLimit(1)
                    if isMe {
                        Text("あなた").font(DSFont.meta).foregroundStyle(DS.textMuted)
                    }
                }
                if let affiliation = resident.affiliation {
                    Text(affiliation)
                        .font(DSFont.caption)
                        .foregroundStyle(DS.textSecondary)
                        .lineLimit(1)
                }
                if !subtitle.isEmpty {
                    Text(subtitle)
                        .font(DSFont.caption)
                        .foregroundStyle(DS.textMuted)
                        .lineLimit(1)
                }
            }
            Spacer(minLength: 8)
            if sharedCount > 0 {
                Text("共通 \(sharedCount)")
                    .font(DSFont.meta)
                    .foregroundStyle(DS.textSecondary)
            }
        }
        .padding(.horizontal, DS.screenPadding)
        .padding(.vertical, 8)
        .contentShape(Rectangle())
    }
}

/// 「共通点が多い人」の縦長カード（アバター 64、名前、共通のタグ数）
private struct MatchCard: View {
    let match: ResidentMatch

    var body: some View {
        VStack(spacing: 8) {
            ResidentAvatar(id: match.resident.id, name: match.resident.displayName, avatarUrl: match.resident.avatarUrl, size: 64)
            Text(match.resident.displayName)
                .font(DSFont.name)
                .foregroundStyle(DS.text)
                .lineLimit(1)
            Text(match.sharedAttributes.prefix(2).map(\.value).joined(separator: "・"))
                .font(DSFont.meta)
                .foregroundStyle(DS.textSecondary)
                .lineLimit(1)
            Text("共通 \(match.sharedAttributes.count)")
                .font(.system(size: 12, weight: .semibold))
                .foregroundStyle(DS.text)
                .padding(.horizontal, 10)
                .frame(height: 24)
                .background(DS.raised, in: RoundedRectangle(cornerRadius: 8, style: .continuous))
        }
        .frame(width: 132)
        .padding(.vertical, 16)
        .padding(.horizontal, 8)
        .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).stroke(DS.hairline, lineWidth: 1))
    }
}

/// カテゴリ別に、図鑑に登場するタグを選んで絞り込むシート
private struct AttributeFilterSheet: View {
    @Environment(DirectoryStore.self) private var store

    @State private var all: [ResidentAttribute] = []

    var body: some View {
        VStack(spacing: 0) {
            SheetHeader("タグで絞り込む", closeTitle: "完了") {
                Button("クリア") { Task { await store.clearFilters() } }
                    .font(DSFont.body)
                    .foregroundStyle(store.selectedAttributes.isEmpty ? DS.textMuted : DS.text)
                    .disabled(store.selectedAttributes.isEmpty)
            }
            ScrollView {
                VStack(alignment: .leading, spacing: 24) {
                    ForEach(store.categories) { category in
                        let tags = all.filter { $0.categoryKey == category.key }
                        if !tags.isEmpty {
                            VStack(alignment: .leading, spacing: 8) {
                                Label(category.label, systemImage: CategoryStyle.icon(category.key))
                                    .font(DSFont.caption)
                                    .foregroundStyle(DS.textSecondary)
                                FlowLayout(spacing: 6) {
                                    ForEach(tags) { tag in
                                        Button {
                                            Task { await store.toggleFilter(tag) }
                                        } label: {
                                            AttributeChip(attribute: tag, highlighted: store.selectedAttributes.contains(tag))
                                        }
                                        .buttonStyle(.plain)
                                    }
                                }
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
        .task {
            all = await store.suggestAttributes(categoryKey: nil, q: "")
        }
    }
}
