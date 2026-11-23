import type { DeviceTokenRepository, Notifier, PushMessage, PushSender } from '../../domain/notification'

// 本人のすべての端末へ送る。送信はレスポンスを返した後に行う（waitUntil）ので、API の応答は遅くならない
export class PushNotifier implements Notifier {
  constructor(
    private readonly tokens: DeviceTokenRepository,
    private readonly sender: PushSender,
    private readonly waitUntil: (promise: Promise<unknown>) => void
  ) {}

  notify(residentId: string, message: PushMessage): void {
    this.waitUntil(this.deliver(residentId, message).catch((e) => console.error('push failed', e)))
  }

  private async deliver(residentId: string, message: PushMessage): Promise<void> {
    for (const token of await this.tokens.listByResident(residentId)) {
      if ((await this.sender.send(token, message)) === 'invalid') await this.tokens.delete(token.token)
    }
  }
}
