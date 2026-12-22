import { PUSH_ENVIRONMENTS, type DeviceTokenRepository, type PushEnvironment } from '../domain/notification'
import { UseCaseError } from './errors'

// APNs のデバイストークンは 16 進数の文字列（いまは 64 文字。将来伸びうるので幅を持たせる）
const APNS_TOKEN_RE = /^[0-9a-f]{32,200}$/
// FCM の登録トークンは英数字と : - _ の文字列（いまは 150 文字ほど）。大文字小文字を区別するのでそのまま保存する
const FCM_TOKEN_RE = /^[A-Za-z0-9:_-]{32,4096}$/

// APNs のトークン（16 進数）だけ小文字にそろえる。FCM のトークンは大文字小文字を区別するので変えない
function normalizeToken(token: string): string {
  return /^[0-9A-Fa-f]+$/.test(token) ? token.toLowerCase() : token
}

// POST /devices — {token, environment}。起動のたびに呼ばれる（変わっていなければ書き込まない）
export async function registerDevice(
  repo: DeviceTokenRepository,
  residentId: string,
  body: Record<string, unknown>,
  now = new Date()
): Promise<void> {
  const environment = PUSH_ENVIRONMENTS.find((e) => e === body.environment)
  if (!environment) throw new UseCaseError(400, 'environment は sandbox・production・fcm のどれかです')
  const raw = typeof body.token === 'string' ? body.token : ''
  const token = environment === 'fcm' ? raw : raw.toLowerCase()
  if (!(environment === 'fcm' ? FCM_TOKEN_RE : APNS_TOKEN_RE).test(token)) throw new UseCaseError(400, 'token が不正です')
  await repo.save({ token, residentId, environment: environment as PushEnvironment }, now.toISOString())
}

// DELETE /devices/:token — ログアウト時。本人のトークンだけ消す
export async function unregisterDevice(repo: DeviceTokenRepository, residentId: string, token: string): Promise<void> {
  await repo.deleteOwn(normalizeToken(token), residentId)
}
