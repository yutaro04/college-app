import type { DeviceToken, PushMessage, PushResult, PushSender } from '../../domain/notification'

// Apple Push Notification service（APNs）へトークン認証（.p8 の鍵で署名した JWT）で送る。
// https://developer.apple.com/documentation/usernotifications/sending-notification-requests-to-apns

export interface ApnsConfig {
  keyId: string
  teamId: string
  /** .p8 ファイルの中身（-----BEGIN PRIVATE KEY----- から） */
  privateKey: string
  /** アプリのバンドル ID */
  topic: string
  /** 開発時に偽の APNs へ向けるとき用。未指定なら Apple のサーバー */
  host?: string
}

const HOSTS = {
  production: 'https://api.push.apple.com',
  sandbox: 'https://api.sandbox.push.apple.com',
}

// APNs の JWT は 20〜60 分ごとに作り直す決まり（頻繁に作り直すと拒否される）。isolate の中で使い回す
const JWT_TTL_MS = 50 * 60 * 1000
let cachedJwt: { keyId: string; value: string; issuedAt: number } | null = null

export class ApnsSender implements PushSender {
  constructor(private readonly config: ApnsConfig) {}

  async send(token: DeviceToken, message: PushMessage): Promise<PushResult> {
    // FCM の宛先は PlatformPushSender が FcmSender に回すので、ここには来ない
    if (token.environment === 'fcm') return 'error'
    const host = this.config.host ?? HOSTS[token.environment]
    const res = await fetch(`${host}/3/device/${token.token}`, {
      method: 'POST',
      headers: {
        authorization: `bearer ${await this.jwt()}`,
        'apns-topic': this.config.topic,
        'apns-push-type': 'alert',
        'apns-priority': '10',
        'content-type': 'application/json',
      },
      body: JSON.stringify({
        aps: { alert: { title: message.title, body: message.body }, sound: 'default' },
        screen: message.screen,
      }),
    })
    if (res.ok) return 'ok'
    const reason = ((await res.json().catch(() => ({}))) as { reason?: string }).reason
    if (res.status === 410 || reason === 'BadDeviceToken' || reason === 'DeviceTokenNotForTopic') return 'invalid'
    console.error('APNs error', res.status, reason)
    return 'error'
  }

  private async jwt(): Promise<string> {
    const now = Date.now()
    if (cachedJwt && cachedJwt.keyId === this.config.keyId && now - cachedJwt.issuedAt < JWT_TTL_MS) {
      return cachedJwt.value
    }
    const header = base64url(JSON.stringify({ alg: 'ES256', kid: this.config.keyId }))
    const claims = base64url(JSON.stringify({ iss: this.config.teamId, iat: Math.floor(now / 1000) }))
    const key = await crypto.subtle.importKey(
      'pkcs8',
      pemToDer(this.config.privateKey),
      { name: 'ECDSA', namedCurve: 'P-256' },
      false,
      ['sign']
    )
    // WebCrypto の ECDSA 署名は r || s（JWS の ES256 と同じ形）で返る
    const signature = await crypto.subtle.sign(
      { name: 'ECDSA', hash: 'SHA-256' },
      key,
      new TextEncoder().encode(`${header}.${claims}`)
    )
    const value = `${header}.${claims}.${base64url(new Uint8Array(signature))}`
    cachedJwt = { keyId: this.config.keyId, value, issuedAt: now }
    return value
  }
}

function pemToDer(pem: string): ArrayBuffer {
  // wrangler secret に貼るときに改行が \n の文字になっていても読めるようにする
  const body = pem.replace(/\\n/g, '\n').replace(/-----[^-]+-----/g, '').replace(/\s+/g, '')
  return Uint8Array.from(atob(body), (ch) => ch.charCodeAt(0)).buffer
}

function base64url(input: string | Uint8Array): string {
  const bytes = typeof input === 'string' ? new TextEncoder().encode(input) : input
  let binary = ''
  for (const b of bytes) binary += String.fromCharCode(b)
  return btoa(binary).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '')
}
