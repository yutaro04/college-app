import type { AuthContext } from '../domain/auth'

export interface Env {
  DB: D1Database
  MEDIA: R2Bucket
  // ログインを許可するメールドメイン（wrangler.jsonc の vars）
  ALLOWED_EMAIL_DOMAIN: string
  // Google OAuth クライアント ID（カンマ区切りで複数可）。access token の aud がこのどれかでなければ拒否する
  GOOGLE_CLIENT_IDS: string
  // 共有カレンダーの読み書きを任せる GAS の Web アプリ（`wrangler secret put` で設定する。GAS 側は services/gas）
  GAS_WEBAPP_URL?: string
  GAS_POST_SECRET?: string
  // プッシュ通知（APNs）。チーム ID とバンドル ID は wrangler.jsonc の vars、鍵は `wrangler secret put` で設定する。
  // 鍵が未設定なら通知は送らない
  APNS_TEAM_ID: string
  APNS_TOPIC: string
  APNS_KEY_ID?: string
  APNS_PRIVATE_KEY?: string
  // 開発時に偽の APNs へ向けるとき用（.dev.vars）。本番では設定しない
  APNS_HOST?: string
  // Android のプッシュ通知（FCM）。Firebase のサービスアカウントの JSON 鍵をそのまま `wrangler secret put` で設定する。
  // 未設定なら Android には通知を送らない
  FCM_SERVICE_ACCOUNT?: string
}

export type AppEnv = { Bindings: Env; Variables: { auth: AuthContext } }
