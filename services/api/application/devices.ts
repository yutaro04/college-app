import { PUSH_ENVIRONMENTS, type DeviceTokenRepository, type PushEnvironment } from '../domain/notification'
import { UseCaseError } from './errors'

// APNs のデバイストークンは 16 進数の文字列（いまは 64 文字。将来伸びうるので幅を持たせる）
const TOKEN_RE = /^[0-9a-f]{32,200}$/

// POST /devices — {token, environment}。起動のたびに呼ばれる（変わっていなければ書き込まない）
export async function registerDevice(
  repo: DeviceTokenRepository,
  residentId: string,
  body: Record<string, unknown>,
  now = new Date()
): Promise<void> {
  const token = typeof body.token === 'string' ? body.token.toLowerCase() : ''
  if (!TOKEN_RE.test(token)) throw new UseCaseError(400, 'token が不正です')
  const environment = PUSH_ENVIRONMENTS.find((e) => e === body.environment)
  if (!environment) throw new UseCaseError(400, 'environment は sandbox か production です')
  await repo.save({ token, residentId, environment: environment as PushEnvironment }, now.toISOString())
}

// DELETE /devices/:token — ログアウト時。本人のトークンだけ消す
export async function unregisterDevice(repo: DeviceTokenRepository, residentId: string, token: string): Promise<void> {
  await repo.deleteOwn(token.toLowerCase(), residentId)
}
