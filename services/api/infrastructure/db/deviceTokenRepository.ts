import type { DeviceToken, DeviceTokenRepository, PushEnvironment } from '../../domain/notification'

export class D1DeviceTokenRepository implements DeviceTokenRepository {
  constructor(private readonly db: D1Database) {}

  async save(token: DeviceToken, now: string): Promise<void> {
    // アプリは起動のたびに登録するので、持ち主・送り先が変わったときだけ書く（D1 の書き込み行数を増やさない）
    await this.db
      .prepare(
        `INSERT INTO device_tokens (token, resident_id, environment, updated_at) VALUES (?, ?, ?, ?)
         ON CONFLICT (token) DO UPDATE SET
           resident_id = excluded.resident_id, environment = excluded.environment, updated_at = excluded.updated_at
         WHERE device_tokens.resident_id != excluded.resident_id OR device_tokens.environment != excluded.environment`
      )
      .bind(token.token, token.residentId, token.environment, now)
      .run()
  }

  async listByResident(residentId: string): Promise<DeviceToken[]> {
    const { results } = await this.db
      .prepare('SELECT token, resident_id, environment FROM device_tokens WHERE resident_id = ?')
      .bind(residentId)
      .all<{ token: string; resident_id: string; environment: PushEnvironment }>()
    return results.map((r) => ({ token: r.token, residentId: r.resident_id, environment: r.environment }))
  }

  async deleteOwn(token: string, residentId: string): Promise<void> {
    await this.db.prepare('DELETE FROM device_tokens WHERE token = ? AND resident_id = ?').bind(token, residentId).run()
  }

  async delete(token: string): Promise<void> {
    await this.db.prepare('DELETE FROM device_tokens WHERE token = ?').bind(token).run()
  }
}
