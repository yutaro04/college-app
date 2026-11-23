import type { Context } from 'hono'
import type { AppEnv } from './env'
import { noopNotifier, type Notifier } from '../domain/notification'
import { D1DeviceTokenRepository } from '../infrastructure/db/deviceTokenRepository'
import { ApnsSender } from '../infrastructure/push/apnsSender'
import { PushNotifier } from '../infrastructure/push/pushNotifier'

// APNs の鍵（APNS_KEY_ID / APNS_PRIVATE_KEY）が未設定なら通知は送らない（ほかの処理はそのまま動く）
export function notifierFor(c: Context<AppEnv>): Notifier {
  const env = c.env
  if (!env.APNS_KEY_ID || !env.APNS_PRIVATE_KEY) return noopNotifier
  return new PushNotifier(
    new D1DeviceTokenRepository(env.DB),
    new ApnsSender({
      keyId: env.APNS_KEY_ID,
      teamId: env.APNS_TEAM_ID,
      privateKey: env.APNS_PRIVATE_KEY,
      topic: env.APNS_TOPIC,
      host: env.APNS_HOST || undefined,
    }),
    (promise) => c.executionCtx.waitUntil(promise)
  )
}
