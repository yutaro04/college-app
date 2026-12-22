# COLLEGE APP (Android)

> モノレポ内の Android アプリ層。全体像は [ルートの AGENTS.md](../../AGENTS.md) を参照。

SHIMOKITA COLLEGE 向け「COLLEGE APP」の Android ネイティブ版。[`apps/ios`](../ios) の SwiftUI 実装を
Kotlin + Jetpack Compose に移植したもの。画面・機能・API の叩き方は iOS 版と同じ。

- **言語 / UI**: Kotlin 2.0 + Jetpack Compose（Material 3）。minSdk 26（Android 8.0）/ targetSdk 35
- **ビルド**: Gradle 8.11（ラッパー同梱）+ Android Gradle Plugin 8.7。JDK 17
- **主なライブラリ**: OkHttp（通信）、kotlinx.serialization（JSON）、Coil（画像）、Media3（ExoPlayer で再生・
  Transformer で 2 秒クリップの切り出しと思い出ビデオの合成）、Google Play 開発者サービス（Google ログイン）、
  Firebase Cloud Messaging（プッシュ通知）、security-crypto（セッショントークンの暗号化保存）

---

## アーキテクチャ

```
┌──────────────┐
│  Android アプリ  │── Google Play 開発者サービスで Google にログイン（AuthorizationClient）
└──────┬───────┘
       │ すべての通信（Bearer セッション）
       ▼
┌──────────────────────────┐
│ services/api（Workers + D1 + R2） │──▶ FCM（Android へのプッシュ通知）
└──────────────────────────┘
```

iOS 版と同じく通信先は新 API（`services/api`）だけ。サーバー側のシークレットはアプリに一切持たない。

| 機能 | 経路 |
| --- | --- |
| ログイン | `GoogleAuth`（Play 開発者サービスの AuthorizationClient。Android 用 OAuth クライアント）で access token を得て `POST /auth/google` に送り、新 API のセッショントークン（無期限）を得る。暗号化した SharedPreferences（`SecureStore`）に保存し、ログアウトするまで残す。Google の refresh token は端末にも持たず、access token が要るたびに Play 開発者サービスから取り直す |
| プッシュ通知 | FCM の登録トークンを `POST /devices`（`environment: "fcm"`）に登録。サーバーが FCM HTTP v1 で送る。お気に入りイベントの通知は端末内（AlarmManager）で予約する |
| ランドリー | `GET /laundry-machines`・`POST /laundry-machines/:id/start`・`/pickup`・`PATCH /laundry-machines/:id`（自己申告式）。自分が開始した機械の終了通知は端末内（AlarmManager。`LaundryReminders`） |
| そのほか | iOS 版と同じ（[`apps/ios/README.md`](../ios/README.md) の表を参照） |

### デザイン

見た目のルールは [`DESIGN.md`](../../DESIGN.md)（SNS 型。Instagram / Threads 風）。部品は `presentation/shared/DesignSystem.kt`
（`ScreenTopBar`・`UnderlineTabs`・`PostRow`・`StoryAvatar`・`SearchField`・`TagChip`・`EmptyState`・`LiveDot` など。使い方はファイル先頭）、
色は `presentation/theme/DesignSystem.kt` の `DS` と `SocialTheme`。カレンダー（押した先の画面も含む）だけは今までの `CollegeTheme`・`cardStyle` のまま。
ボタンは `hima/SocialComponents.kt` の `PrimaryButton`（クリムゾン）・`SecondaryButton`（一段上の面）・`CapsuleButton`。

### 画面構成（タブ）

| タブ | 画面 | 中身 |
| --- | --- | --- |
| Calendar | `presentation/calendar/CalendarScreen.kt` | イベント一覧・作成・お気に入り |
| ひま | `presentation/hima/HimaScreen.kt` | いまひま・募集・空き時間 |
| 交流 | `presentation/connect/ConnectScreen.kt` | 図鑑（`DirectoryPeopleView`）・コヒチャ・気になる・文通・おすすめ店・誘って。6 つあるので上部のタブ（`UnderlineTabs`）は横スクロールになる |
| ランドリー | `presentation/laundry/LaundryScreen.kt` | 旧 Web 版（`LaundryRoom.tsx`）と同じ、実際のランドリーの並びの見取り図（左の壁: 洗濯機 S1〜S5 と乾燥機 1〜4 が交互、通路、右の壁: 洗濯機 A1〜A4・S6〜S9、下に入口）。男子 / 女子の切り替え（前回の選択を `laundry.room` に保存）。機械を押すとシートで開始・取り出した・コメント・ステータス変更。表示中は 60 秒ごとに読み直す |
| 日記 | `presentation/diary/DiaryScreen.kt` | SetLog 風。日常（今日の 2 秒・月のサムネイルのカレンダー・「この月を再生」・書き出し）とイベント。右上の歯車から Settings。詳しくは下の「日記」 |

### 日記（アプリ内カメラ・ストーリー）

- **撮影はアプリ内カメラ**（`presentation/diary/DiaryCamera.kt`、CameraX の `Recorder` + `VideoCapture`）。端末のカメラアプリは使わない。
  日常は 720p（`Quality.HD`）、イベントは 1080p（`Quality.FHD`）で 16:9 に撮る。
  - **向き**: 画面の向きは固定しない（以前は横に固定していたが、端末によっては固定が効かず、縦の画面に横用の配置が出て撮影ボタンが見切れた）。
    iOS と同じく、端末の持ち方を `OrientationEventListener` で見て録画の向き（`targetRotation`）を変える。横に持てば横長で録れ、
    縦のままなら縦で録って `ClipProcessing` が中央を 16:9 に切り抜く（ファインダーでは残らない上下を暗くする）。
    配置は画面の縦横に合わせる（縦: 撮影ボタンは下、横: 右）。`MainActivity` の `configChanges` は、回転で画面の状態が消えないように残してある
  - 大きな撮影ボタン（白い輪）を押すと 2 秒で自動で止まる（輪がクリムゾンで一周）。前後カメラの切り替え、ライト（外カメラだけ）、閉じる。
    左下からライブラリの動画も選べる
  - 撮ったら `ClipProcessing.trimToClip` で 2 秒・横長に切り出し、ループ再生のプレビューで「撮り直す」/「使う」。
    「使う」は切り出し済みのファイルを `DiaryStore.add(…, processed = true)` / `EventClipsStore.add(…, processed = true)` に渡す（もう一度は書き出さない）
  - 権限は CAMERA と RECORD_AUDIO。カメラを断られたら「設定を開く」を出す（マイクだけ断られたら音なしで撮る）
- **見る**: Instagram のストーリー風の全画面プレーヤー（`StoryPlayer.kt`）。上に進み具合の棒、左 1/3 のタップで前・それ以外で次、
  再生し終えたら次へ、下にスワイプか戻るで閉じる。自分のクリップは右上のごみ箱で消せる。
  日常は日付のマス（みんなの分）、イベントはクリップを押すと開く。投稿がない日（今日まで）のマスを押すと、その日のカメラが開く
- **この月を再生**: その月の自分のクリップを日付順に続けて流す（同じプレーヤー。書き出しはしない）。ファイルとして残すときは「書き出す」（`MemoryVideoComposer`）
- 色・文字・部品は `DiaryStyle.kt`（DESIGN.md の値をこのファイルだけで持つ）。上部バーとタブは `DiaryScreen.kt` の `DiaryHeader` 1 か所にあり、
  共通の部品に置き換えやすくしてある

### ディレクトリ構成（DDD）

```
app/src/main/java/college/hlab/collegeapp/
├─ app/              Application・MainActivity（起動・Google 認可画面・通知許可のつなぎ）
├─ domain/           エンティティ（iOS の Domain/ と同じ型・同じ JSON）
├─ application/      状態を持つストア（AuthStore・EventsStore・DirectoryStore …）。Compose の State で持つ
├─ infrastructure/   API クライアント（network/）・認証・保存・通知・動画処理（media/）・モック（mock/）
├─ presentation/     Compose の画面（タブごとのフォルダ）・テーマ・共通部品
└─ shared/           日付の整形など
```

iOS との対応:

| iOS | Android |
| --- | --- |
| `@Observable` のストア + `.environment` | `mutableStateOf` を持つストア（`AppStores`）+ `LocalStores.current` |
| `NavigationStack` / `NavigationLink` | `NavStack` + `LocalNavigator.current.push { … }`（`presentation/shared/NavStack.kt`） |
| `CollegeAPI` の extension | `CollegeAPI` の拡張関数（`CollegeAPI+Xxx.kt`） |
| キーチェーン | `SecureStore`（EncryptedSharedPreferences） |
| UserDefaults | `Defaults.prefs`（SharedPreferences） |
| 起動引数（`-UseMockAPI YES`） | Intent の extra（`--ez UseMockAPI true`。`LaunchArgs`） |
| AVFoundation | Media3（Transformer / ExoPlayer）、撮影は CameraX |
| APNs | FCM |

---

## セットアップ

### 1. Android SDK

Android Studio を入れるか、コマンドラインツールで SDK（platform 35・build-tools 35）を入れ、
`local.properties` に `sdk.dir=/Users/<you>/Library/Android/sdk` を書く（Android Studio で開けば自動で作られる）。

### 2. Google の OAuth クライアント（Android 用）を作る（必須）

1. Google Cloud Console（iOS 用と同じプロジェクト）> API とサービス > 認証情報 >「OAuth クライアント ID を作成」
2. 種類は **Android**、パッケージ名は `college.hlab.collegeapp`
3. SHA-1 証明書フィンガープリントに、署名に使う鍵の SHA-1 を入れる
   - 開発用（debug ビルド）: `keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android`
   - リリース用: リリース鍵、または Play Console の「アプリの署名」に出る SHA-1（鍵ごとにクライアントを作る）
4. 発行されたクライアント ID を `services/api/wrangler.jsonc` の `GOOGLE_CLIENT_IDS` に **カンマ区切りで追加**してデプロイする
   （アプリ側にクライアント ID を書く必要はない。Play 開発者サービスがパッケージ名と署名で見分ける）

同意画面（「内部」）と Calendar API は iOS 用で設定済みのものがそのまま使われる。

### 3. プッシュ通知（FCM）

1. [Firebase コンソール](https://console.firebase.google.com/)で Firebase プロジェクトを用意する
   （上の Google Cloud プロジェクトに追加しても、新しく作ってもよい。ログインは Firebase を使わないので、別のプロジェクトでも動く）
2. Android アプリ（パッケージ名 `college.hlab.collegeapp`）を登録し、`google-services.json` を `app/` に置く
   （このファイルがあるときだけ google-services プラグインが当たる。無くてもビルドでき、通知が来ないだけ）
3. プロジェクトの設定 > サービス アカウント >「新しい秘密鍵の生成」で JSON を取り、新 API に登録する:
   `npx wrangler secret put FCM_SERVICE_ACCOUNT < firebase-service-account.json`（`services/api` で実行）
4. 新 API のマイグレーション 0010（`device_tokens` に fcm を追加）を `npm run db:migrate:remote` で適用してからデプロイする

### 4. ビルド・実行

```sh
./gradlew :app:assembleDebug                      # app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:installDebug                       # 接続中の端末・エミュレータに入れる
adb shell am start -n college.hlab.collegeapp/.app.MainActivity
```

Android Studio で `apps/android` を開いて ▶ でもよい。

### 5. テスターに配る（Firebase App Distribution）

TestFlight の代わりに Firebase App Distribution で配る（Play ストアには出していない）。

- **リリース署名**: `app/build.gradle.kts` が `local.properties` の `releaseStoreFile` / `releaseStorePassword` /
  `releaseKeyAlias` / `releaseKeyPassword` を読んで署名する（無ければ署名なしの APK になり、配れない）。
  キーストアはリポジトリの外（`~/.android/college-app-release.jks`）に置いてある。**キーストアとパスワードを失うと
  同じアプリとして更新できなくなる**ので、別の場所にも必ずバックアップすること
- リリース鍵の SHA-1 は `4B:CD:C0:F2:76:A0:63:EB:36:8B:82:96:92:40:A0:95:DE:E4:7F:53`。
  これを登録した Android 用 OAuth クライアントが `GOOGLE_CLIENT_IDS` に入っていないと、配った版ではログインできない
- 配る手順:
  1. `app/build.gradle.kts` の `versionCode` を 1 つ上げる（`versionName` も必要なら）
  2. `./gradlew :app:assembleRelease` → `app/build/outputs/apk/release/app-release.apk`
  3. Firebase コンソール > App Distribution に APK を上げ、テスター（またはグループ）を選んで配布する
- テスターはメールのリンクから入れる（初回だけ「提供元不明のアプリ」の許可が要る）。新しい版を配ると通知が届く

---

## モックモード（Intent の extra で有効にする）

既定では本番の API に繋ぎ、Google ログインを求める。`UseMockAPI` を渡すとモックモードになり、
`infrastructure/mock/MockInterceptor.kt` が `services/api` 宛ての通信をすべて横取りし、`MockBackend`（インメモリ）が
iOS 版と同じダミーデータを返す。ログインも自動。プロセスを作り直すと初期状態に戻る。

```sh
adb shell am start -S -n college.hlab.collegeapp/.app.MainActivity --ez UseMockAPI true
# 最初に開くタブ・セグメントも iOS と同じ名前で指定できる
adb shell am start -S -n college.hlab.collegeapp/.app.MainActivity --ez UseMockAPI true \
  -e InitialTab connect -e InitialSegment likes
# ランドリー（モックは使用中・完了・使用不可の機械を最初から入れてある）
adb shell am start -S -n college.hlab.collegeapp/.app.MainActivity --ez UseMockAPI true -e InitialTab laundry
```

## 開発時にローカルの API を叩く

```sh
# エミュレータからは Mac の localhost が 10.0.2.2 に見える（http はこのアドレスにだけ許可している）
adb shell am start -S -n college.hlab.collegeapp/.app.MainActivity -e CollegeAPIBaseURL http://10.0.2.2:8787 \
  -e DebugSessionToken <token> -e DebugResidentId <resident id>   # debug ビルドだけ。iOS と同じテスト用セッション
```
