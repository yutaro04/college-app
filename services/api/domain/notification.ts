// プッシュ通知。送るきっかけ（コヒチャの申請など）はユースケースが決め、届け方（iOS は APNs、Android は FCM）は infrastructure に任せる

/** 通知を開いたときにアプリが出す画面 */
export type NotificationScreen = 'coffeeChat' | 'penPal' | 'likes' | 'himaGathering'

export interface PushMessage {
  title: string
  body: string
  screen: NotificationScreen
}

/** 通知を送る。送信の失敗で本来の処理（申請など）を失敗させないよう、結果は返さない */
export interface Notifier {
  notify(residentId: string, message: PushMessage): void
}

/** sandbox / production: iOS（APNs の送り先）。fcm: Android（Firebase Cloud Messaging の登録トークン） */
export type PushEnvironment = 'sandbox' | 'production' | 'fcm'
export const PUSH_ENVIRONMENTS: PushEnvironment[] = ['sandbox', 'production', 'fcm']

export interface DeviceToken {
  token: string
  residentId: string
  environment: PushEnvironment
}

export interface DeviceTokenRepository {
  /** 登録（同じトークンは持ち主・送り先を上書き）。中身が変わらなければ書き込まない */
  save(token: DeviceToken, now: string): Promise<void>
  listByResident(residentId: string): Promise<DeviceToken[]>
  /** 本人のトークンだけ消す（ログアウト時） */
  deleteOwn(token: string, residentId: string): Promise<void>
  /** APNs / FCM が使えないと返したトークンを消す */
  delete(token: string): Promise<void>
}

/** ok: 届けた / invalid: トークンがもう使えない（消してよい） / error: 一時的な失敗など */
export type PushResult = 'ok' | 'invalid' | 'error'

export interface PushSender {
  send(token: DeviceToken, message: PushMessage): Promise<PushResult>
}

/** 通知を送らない（APNs・FCM の鍵がどちらも未設定のときやテスト用） */
export const noopNotifier: Notifier = { notify() {} }
