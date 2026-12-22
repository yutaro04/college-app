import SwiftUI

/// Web 版 `SettingsView.tsx` + `ProfileView.tsx` の移植。
/// 通知設定は Web 版でも未完成扱いで非表示なので、ここでも載せていない。
struct SettingsScreen: View {
    @Environment(AuthStore.self) private var auth

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                SheetHeader("設定")
                if auth.isSignedIn {
                    ProfileForm()
                } else {
                    LoginView()
                    NavigationLink { InfoScreen() } label: {
                        ListRow(systemImage: "info.circle", title: "各種情報")
                    }
                    .buttonStyle(.plain)
                    .padding(.bottom, 24)
                }
            }
            .background(DS.background)
            .toolbar(.hidden, for: .navigationBar)
        }
    }
}

private struct ProfileForm: View {
    @Environment(AuthStore.self) private var auth
    @Environment(ToastCenter.self) private var toast

    @State private var name = ""
    @State private var saving = false
    @State private var showSignOutConfirm = false

    private var canSave: Bool {
        let trimmed = name.trimmingCharacters(in: .whitespacesAndNewlines)
        return !saving && !trimmed.isEmpty && trimmed != auth.profile?.display_name
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                if AppConfig.useMockAPI {
                    HStack(spacing: 8) {
                        Image(systemName: "testtube.2").font(.system(size: 15))
                        Text("モックモード。表示中のデータはすべてダミーです").font(DSFont.caption)
                    }
                    .foregroundStyle(DS.textSecondary)
                    .padding(.horizontal, DS.screenPadding)
                    .padding(.vertical, 12)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(DS.raised)
                }

                // Instagram のプロフィール編集のように、アバターと名前を上に
                HStack(spacing: 16) {
                    Avatar(name: auth.profile?.display_name ?? name, url: auth.profile?.avatar_url, size: 64)
                    VStack(alignment: .leading, spacing: 4) {
                        Text(auth.profile?.display_name ?? "-")
                            .font(DSFont.section)
                            .foregroundStyle(DS.text)
                        Text(auth.user?.email ?? "-")
                            .font(DSFont.caption)
                            .foregroundStyle(DS.textSecondary)
                            .lineLimit(1)
                    }
                }
                .padding(DS.screenPadding)

                VStack(alignment: .leading, spacing: 12) {
                    FieldBlock(label: "ユーザー名") {
                        DSTextField(placeholder: "ユーザー名", text: $name)
                            .onChange(of: name) { _, new in
                                if new.count > 40 { name = String(new.prefix(40)) }
                            }
                    }
                    PrimaryButton(saving ? "保存中" : "保存", size: .regular, loading: saving) {
                        Task { await save() }
                    }
                    .disabled(!canSave)
                }
                .padding(.horizontal, DS.screenPadding)
                .padding(.bottom, 24)

                Hairline()
                NavigationLink { MyDirectoryProfileView() } label: {
                    ListRow(systemImage: "person.crop.circle", title: "プロフィール編集", value: "画像・自己紹介・タグ")
                }
                .buttonStyle(.plain)
                Hairline().padding(.leading, 56)
                NavigationLink { InfoScreen() } label: {
                    ListRow(systemImage: "info.circle", title: "各種情報")
                }
                .buttonStyle(.plain)
                Hairline()

                Button { showSignOutConfirm = true } label: {
                    ListRow(systemImage: "rectangle.portrait.and.arrow.right", title: "ログアウト", chevron: false, destructive: true)
                }
                .buttonStyle(.plain)
                .padding(.top, 24)
            }
            .padding(.bottom, 32)
        }
        .onAppear { name = auth.profile?.display_name ?? "" }
        .onChange(of: auth.profile?.display_name) { _, new in
            if let new, name.isEmpty { name = new }
        }
        .confirmationDialog("ログアウトしますか", isPresented: $showSignOutConfirm, titleVisibility: .visible) {
            Button("ログアウト", role: .destructive) {
                Task { await auth.signOut() }
            }
            Button("キャンセル", role: .cancel) {}
        }
    }

    private func save() async {
        saving = true
        defer { saving = false }
        do {
            try await auth.updateDisplayName(name)
            toast.show("名前を変更しました")
        } catch {
            toast.show("変更に失敗しました")
        }
    }
}
