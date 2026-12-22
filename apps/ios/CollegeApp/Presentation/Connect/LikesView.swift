import SwiftUI

/// 気になる（マチアプ風）。カードを右に振ると「気になる」、左で「スキップ」。
/// お互いに「気になる」したときだけマッチとして相手が分かる。
struct LikesView: View {
    @Environment(LikesStore.self) private var store
    @Environment(CoffeeChatStore.self) private var coffeeChat
    @Environment(ToastCenter.self) private var toast

    @State private var topic: String?
    @State private var drag: CGSize = .zero
    @State private var newMatch: LikeMatch?
    @State private var composingTo: ResidentRef?
    @State private var working = false

    var body: some View {
        Group {
            if store.loading {
                LoadingView()
            } else if let error = store.error, store.candidates.isEmpty, store.matches.isEmpty {
                ErrorRetryView(message: error) { Task { await store.load() } }
            } else {
                content
            }
        }
        .task { await store.load() }
        .sheet(item: $newMatch) { match in
            MatchedSheet(match: match) {
                newMatch = nil
                // 閉じるアニメーションが終わる前に次のシートを出すと表示されないので少し待つ
                Task {
                    try? await Task.sleep(for: .milliseconds(450))
                    composingTo = match.resident
                }
            }
        }
        .sheet(item: $composingTo) { recipient in
            CoffeeChatComposeSheet(recipient: recipient) { message in
                do {
                    try await coffeeChat.send(to: recipient.id, message: message)
                    toast.show("コーヒーチャットを申請しました")
                    return true
                } catch {
                    toast.show(error.localizedDescription)
                    return false
                }
            }
        }
    }

    private var content: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 0) {
                if store.receivedCount > 0 {
                    HStack(spacing: 8) {
                        LiveDot()
                        Text("\(store.receivedCount)人があなたを気になっています。お互いに気になるとマッチします")
                            .font(DSFont.caption)
                            .foregroundStyle(DS.text)
                    }
                    .padding(.horizontal, DS.screenPadding)
                    .padding(.vertical, 12)
                }

                if let candidate = store.candidates.first {
                    card(candidate)
                        .id(candidate.id)
                        .padding(.horizontal, DS.screenPadding)
                        .padding(.top, 4)
                    actionButtons(candidate)
                        .padding(.vertical, 16)
                } else {
                    EmptyState("checkmark.seal", "いまいる全員をチェックしました")
                }

                if !store.matches.isEmpty {
                    SectionHeader("マッチした人") {
                        Text("\(store.matches.count)人").font(DSFont.meta).foregroundStyle(DS.textMuted)
                    }
                    .padding(.top, 8)
                    .padding(.bottom, 12)
                    LazyVGrid(columns: [GridItem(.adaptive(minimum: 100), spacing: 12)], spacing: 16) {
                        ForEach(store.matches) { match in
                            matchTile(match)
                        }
                    }
                    .padding(.horizontal, DS.screenPadding)
                }
            }
            .padding(.bottom, 32)
        }
        .refreshable { await store.load() }
    }

    // MARK: - カード（写真が主役）

    private func card(_ candidate: ResidentMatch) -> some View {
        let resident = candidate.resident
        let shared = Set(candidate.sharedAttributes)
        return VStack(alignment: .leading, spacing: 0) {
            PhotoTile(name: resident.displayName, url: resident.avatarUrl)
                .aspectRatio(4 / 5, contentMode: .fit)
                .frame(maxWidth: .infinity)
                .overlay(alignment: .bottomLeading) {
                    VStack(alignment: .leading, spacing: 4) {
                        Text(resident.displayName)
                            .font(.system(size: 28, weight: .semibold))
                        if let affiliation = resident.affiliation {
                            Text(affiliation).font(DSFont.body)
                        }
                        if !shared.isEmpty {
                            Text("共通 \(shared.count)").font(DSFont.meta)
                        }
                    }
                    .foregroundStyle(.white)
                    .padding(16)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    // 写真の上の文字を読ませるための黒い下地（DESIGN.md で唯一許すグラデーション）
                    .background(LinearGradient(colors: [.clear, .black.opacity(0.6)], startPoint: .top, endPoint: .bottom))
                }
                .overlay(alignment: .topTrailing) {
                    if abs(drag.width) > 40 {
                        Text(drag.width > 0 ? "気になる" : "スキップ")
                            .font(.system(size: 17, weight: .semibold))
                            .foregroundStyle(.white)
                            .padding(.horizontal, 12)
                            .frame(height: 32)
                            .background(drag.width > 0 ? DS.accent : Color.black.opacity(0.6),
                                        in: RoundedRectangle(cornerRadius: 8, style: .continuous))
                            .padding(16)
                    }
                }

            VStack(alignment: .leading, spacing: 12) {
                if let bio = resident.bio {
                    Text(bio)
                        .font(DSFont.body)
                        .foregroundStyle(DS.text)
                        .fixedSize(horizontal: false, vertical: true)
                }
                VStack(alignment: .leading, spacing: 8) {
                    Text("どこが気になる？ 選ぶとマッチしたときに相手に伝わります")
                        .font(DSFont.meta)
                        .foregroundStyle(DS.textMuted)
                    FlowLayout(spacing: 6) {
                        ForEach(resident.attributes) { attribute in
                            Button {
                                topic = topic == attribute.value ? nil : attribute.value
                            } label: {
                                AttributeChip(attribute: attribute, highlighted: topic == attribute.value)
                                    .overlay(alignment: .topTrailing) {
                                        if shared.contains(attribute) && topic != attribute.value {
                                            LiveDot(size: 6).offset(x: 2, y: -2)
                                        }
                                    }
                            }
                            .buttonStyle(.plain)
                        }
                    }
                }
            }
            .padding(16)
        }
        .background(DS.background)
        .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).stroke(DS.hairline, lineWidth: 1))
        .offset(x: drag.width, y: drag.height * 0.2)
        .rotationEffect(.degrees(Double(drag.width) / 25))
        .gesture(
            DragGesture()
                .onChanged { drag = $0.translation }
                .onEnded { value in
                    if value.translation.width > 120 {
                        decide(candidate, like: true)
                    } else if value.translation.width < -120 {
                        decide(candidate, like: false)
                    } else {
                        withAnimation(.easeOut(duration: 0.25)) { drag = .zero }
                    }
                }
        )
    }

    private func actionButtons(_ candidate: ResidentMatch) -> some View {
        HStack(spacing: 40) {
            Spacer()
            circleButton("xmark", label: "スキップ", filled: false) { decide(candidate, like: false) }
            circleButton("heart.fill", label: "気になる", filled: true) { decide(candidate, like: true) }
            Spacer()
        }
        .disabled(working)
    }

    private func circleButton(_ icon: String, label: String, filled: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(systemName: icon)
                .font(.system(size: 24))
                .foregroundStyle(filled ? .white : DS.text)
                .frame(width: 64, height: 64)
                .background(filled ? DS.accent : DS.raised, in: Circle())
        }
        .buttonStyle(PressableStyle())
        .accessibilityLabel(label)
    }

    private func decide(_ candidate: ResidentMatch, like: Bool) {
        Task {
            working = true
            defer { working = false }
            withAnimation(.easeIn(duration: 0.2)) { drag = CGSize(width: like ? 500 : -500, height: 0) }
            try? await Task.sleep(for: .milliseconds(200))
            do {
                if like {
                    if let match = try await store.like(candidate, topic: topic) {
                        newMatch = match
                    }
                } else {
                    try await store.pass(candidate)
                }
            } catch {
                toast.show(error.localizedDescription)
            }
            topic = nil
            drag = .zero
        }
    }

    // MARK: - マッチ（顔の格子）

    private func matchTile(_ match: LikeMatch) -> some View {
        VStack(spacing: 6) {
            NavigationLink {
                ResidentDetailView(residentId: match.resident.id)
            } label: {
                VStack(spacing: 6) {
                    match.resident.avatar(size: 80)
                    Text(match.resident.displayName)
                        .font(DSFont.name)
                        .foregroundStyle(DS.text)
                        .lineLimit(1)
                    if let theirs = match.theirTopic {
                        Text("「\(theirs)」が気になる")
                            .font(DSFont.meta)
                            .foregroundStyle(DS.textSecondary)
                            .lineLimit(1)
                    }
                }
            }
            .buttonStyle(PressableStyle())
            if coffeeChat.pendingRequest(with: match.resident.id) == nil {
                SecondaryButton("コヒチャ", systemImage: "cup.and.saucer", size: .small) {
                    composingTo = match.resident
                }
            }
        }
    }
}

private struct MatchedSheet: View {
    let match: LikeMatch
    let onInvite: () -> Void

    @Environment(\.dismiss) private var dismiss

    var body: some View {
        VStack(spacing: 16) {
            match.resident.avatar(size: 96)
                .padding(4)
                .overlay(Circle().stroke(DS.accent, lineWidth: 2))
            Text("マッチしました")
                .font(DSFont.screenTitle)
                .foregroundStyle(DS.text)
            Text("\(match.resident.displayName)さんも、あなたのことが気になっています")
                .font(DSFont.body)
                .foregroundStyle(DS.textSecondary)
                .multilineTextAlignment(.center)
            if let theirs = match.theirTopic {
                Text("気になっているところ「\(theirs)」")
                    .font(DSFont.caption)
                    .foregroundStyle(DS.textSecondary)
            }
            PrimaryButton("コーヒーチャットに誘う", systemImage: "cup.and.saucer", action: onInvite)
                .padding(.top, 8)
            Button("あとで") { dismiss() }
                .font(DSFont.body)
                .foregroundStyle(DS.textSecondary)
        }
        .padding(24)
        .presentationDetents([.medium])
        .presentationDragIndicator(.visible)
    }
}
