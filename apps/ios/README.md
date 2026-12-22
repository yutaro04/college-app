# COLLEGE APP (iOS)

> モノレポ内の iOS アプリ層。全体像は [ルート README](../../README.md) を参照。

SHIMOKITA COLLEGE 向け「COLLEGE APP」の iOS ネイティブ版。
Web 版（Next.js PWA）の `collegeCalendar/frontend` を SwiftUI に移植したもの。

- **言語 / UI**: Swift 5 + SwiftUI（iOS 17.0 以上）
- **外部依存ライブラリ: なし**（SPM / CocoaPods 不要。`open CollegeApp.xcodeproj` してすぐビルドできる）

---

## アーキテクチャ

```
┌──────────────┐
│     iOS アプリ     │── Google に直接ログイン（PKCE）
└──────┬───────┘
       │ すべての通信（Bearer セッション）
       ▼
┌──────────────────────────┐
│ services/api（Workers + D1 + R2） │──▶ GAS（共有カレンダーの読み書き。予定は 15 分ごとに D1 へ）
└──────────────────────────┘──▶ Google Calendar（プライベートへの作成）
```

**Supabase は廃止済み。** サーバー側のシークレット（GAS のシークレット等）は iOS に一切持たない。
アプリに埋め込むのは公開してよい値（Google の iOS 用 OAuth クライアント ID など）だけ。

| 機能 | 経路 |
| --- | --- |
| ログイン | Google に直接ログイン（`GoogleAuth`。PKCE + `ASWebAuthenticationSession`、client secret なし）→ access token を `POST /auth/google` に送って新 API のセッショントークン（無期限）を得る。どちらもキーチェーンに保存し、ログアウトするまで残す |
| 表示名・ひま・招待グループ・MY EVENT | 新 API（`/residents/me`・`/hima-statuses`・`/invite-groups`・`/invite-directory`・`/calendar-events/mine`） |
| イベント一覧 | 新 API `GET /calendar-events`（サーバーが GAS から取って D1 に溜めたもの）。今日から 30 日分ずつ読み、端末にキャッシュする（`EventsStore` / `CalendarCacheFile`）。サーバーの版が変わったときだけ読み直す |
| 投稿フォームの設定 | 新 API `GET /calendar-events/config` |
| イベント作成 | 新 API `POST /calendar-events`（プライベートのときは端末の Google access token を添える） |
| 図鑑・交流 | 新 API |
| ランドリー | 新 API `/laundry-machines`（一覧・`/start`・`/pickup`・`PATCH`）。タブを開いている間は 60 秒ごとに読み直す（`LaundryStore`） |
| 日記（イベント） | 新 API `/events`（一覧・`POST /events` で作成 → クリップを multipart で投稿・一覧・削除）。イベントはカレンダーと結び付けず、その都度作る。動画本体は `GET /events/:eventId/clips/:clipId/file` でダウンロードして `Clips/event-cache/` にキャッシュする |
| 日記（日常） | 新 API `/daily-clips`（1 人 1 日 3 本まで、みんなが見られる）。月のカレンダーは自分の一覧（`/mine`）と日ごとの本数（`/counts`）、日付を開くとその日のみんなの一覧。サムネイルは `Clips/daily-thumbs/`、動画は再生時に `Clips/daily-cache/` に取る（`DiaryStore`） |

---

## セットアップ

### 1. API の接続先を設定する

`CollegeApp/Infrastructure/Config/AppConfig.swift` の `defaultCollegeAPIBaseURL` を、`services/api` を
デプロイした URL（`https://college-app-api.<サブドメイン>.workers.dev`）に書き換える。

### 2. Google の OAuth クライアント（iOS 用）を作る（必須）

1. Google Cloud Console > API とサービス > 認証情報 >「OAuth クライアント ID を作成」
2. 種類は **iOS**、バンドル ID は `college.hlab.CollegeApp`
3. 発行されたクライアント ID を `AppConfig.googleClientID` と、`services/api/wrangler.jsonc` の `GOOGLE_CLIENT_IDS` に入れる
4. OAuth 同意画面は **「内部」**（hlab.college の組織内だけ）にしておく。Google 側でも組織外のアカウントを弾け、
   calendar.events スコープの審査も不要になる。また「外部・テスト中」のままだとトークンが 7 日で切れる
5. Google Calendar API を有効にする（プライベートカレンダーへの投稿に使う）

リダイレクト先は「クライアント ID を逆順にしたスキーム」（`com.googleusercontent.apps.xxxx:/oauth2redirect`）で、
`ASWebAuthenticationSession` が受け取るので Info.plist への URL スキーム登録は不要。

### 3. 新 API の接続先

`AppConfig.defaultCollegeAPIBaseURL` を、デプロイした Workers の URL に書き換える
（開発中は起動引数 `-CollegeAPIBaseURL http://<Mac の IP>:8787` でも差し替えられる）。

### 4. ビルド

```sh
open CollegeApp.xcodeproj
```

署名は自動（`CODE_SIGN_STYLE = Automatic` / `DEVELOPMENT_TEAM = YGG499QVBP`）。
別の Apple Developer アカウントでビルドする場合は、ターゲットの
Signing & Capabilities で Team を差し替える。

### 5. 実機で動かす

```sh
DEVICE=$(xcrun devicectl list devices | awk '/physical/ {print $(NF-2)}')
DD=/tmp/CollegeAppBuild

xcodebuild -project CollegeApp.xcodeproj -scheme CollegeApp \
  -destination "platform=iOS,id=$DEVICE" \
  -derivedDataPath "$DD" -allowProvisioningUpdates build

xcrun devicectl device install app --device "$DEVICE" \
  "$DD/Build/Products/Debug-iphoneos/CollegeApp.app"

xcrun devicectl device process launch --device "$DEVICE" --terminate-existing \
  college.hlab.CollegeApp
```

Xcode から実行する場合は、デバイスを選んで ⌘R でよい。

---

## モックモード（起動引数で有効にする）

既定では本番の API（`AppConfig.defaultCollegeAPIBaseURL`）に繋ぎ、Google ログインを求める。
起動引数 `-UseMockAPI YES` を渡すとモックモードになり、`Infrastructure/Mock/MockURLProtocol.swift` が `services/api` 宛ての通信を
すべて横取りし、`MockBackend.swift`（インメモリ）がダミーデータを返す。ログインも自動（`下北 太郎`として）。

- 初期データは `MockSeed.swift`（人物・会社名はすべて架空）。アプリを再起動すると初期状態に戻る
- ひまを表明すると、約 10 秒後に誰かから誘いが届いたことになる（30 秒ポーリングで通知される）
- 文通で手紙を送ると約 15 秒後に相手から返事が来る。ひま募集を立てると約 10 秒後に誰かが参加する
- 日記: モックのサーバー（`MockBackend+DailyClips.swift`・`MockBackend+Events.swift`）が過去 2 週間分のみんなの日常クリップと、
  イベント 2 つ（他の人のクリップ 3 本ずつ）を登録する。アプリはダウンロードの代わりにサンプル動画（横長）をその場で生成する
  （`Infrastructure/Mock/SampleClipGenerator.swift`）
- 最初に開くタブを指定: `-InitialTab calendar|hima|connect|laundry|diary`（旧 `directory` は交流タブを開く）
- タブ内のセグメントも指定できる: `-InitialSegment now|gather|free|directory|coffeeChat|likes|penPal|recommendations|wishes|daily|event`

```sh
xcrun simctl launch booted college.hlab.CollegeApp -InitialTab laundry
```

---

## 開発時にローカルの API を叩く

API のベース URL は起動引数で上書きできる。

Xcode のスキーム > Run > Arguments > **Arguments Passed On Launch** に追加:

```
-CollegeAPIBaseURL http://localhost:8787     # シミュレータ
-CollegeAPIBaseURL http://192.168.x.x:8787   # 実機（Mac の LAN IP）
```

ローカルの D1 には Google でログインできないので、Debug ビルドに限り、DB に入れたテスト用のセッションで入れる
（`sessions.token_hash` にトークンの SHA-256 を入れておく）:

```
-DebugSessionToken <token> -DebugResidentId <resident id>
```

コマンドラインから動かす場合:

```sh
# シミュレータ
xcrun simctl launch booted college.hlab.CollegeApp -CollegeAPIBaseURL http://localhost:8787

# 実機（Mac と同じ Wi-Fi につないでおく。wrangler dev は --ip 0.0.0.0 で起動する）
xcrun devicectl device process launch --device "$DEVICE" --terminate-existing \
  college.hlab.CollegeApp -CollegeAPIBaseURL http://192.168.x.x:8787
```

`http://` 通信は `NSAllowsLocalNetworking` でローカルネットワークにのみ許可している（本番の HTTPS には影響しない）。

---

## 画面構成

タブは Calendar・ひま・交流（図鑑を含む）・ランドリー・日記。Bathroom は Web 版と同じく未完成のため非搭載。

| タブ | Swift | 移植元 |
| --- | --- | --- |
| Calendar | `Presentation/Calendar/CalendarScreen.swift` | `Calendar.tsx` / `TabBar.tsx` / `Timeline.tsx` |
| ↑ 注目イベントのカルーセル | `Presentation/Calendar/FeaturedHeader.swift` | `Header.tsx` |
| ↑ イベントカード | `Presentation/Calendar/EventRow.swift` | `EventCard.tsx` |
| ↑ イベント追加 | `Presentation/Calendar/AddEventSheet.swift` + `InviteUserPickerView.swift` | `AddEventModal.tsx` / `InviteUserPicker.tsx` |
| ひま（いまひま） | `Presentation/Hima/HimaScreen.swift` | `HimaView.tsx` / `AvailabilityView.tsx` |
| ↑ 募集・空き時間 | `Presentation/Hima/HimaPlanViews.swift` | （新規） |
| 交流（図鑑・コヒチャ・気になる・文通・おすすめ店・誘って。横スクロールのチップで切り替え） | `Presentation/Connect/ConnectScreen.swift`（`ChipSegmentBar` は `Shared/SegmentBar.swift`） | （新規） |
| ↑ 図鑑（みんな。検索・タグ絞り込み） | `Presentation/Directory/DirectoryPeopleView.swift` + `ResidentDetailView.swift` | （新規） |
| ↑ おすすめ店・誘って | `Presentation/Directory/CommunityBoardViews.swift` | （新規） |
| ↑ 気になる・文通 | `Presentation/Connect/LikesView.swift` / `PenPalViews.swift` | （新規） |
| ランドリー（男女別の使用状況。自己申告式） | `Presentation/Laundry/LaundryScreen.swift` | `LaundryRoom.tsx` / `MachinePopup.tsx`（Web 版では非表示だった） |
| 日記（日常・イベント） | `Presentation/Diary/DiaryScreen.swift`（画面）・`CameraView.swift`（アプリ内カメラ）・`StoryPlayerView.swift`（ストーリー風プレーヤー）・`ClipCapture.swift`（サムネイル・音源の選択など）・`DiaryStyle.swift`（日記の色とボタン） | （新規。SetLog / BeReal 風） |
| Settings（日記タブの歯車から） | `Presentation/Settings/SettingsScreen.swift` | `SettingsView.tsx` / `ProfileView.tsx` |
| ↑ プロフィール編集（画像・名前・自己紹介・タグ。自分の個人ページ右上の「編集」からも開く） | `Presentation/Directory/MyDirectoryProfileView.swift` | （新規） |
| ↑ 各種情報 | `Presentation/Info/InfoScreen.swift` | `InfoView.tsx` |

---

## デザイン

見た目の決まりはリポジトリ直下の [`DESIGN.md`](../../DESIGN.md)（SNS 型。Instagram / Threads 風。Android と共通）。
**カレンダー画面だけは対象外**で、従来の `Theme`（`Presentation/Theme.swift`）のまま。

- ほかの画面は `Presentation/Shared/DesignSystem.swift` の色（`DS`）・文字（`DSFont`）・部品だけで組む:
  `AppTopBar`（左上のタイトル＋右のボタン）、`UnderlineTabs`（文字のタブ＋下線。旧 `SegmentBar` も中身はこれ）、
  `InlineTopBar`（push した画面）、`SheetHeader`、`Avatar` / `StoryAvatar`、`PostRow`、`PrimaryButton` / `SecondaryButton`、
  `SearchField`、`DSTextField`、`TagChip`、`EmptyState`、`LiveDot`（「いま」のしるし）、`ListRow`、`PhotoTile`
- OS 標準の大きなナビゲーションタイトルと `Form` は使わない（NavigationStack は push のために残し、バーは隠す）
- タブバーは文字色（選ぶと塗りつぶし）、バッジだけクリムゾン（`RootView.styleTabBar()`）
- ランドリーの見取り図は旧 Web 版の配置のまま（上部バーとタブだけ共通）

## ディレクトリ（DDD）

ドメイン駆動設計に基づき、ドメイン / アプリケーション / インフラ / プレゼンテーションの
4 層 + 層をまたぐ共有ユーティリティ (`Shared/`) で構成している。

```
CollegeApp/
├─ App/
│  └─ CollegeAppApp.swift          @main（コンポジションルート）
├─ Domain/                          フレームワークに依存しないエンティティ
│  ├─ CalendarEvent.swift
│  ├─ Profile.swift
│  ├─ Availability.swift
│  ├─ Resident.swift                 図鑑の居住者・属性カテゴリ・属性タグ
│  ├─ CoffeeChatRequest.swift
│  ├─ Social.swift                   交流機能のモデル
│  ├─ Laundry.swift                  ランドリーの機械（状態・残り時間）
│  └─ AuthSession.swift             ログイン状態 / ユーザー / AuthError
├─ Application/                     ユースケース（ドメイン層のオーケストレーション）
│  ├─ AuthStore.swift                useAuth 相当（ログイン・セッション管理）
│  ├─ EventsStore.swift              useEvents 相当
│  ├─ AddEventStore.swift            useAddEvent + 招待ピッカー
│  ├─ AvailabilityStore.swift        useAvailability 相当
│  ├─ FavoritesStore.swift           useFavorites + MY EVENT
│  ├─ DirectoryStore.swift           図鑑（一覧・絞り込み・マッチング・自分のタグ）
│  ├─ CoffeeChatStore.swift          コーヒーチャット申請
│  ├─ ClipStores.swift               日記（日常 DiaryStore / イベント EventClipsStore）
│  ├─ SocialStores.swift             おすすめの店・気になる・誘って・空き時間/ひま募集・匿名文通
│  └─ LaundryStore.swift             ランドリーの使用状況（開始・取り出した・状態・コメント）
├─ Infrastructure/                  外部連携・永続化の実装
│  ├─ Config/AppConfig.swift         接続先・許可ドメイン・OAuth スコープ
│  ├─ Auth/GoogleAuth.swift          Google への直接ログイン（PKCE + ASWebAuthenticationSession）
│  ├─ Network/CollegeAPI.swift       services/api（Hono）のクライアント
│  │                                 （+Social.swift に交流機能、+Calendar.swift にひま・招待・カレンダー、+Laundry.swift にランドリー）
│  ├─ Mock/                          モックモード（MockURLProtocol / MockBackend / MockSeed / SampleClipGenerator）
│  ├─ Media/                         2 秒クリップの保存・切り出し・思い出ビデオ合成（AVFoundation）、
│  │                                 アプリ内カメラ（CameraController。AVCaptureSession + CoreMotion）
│  ├─ Persistence/KeychainStore.swift
│  ├─ Notifications/                 LocalNotifier（ローカル通知）・PushRegistrar（APNs 登録・AppDelegate）・
│  │                                 FavoriteReminders（お気に入りの通知の予約）・LaundryReminders（ランドリーの終了通知）
│  └─ StaticData/                    collegeInfo・mailingLists（固定データ）
├─ Presentation/                    画面（SwiftUI View）
│  ├─ Root/RootView.swift
│  ├─ Calendar/ / Hima/ / Connect/ / Directory/ / Laundry/ / Diary/ / Info/ / Login/ / Settings/ / Shared/
│  └─ Theme.swift                    globals.css のカラートークン
└─ Shared/
   └─ DateFormatting.swift          ISODate / DateUtil / EmailValidator 等の汎用ユーティリティ
```

`CollegeApp/` は Xcode 16 以降の **synchronized folder** として参照しているので、
上記のように自由にフォルダを分けても `project.pbxproj` を編集する必要はない
（ファイルの実体がどこにあっても、同一ターゲット内なら `import` なしで参照できる）。

---

## 日記（SetLog 風）

- **撮影はアプリ内カメラ**（`Presentation/Diary/CameraView.swift` + `Infrastructure/Media/CameraController.swift`）。標準のカメラアプリ（UIImagePicker）は使わない。
  - 黒い全画面に 16:9 の枠。大きな撮影ボタンを押すと 2 秒だけ録画して自動で止まり、ボタンの輪がクリムゾンで一周する
  - アプリは縦固定なので、端末の向きは CoreMotion の重力から取る（画面の回転ロック中でも分かる）。横に持てば録画の接続を回して横長で撮り、
    縦のままなら縦で撮って `ClipProcessing.trimToClip` が中央を 16:9 に切り抜く（枠の外を暗くして、残る範囲を見せる）。録画中は向きを固定する
  - 前後カメラの切り替え・ライト（トーチ）・ライブラリから選ぶ（左下）
  - 撮り終えたら 2 秒に切り出したものを繰り返し再生し、「撮り直す / 使う」。使うと切り出し済みのファイルをそのまま投稿する
    （`DiaryStore.add(source:date:alreadyTrimmed:)` / `EventClipsStore.add(source:to:alreadyTrimmed:)`。もう一度書き出さない）
  - カメラ・マイクが許可されていなければ、設定アプリを開くボタンを出す（マイクだけ断られたら音なしで撮る）
- **見るのはストーリー風のプレーヤー**（`StoryPlayerView`）。上に進み具合の細い棒、右タップで次・左で前、下にスワイプで閉じる。終わると自動で次へ。
  自分のクリップはここから削除できる
- 日常: 今日のいちばん新しい自分のクリップを大きく出し、「2秒を撮る」「みんなの今日」。月のカレンダーは正方形のマスに自分のサムネイル、右下にみんなの本数。
  日を押すとその日のみんなのクリップをストーリーで流す（撮れる日なら「この日に撮る」も出る。1 本も無い日はそのままカメラを開く）。
  **「この月を再生」**で、表示中の月の自分のクリップを日付順に続けて流す（書き出しはしない）。思い出ビデオの書き出し・共有は今まで通り
- イベント: 一覧は日付のブロック付きの行。中に入ると「2秒を撮る」（1080p）、みんなのクリップの格子（押すとそこからストーリーで流す）、思い出ビデオ
- 見た目は `DESIGN.md` に従い、日記の中だけで使う色とボタンは `DiaryStyle.swift` にまとめてある（共通の部品に揃えたら置き換えてよい）

## Web 版との差分（意図的なもの）

- **Realtime を使わない**。新着の誘いは 30 秒ポーリングで検知する。
- **通知**は Service Worker ではなく、プッシュ通知（APNs。`PushRegistrar`）とローカル通知。許可はログイン後に求める。
  - プッシュ通知: コヒチャの申請・承諾、文通の手紙、気になるのマッチ、ひま募集への参加（新 API が送る）。開くとそのタブへ
  - ローカル通知: お気に入りしたイベントの 24 時間前・1 時間前（終日の予定は前日 20 時・当日 8 時。`FavoriteReminders`）、
    ひまの誘い（アプリ起動中のポーリング）、ランドリーの終了（自分が開始した機械の終了予定時刻。`LaundryReminders`。開くとランドリーのタブへ）
  - Xcode から入れた開発版は APNs の sandbox、TestFlight / App Store 版は production としてトークンを登録する
- **ランドリー**は Web 版ではリリース時非表示だったものを、新 API（D1 の `laundry_machines`）で載せた。自己申告式で、
  「開始」で洗濯機 60 分・乾燥機 90 分の使用中になる。誰が使っているかはサーバーが返さない（自分かどうかだけ）。
  画面は Web 版の `LaundryRoom.tsx` と同じく、実際のランドリーの並び（左の壁に洗濯機 S1〜S5 と乾燥機 1〜4 が互い違い、
  通路、右の壁に洗濯機 A1〜A4 と S6〜S9、手前に入口）の見取り図で、男子 / 女子を切り替える。機械を押したときのシートも
  `MachinePopup.tsx` と同じ流れ（メニュー → コメント / ステータス変更。完了した機械は「取り出しましたか？」から）。
- お気に入りは `localStorage` ではなく `UserDefaults`、セッション・Google のトークンはキーチェーンに保存。
- **アプリ全体がログイン必須**。未ログインならログイン画面だけを出す（一度ログインすればログアウトするまで出ない）。

## 未対応

- ひまの誘いはプッシュ通知にしていない（アプリ起動中のポーリングによるローカル通知のみ）。
- App Store 用アイコンは Web 版の 192×192 を 1024×1024 に拡大したもの。
  提出前に 1024×1024 の原寸画像に差し替えること。

## 今後追加予定（カレッジ生図鑑・思い出ビデオ）

`services/api`（Cloudflare Workers + D1 + R2）側で設計済みの新機能を iOS 側にも実装する。
詳細な API 設計は [`services/api/README.md`](../../services/api/README.md) を参照。

- ~~カレッジ生図鑑（居住者一覧・プロフィール・属性タグによる検索）~~ → UI実装済み（モックデータで動作）
- ~~コーヒーチャット申請（1on1 のお誘い）~~ → UI実装済み（モックデータで動作）
- ~~顔写真~~ → プロフィール画像として実装済み（写真ライブラリから選び、`Infrastructure/Media/AvatarImage.swift` で中央を正方形 512px の JPEG にして `PUT /residents/me/avatar`。モックは data: URL で持つ）
- 紙の図鑑のスキャン画像・関連写真の投稿
- ~~イベントごとの短尺動画クリップの投稿~~ → 日記タブに実装済み（日常用の毎日 2 秒と分けている）。
  動画は横長（16:9）に固定し、日常もイベントも新 API に上げてみんなで見る
- **思い出ビデオの生成は iOS 側の責務**（`Infrastructure/Media/MemoryVideoComposer.swift` で実装済み）: `AVMutableComposition` + `AVAssetExportSession` で
  クリップを連結し、居住者がアップロードした MP3 を `AVMutableAudioMix` でミックスして
  オンデバイスで書き出す（サーバー側では合成処理を行わない）。Web 版は完成した動画の再生のみ対応。
