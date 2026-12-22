import type { Context } from 'hono'
import type { AppEnv } from './env'
import { noopNotifier, type Notifier } from '../domain/notification'
import { D1DeviceTokenRepository } from '../infrastructure/db/deviceTokenRepository'
import { ApnsSender } from '../infrastructure/push/apnsSender'
import { FcmSender } from '../infrastructure/push/fcmSender'
import { PlatformPushSender } from '../infrastructure/push/platformPushSender'
import { PushNotifier } from '../infrastructure/push/pushNotifier'

// iOS は APNs の鍵（APNS_KEY_ID / APNS_PRIVATE_KEY）、Android は FCM のサービスアカウント（FCM_SERVICE_ACCOUNT）で送る。
// どちらも未設定なら通知は送らない（ほかの処理はそのまま動く）
export function notifierFor(c: Context<AppEnv>): Notifier {
  const env = c.env
  const apns =
    env.APNS_KEY_ID && env.APNS_PRIVATE_KEY
      ? new ApnsSender({
          keyId: env.APNS_KEY_ID,
          teamId: env.APNS_TEAM_ID,
          privateKey: env.APNS_PRIVATE_KEY,
          topic: env.APNS_TOPIC,
          host: env.APNS_HOST || undefined,
        })
      : null
  let fcm: FcmSender | null = null
  if (env.FCM_SERVICE_ACCOUNT) {
    try {
      fcm = FcmSender.fromJson(env.FCM_SERVICE_ACCOUNT)
    } catch (e) {
      console.error('FCM_SERVICE_ACCOUNT is invalid', e)
    }
  }
  if (!apns && !fcm) return noopNotifier
  return new PushNotifier(
    new D1DeviceTokenRepository(env.DB),
    new PlatformPushSender(apns, fcm),
    (promise) => c.executionCtx.waitUntil(promise)
  )
}
