import SwiftUI

/// 匿名文通。相手はランダムに選ばれ、お互いペンネームしか分からない。
/// DESIGN.md: DM の一覧（ペンネームの頭文字のアバター・最後の 1 行・時刻・未読の丸）と吹き出し
struct PenPalListView: View {
    @Environment(PenPalStore.self) private var store

    @State private var writing = false

    var body: some View {
        Group {
            if store.loading {
                LoadingView()
            } else if let error = store.error, store.threads.isEmpty {
                ErrorRetryView(message: error) { Task { await store.load() } }
            } else {
                content
            }
        }
        .task { await store.load() }
        .sheet(isPresented: $writing) {
            LetterComposeSheet(title: "誰かに手紙を出す", note: "カレッジの誰か 1 人にランダムで届きます。あなたの名前は相手に伝わりません") { body in
                try await store.start(letter: body)
            }
        }
    }

    private var content: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 0) {
                Button { writing = true } label: {
                    HStack(spacing: 12) {
                        Image(systemName: "envelope")
                            .font(.system(size: 20))
                            .foregroundStyle(DS.text)
                            .frame(width: 56, height: 56)
                            .background(DS.raised, in: Circle())
                        VStack(alignment: .leading, spacing: 2) {
                            Text("手紙を書く")
                                .font(DSFont.name)
                                .foregroundStyle(DS.text)
                            Text("カレッジの誰かにランダムで届きます。名前は明かされません")
                                .font(DSFont.caption)
                                .foregroundStyle(DS.textSecondary)
                                .multilineTextAlignment(.leading)
                        }
                        Spacer(minLength: 0)
                        Image(systemName: "square.and.pencil")
                            .font(.system(size: 20))
                            .foregroundStyle(DS.text)
                    }
                    .padding(.horizontal, DS.screenPadding)
                    .padding(.vertical, 12)
                    .contentShape(Rectangle())
                }
                .buttonStyle(PressableStyle())

                if !store.threads.isEmpty {
                    SectionHeader("やり取り")
                        .padding(.top, 16)
                        .padding(.bottom, 4)
                }

                ForEach(store.threads) { thread in
                    NavigationLink {
                        PenPalThreadView(threadId: thread.id)
                    } label: {
                        ThreadRow(thread: thread)
                    }
                    .buttonStyle(.plain)
                }
            }
            .padding(.bottom, 32)
        }
        .refreshable { await store.load() }
    }
}

private struct ThreadRow: View {
    let thread: PenPalThread

    private var unread: Bool { thread.unreadCount > 0 }

    var body: some View {
        HStack(spacing: 12) {
            Avatar(name: thread.partnerAlias, size: 56)
            VStack(alignment: .leading, spacing: 2) {
                HStack(spacing: 6) {
                    Text(thread.partnerAlias)
                        .font(DSFont.name)
                        .foregroundStyle(DS.text)
                        .lineLimit(1)
                    if thread.closedAt != nil {
                        Text("終了").font(DSFont.meta).foregroundStyle(DS.textMuted)
                    }
                }
                if let last = thread.lastLetter {
                    HStack(spacing: 4) {
                        Text((last.fromMe ? "あなた: " : "") + last.body)
                            .font(unread ? .system(size: 13, weight: .semibold) : DSFont.caption)
                            .foregroundStyle(unread ? DS.text : DS.textSecondary)
                            .lineLimit(1)
                        Text("・\(DateUtil.relativePast(last.createdAt))")
                            .font(DSFont.meta)
                            .foregroundStyle(DS.textMuted)
                            .fixedSize()
                    }
                }
                Text("あなたは \(thread.myAlias)")
                    .font(DSFont.meta)
                    .foregroundStyle(DS.textMuted)
            }
            Spacer(minLength: 8)
            if unread { LiveDot() }
        }
        .padding(.horizontal, DS.screenPadding)
        .padding(.vertical, 8)
        .contentShape(Rectangle())
    }
}

/// 1 つの文通のやり取り（吹き出し）
struct PenPalThreadView: View {
    let threadId: String

    @Environment(PenPalStore.self) private var store
    @Environment(ToastCenter.self) private var toast

    @State private var letters: [PenPalLetter] = []
    @State private var replying = false
    @State private var confirmClose = false
    @State private var reporting = false

    private var thread: PenPalThread? { store.threads.first { $0.id == threadId } }

    var body: some View {
        VStack(spacing: 0) {
            InlineTopBar(thread?.partnerAlias ?? "文通") {
                Menu {
                    Button("文通を終える", systemImage: "xmark.circle") { confirmClose = true }
                        .disabled(thread?.closedAt != nil)
                    Button("運営に通報する", systemImage: "exclamationmark.bubble", role: .destructive) { reporting = true }
                } label: {
                    Image(systemName: "ellipsis")
                        .font(.system(size: 20))
                        .foregroundStyle(DS.text)
                        .frame(width: 32, height: 32)
                }
            }
            ScrollView {
                VStack(spacing: 4) {
                    VStack(spacing: 8) {
                        Avatar(name: thread?.partnerAlias ?? "", size: 64)
                        Text(thread?.partnerAlias ?? "")
                            .font(DSFont.section)
                            .foregroundStyle(DS.text)
                        Text("匿名文通。あなたは \(thread?.myAlias ?? "") として書いています")
                            .font(DSFont.meta)
                            .foregroundStyle(DS.textMuted)
                    }
                    .padding(.vertical, 24)

                    ForEach(letters) { letter in
                        LetterBubble(letter: letter)
                    }
                    if thread?.closedAt != nil {
                        Text("この文通は終了しました")
                            .font(DSFont.meta)
                            .foregroundStyle(DS.textMuted)
                            .padding(.vertical, 12)
                    } else if letters.last?.fromMe == true {
                        Text("返事を待っています")
                            .font(DSFont.meta)
                            .foregroundStyle(DS.textMuted)
                            .padding(.vertical, 12)
                    }
                }
                .padding(.horizontal, DS.screenPadding)
                .padding(.bottom, 16)
            }
            .refreshable { await load() }

            if thread?.closedAt == nil {
                Button { replying = true } label: {
                    HStack {
                        Text("返事を書く")
                            .font(DSFont.body)
                            .foregroundStyle(DS.textMuted)
                        Spacer()
                        Image(systemName: "square.and.pencil")
                            .font(.system(size: 17))
                            .foregroundStyle(DS.text)
                    }
                    .padding(.horizontal, 16)
                    .frame(height: 44)
                    .overlay(Capsule().stroke(DS.hairline, lineWidth: 1))
                    .contentShape(Capsule())
                }
                .buttonStyle(PressableStyle())
                .padding(.horizontal, DS.screenPadding)
                .padding(.vertical, 8)
            }
        }
        .background(DS.background)
        .toolbar(.hidden, for: .navigationBar)
        .confirmationDialog("文通を終えますか", isPresented: $confirmClose, titleVisibility: .visible) {
            Button("終える", role: .destructive) {
                Task {
                    do {
                        try await store.close(threadId: threadId)
                        toast.show("文通を終えました")
                    } catch {
                        toast.show(error.localizedDescription)
                    }
                }
            }
            Button("キャンセル", role: .cancel) {}
        } message: {
            Text("相手にはもう手紙が届かなくなります")
        }
        .sheet(isPresented: $replying) {
            LetterComposeSheet(title: "\(thread?.partnerAlias ?? "")さんへ", note: nil) { body in
                let sent = try await store.send(threadId: threadId, body: body)
                letters.append(sent)
            }
        }
        .sheet(isPresented: $reporting) {
            ReportSheet { reason in
                try await store.report(threadId: threadId, reason: reason)
            }
        }
        .task { await load() }
    }

    private func load() async {
        do {
            letters = try await store.letters(threadId: threadId)
        } catch {
            toast.show(error.localizedDescription)
        }
    }
}

/// 手紙の吹き出し（自分 = アクセントの塗り・白文字、相手 = 一段上の面）
private struct LetterBubble: View {
    let letter: PenPalLetter

    var body: some View {
        VStack(alignment: letter.fromMe ? .trailing : .leading, spacing: 4) {
            Text(letter.body)
                .font(DSFont.body)
                .lineSpacing(4)
                .foregroundStyle(letter.fromMe ? .white : DS.text)
                .padding(.horizontal, 14)
                .padding(.vertical, 10)
                .background(letter.fromMe ? DS.accent : DS.raised,
                            in: RoundedRectangle(cornerRadius: 20, style: .continuous))
                .fixedSize(horizontal: false, vertical: true)
            Text(DateUtil.shortDateTime(letter.createdAt))
                .font(DSFont.meta)
                .foregroundStyle(DS.textMuted)
                .padding(.horizontal, 4)
        }
        .frame(maxWidth: .infinity, alignment: letter.fromMe ? .trailing : .leading)
        .padding(letter.fromMe ? .leading : .trailing, 48)
        .padding(.vertical, 4)
    }
}

/// 手紙を書くシート（新規・返事 共通）
private struct LetterComposeSheet: View {
    let title: String
    let note: String?
    let onSend: (String) async throws -> Void

    @Environment(ToastCenter.self) private var toast
    @Environment(\.dismiss) private var dismiss

    @State private var text = ""
    @State private var sending = false

    private var canSend: Bool { !sending && !text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }

    var body: some View {
        VStack(spacing: 0) {
            SheetHeader(title, closeTitle: "キャンセル")
            VStack(alignment: .leading, spacing: 12) {
                if let note {
                    Text(note)
                        .font(DSFont.caption)
                        .foregroundStyle(DS.textSecondary)
                }
                TextEditor(text: $text)
                    .font(DSFont.body)
                    .lineSpacing(4)
                    .scrollContentBackground(.hidden)
                    .padding(8)
                    .background(DS.raised, in: RoundedRectangle(cornerRadius: 10, style: .continuous))
                    .frame(minHeight: 220)
                Text("部屋番号や連絡先など、個人が分かることは書かないでください")
                    .font(DSFont.meta)
                    .foregroundStyle(DS.textMuted)
                PrimaryButton(sending ? "送信中" : "送る", systemImage: "paperplane", loading: sending) {
                    Task {
                        sending = true
                        defer { sending = false }
                        do {
                            try await onSend(text.trimmingCharacters(in: .whitespacesAndNewlines))
                            toast.show("手紙を送りました")
                            dismiss()
                        } catch {
                            toast.show(error.localizedDescription)
                        }
                    }
                }
                .disabled(!canSend)
                Spacer(minLength: 0)
            }
            .padding(DS.screenPadding)
        }
        .background(DS.background)
        .presentationDragIndicator(.visible)
    }
}

private struct ReportSheet: View {
    let onReport: (String) async throws -> Void

    @Environment(ToastCenter.self) private var toast
    @Environment(\.dismiss) private var dismiss
    @State private var reason = ""

    var body: some View {
        VStack(spacing: 0) {
            SheetHeader("運営に通報", closeTitle: "キャンセル")
            VStack(alignment: .leading, spacing: 16) {
                FieldBlock(label: "どんなことがありましたか（任意）",
                           note: "運営が内容を確認します。あなたが通報したことは相手に伝わりません") {
                    DSTextField(placeholder: "内容", text: $reason, axis: .vertical)
                        .lineLimit(3...6)
                }
                PrimaryButton("通報する") {
                    Task {
                        do {
                            try await onReport(reason)
                            toast.show("通報しました")
                            dismiss()
                        } catch {
                            toast.show(error.localizedDescription)
                        }
                    }
                }
                Spacer(minLength: 0)
            }
            .padding(DS.screenPadding)
        }
        .background(DS.background)
        .presentationDetents([.medium])
        .presentationDragIndicator(.visible)
    }
}
