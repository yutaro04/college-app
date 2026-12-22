import { Hono } from 'hono'
import type { AppEnv } from '../env'
import { requireAuth } from '../middleware/auth'
import { UseCaseError } from '../../application/errors'
import { registerDevice, unregisterDevice } from '../../application/devices'
import { D1DeviceTokenRepository } from '../../infrastructure/db/deviceTokenRepository'

// プッシュ通知の宛先（iOS は APNs のデバイストークン、Android は FCM の登録トークン）。要ログイン
export const devicesRoute = new Hono<AppEnv>()
devicesRoute.use('*', requireAuth)

devicesRoute.onError((e, c) => {
  if (e instanceof UseCaseError) return c.json({ error: e.message }, e.status)
  throw e
})

// POST /devices — {token, environment: "sandbox" | "production" | "fcm"} を登録
devicesRoute.post('/', async (c) => {
  const body = (await c.req.json().catch(() => ({}))) as Record<string, unknown>
  await registerDevice(new D1DeviceTokenRepository(c.env.DB), c.get('auth').residentId, body)
  return c.body(null, 204)
})

// DELETE /devices/:token — ログアウト時に、この端末へ通知が届かないようにする
devicesRoute.delete('/:token', async (c) => {
  await unregisterDevice(new D1DeviceTokenRepository(c.env.DB), c.get('auth').residentId, c.req.param('token'))
  return c.body(null, 204)
})
