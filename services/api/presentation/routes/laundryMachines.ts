import { Hono } from 'hono'
import type { AppEnv } from '../env'
import { requireAuth } from '../middleware/auth'
import { D1LaundryRepository } from '../../infrastructure/db/laundryRepository'
import { listLaundryMachines, pickUpLaundry, startLaundryMachine, updateLaundryMachine } from '../../application/laundry'
import { UseCaseError } from '../../application/errors'

// ランドリーの使用状況（自己申告式）。すべて要ログイン
export const laundryMachinesRoute = new Hono<AppEnv>()
laundryMachinesRoute.use('*', requireAuth)

laundryMachinesRoute.onError((e, c) => {
  if (e instanceof UseCaseError) return c.json({ error: e.message }, e.status)
  throw e
})

// GET /laundry-machines — 男女両方の全台（room → 並び順）
laundryMachinesRoute.get('/', async (c) => {
  const machines = await listLaundryMachines(new D1LaundryRepository(c.env.DB), c.get('auth').residentId)
  return c.json({ machines })
})

// POST /laundry-machines/:id/start — 使い始める（空きのときだけ。洗濯機 60 分・乾燥機 90 分）
laundryMachinesRoute.post('/:id/start', async (c) => {
  const machine = await startLaundryMachine(new D1LaundryRepository(c.env.DB), c.get('auth').residentId, c.req.param('id'))
  return c.json({ machine })
})

// POST /laundry-machines/:id/pickup — 取り出した（使用中・完了 → 空き）
laundryMachinesRoute.post('/:id/pickup', async (c) => {
  const machine = await pickUpLaundry(new D1LaundryRepository(c.env.DB), c.get('auth').residentId, c.req.param('id'))
  return c.json({ machine })
})

// PATCH /laundry-machines/:id — {status?: available|error|outOfOrder, comment?: string|null}
laundryMachinesRoute.patch('/:id', async (c) => {
  const body = (await c.req.json().catch(() => ({}))) as Record<string, unknown>
  const machine = await updateLaundryMachine(
    new D1LaundryRepository(c.env.DB),
    c.get('auth').residentId,
    c.req.param('id'),
    body
  )
  return c.json({ machine })
})
