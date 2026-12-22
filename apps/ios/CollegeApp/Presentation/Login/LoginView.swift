import SwiftUI

/// Web 版 `LoginScreen.tsx` の移植。
struct LoginView: View {
    @Environment(AuthStore.self) private var auth
    @State private var signingIn = false

    var body: some View {
        VStack(spacing: 0) {
            Spacer()
            VStack(spacing: 12) {
                Text("COLLEGE APP")
                    .font(DSFont.screenTitle)
                    .foregroundStyle(DS.text)
                Text("SHIMOKITA COLLEGE の寮生のためのアプリ")
                    .font(DSFont.caption)
                    .foregroundStyle(DS.textSecondary)
            }
            Spacer()

            VStack(spacing: 12) {
                if let authError = auth.authError {
                    Text(authError)
                        .font(DSFont.caption)
                        .foregroundStyle(DS.accent)
                        .multilineTextAlignment(.center)
                }

                Button {
                    Task {
                        signingIn = true
                        await auth.signInWithGoogle()
                        signingIn = false
                    }
                } label: {
                    HStack(spacing: 12) {
                        if signingIn {
                            ProgressView().controlSize(.small)
                        } else {
                            GoogleMark()
                        }
                        Text(signingIn ? "ログイン中" : "Google でログイン")
                            .font(.system(size: 15, weight: .semibold))
                            .foregroundStyle(DS.text)
                    }
                    .frame(maxWidth: .infinity)
                    .frame(height: 48)
                    .background(DS.raised, in: RoundedRectangle(cornerRadius: 10, style: .continuous))
                }
                .buttonStyle(PressableStyle())
                .disabled(signingIn)

                Text("\(AppConfig.allowedDomain) のアカウントだけ使えます")
                    .font(DSFont.meta)
                    .foregroundStyle(DS.textMuted)
            }
            .padding(.bottom, 32)
        }
        .padding(.horizontal, 24)
        .frame(maxWidth: 480)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(DS.background)
    }
}

/// Google の 4 色マーク
private struct GoogleMark: View {
    var body: some View {
        ZStack {
            Circle()
                .trim(from: 0.0, to: 0.25)
                .stroke(Color(red: 0.918, green: 0.263, blue: 0.208), lineWidth: 4)
            Circle()
                .trim(from: 0.25, to: 0.5)
                .stroke(Color(red: 0.984, green: 0.737, blue: 0.020), lineWidth: 4)
            Circle()
                .trim(from: 0.5, to: 0.75)
                .stroke(Color(red: 0.204, green: 0.659, blue: 0.325), lineWidth: 4)
            Circle()
                .trim(from: 0.75, to: 1.0)
                .stroke(Color(red: 0.259, green: 0.522, blue: 0.957), lineWidth: 4)
        }
        .rotationEffect(.degrees(-45))
        .frame(width: 18, height: 18)
    }
}
