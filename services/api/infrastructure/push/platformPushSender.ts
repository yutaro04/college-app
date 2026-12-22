import type { DeviceToken, PushMessage, PushResult, PushSender } from '../../domain/notification'

// 宛先の environment で送り先を選ぶ（sandbox / production は APNs、fcm は FCM）。
// 片方の鍵しか設定されていなければ、もう片方の端末には送らない（トークンは消さない）
export class PlatformPushSender implements PushSender {
  constructor(
    private readonly apns: PushSender | null,
    private readonly fcm: PushSender | null
  ) {}

  async send(token: DeviceToken, message: PushMessage): Promise<PushResult> {
    const sender = token.environment === 'fcm' ? this.fcm : this.apns
    if (!sender) return 'error'
    return sender.send(token, message)
  }
}
