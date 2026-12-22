import type { DeviceToken, PushMessage, PushResult, PushSender } from '../../domain/notification'

// Firebase Cloud Messaging（HTTP v1 API）で Android に送る。
// https://firebase.google.com/docs/cloud-messaging/send-message
// 認証はサービスアカウントの鍵で署名した JWT を OAuth のアクセストークンに換えて使う（外部ライブラリは使わない）

export interface FcmServiceAccount {
  project_id: string
  client_email: string
  /** -----BEGIN PRIVATE KEY----- から始まる PKCS#8 の RSA 鍵 */
  private_key: string
}

const TOKEN_URL = 'https://oauth2.googleapis.com/token'
const SCOPE = 'https://www.googleapis.com/auth/firebase.messaging'

// アクセストークンは 1 時間有効。isolate の中で 50 分まで使い回す
const ACCESS_TOKEN_TTL_MS = 50 * 60 * 1000
let cachedAccessToken: { clientEmail: string; value: string; issuedAt: number } | null = null

export class FcmSender implements PushSender {
  constructor(private readonly account: FcmServiceAccount) {}

  static fromJson(json: string): FcmSender {
    const account = JSON.parse(json) as FcmServiceAccount
    if (!account.project_id || !account.client_email || !account.private_key) {
      throw new Error('FCM_SERVICE_ACCOUNT にサービスアカウントの JSON 鍵を設定してください')
    }
    return new FcmSender(account)
  }

  async send(token: DeviceToken, message: PushMessage): Promise<PushResult> {
    const res = await fetch(`https://fcm.googleapis.com/v1/projects/${this.account.project_id}/messages:send`, {
      method: 'POST',
      headers: {
        authorization: `Bearer ${await this.accessToken()}`,
        'content-type': 'application/json',
      },
      body: JSON.stringify({
        message: {
          token: token.token,
          notification: { title: message.title, body: message.body },
          // 通知を開いたときにアプリが出す画面（アプリが intent の extra "screen" として受け取る）
          data: { screen: message.screen },
          android: { priority: 'high', notification: { channel_id: 'default' } },
        },
      }),
    })
    if (res.ok) return 'ok'
    const body = (await res.json().catch(() => ({}))) as {
      error?: { status?: string; details?: { errorCode?: string }[] }
    }
    const status = body.error?.status
    const errorCode = body.error?.details?.find((d) => d.errorCode)?.errorCode
    // アプリが消された・トークンが古いなど。もう届かないので消してよい
    if (res.status === 404 || errorCode === 'UNREGISTERED' || status === 'NOT_FOUND') return 'invalid'
    if (res.status === 400 && errorCode === 'INVALID_ARGUMENT') return 'invalid'
    console.error('FCM error', res.status, status, errorCode)
    return 'error'
  }

  private async accessToken(): Promise<string> {
    const now = Date.now()
    if (
      cachedAccessToken &&
      cachedAccessToken.clientEmail === this.account.client_email &&
      now - cachedAccessToken.issuedAt < ACCESS_TOKEN_TTL_MS
    ) {
      return cachedAccessToken.value
    }
    const iat = Math.floor(now / 1000)
    const header = base64url(JSON.stringify({ alg: 'RS256', typ: 'JWT' }))
    const claims = base64url(
      JSON.stringify({ iss: this.account.client_email, scope: SCOPE, aud: TOKEN_URL, iat, exp: iat + 3600 })
    )
    const key = await crypto.subtle.importKey(
      'pkcs8',
      pemToDer(this.account.private_key),
      { name: 'RSASSA-PKCS1-v1_5', hash: 'SHA-256' },
      false,
      ['sign']
    )
    const signature = await crypto.subtle.sign('RSASSA-PKCS1-v1_5', key, new TextEncoder().encode(`${header}.${claims}`))
    const assertion = `${header}.${claims}.${base64url(new Uint8Array(signature))}`

    const res = await fetch(TOKEN_URL, {
      method: 'POST',
      headers: { 'content-type': 'application/x-www-form-urlencoded' },
      body: new URLSearchParams({ grant_type: 'urn:ietf:params:oauth:grant-type:jwt-bearer', assertion }),
    })
    if (!res.ok) throw new Error(`FCM のアクセストークンを取得できませんでした (${res.status})`)
    const { access_token } = (await res.json()) as { access_token: string }
    cachedAccessToken = { clientEmail: this.account.client_email, value: access_token, issuedAt: now }
    return access_token
  }
}

function pemToDer(pem: string): ArrayBuffer {
  // JSON から読んだ鍵は改行が \n になっている。どちらでも読めるようにする
  const body = pem.replace(/\\n/g, '\n').replace(/-----[^-]+-----/g, '').replace(/\s+/g, '')
  return Uint8Array.from(atob(body), (ch) => ch.charCodeAt(0)).buffer
}

function base64url(input: string | Uint8Array): string {
  const bytes = typeof input === 'string' ? new TextEncoder().encode(input) : input
  let binary = ''
  for (const b of bytes) binary += String.fromCharCode(b)
  return btoa(binary).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '')
}
