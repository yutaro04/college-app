import {
  LAUNDRY_COMMENT_MAX,
  durationMinutes,
  presentMachine,
  type LaundryMachine,
  type LaundryMachineRecord,
  type LaundryMachineUpdate,
  type LaundryRepository,
} from '../domain/laundry'
import { UseCaseError } from './errors'

export async function listLaundryMachines(repo: LaundryRepository, viewerId: string, now = new Date()): Promise<LaundryMachine[]> {
  return (await repo.list()).map((m) => presentMachine(m, viewerId, now))
}

async function load(repo: LaundryRepository, id: string): Promise<LaundryMachineRecord> {
  const machine = await repo.find(id)
  if (!machine) throw new UseCaseError(404, 'その機械は見つかりません')
  return machine
}

async function save(
  repo: LaundryRepository,
  machine: LaundryMachineRecord,
  next: LaundryMachineUpdate,
  viewerId: string,
  now: Date
): Promise<LaundryMachine> {
  const saved = await repo.update(machine.id, machine.updatedAt, next, now.toISOString())
  if (!saved) throw new UseCaseError(409, 'ほかの人が先に操作しました。もう一度読み込んでください')
  return presentMachine(saved, viewerId, now)
}

// 「開始」。空いている機械だけ。終了予定は洗濯機 60 分・乾燥機 90 分後
export async function startLaundryMachine(
  repo: LaundryRepository,
  viewerId: string,
  id: string,
  now = new Date()
): Promise<LaundryMachine> {
  const machine = await load(repo, id)
  if (machine.status !== 'available') throw new UseCaseError(409, 'この機械はいま使えません')
  const finishedAt = new Date(now.getTime() + durationMinutes(machine.kind) * 60_000).toISOString()
  return save(repo, machine, { status: 'active', finishedAt, comment: machine.comment, startedBy: viewerId }, viewerId, now)
}

// 「取り出した」。使用中・完了の機械を空きに戻す（本人以外も押せる。コメントも消す）
export async function pickUpLaundry(
  repo: LaundryRepository,
  viewerId: string,
  id: string,
  now = new Date()
): Promise<LaundryMachine> {
  const machine = await load(repo, id)
  if (machine.status !== 'active') throw new UseCaseError(409, 'この機械は使用中ではありません')
  return save(repo, machine, { status: 'available', finishedAt: null, comment: null, startedBy: null }, viewerId, now)
}

const SETTABLE: Record<string, LaundryMachineUpdate['status']> = {
  available: 'available',
  error: 'error',
  outOfOrder: 'outOfOrder',
}

// 状態（空き・エラー・使用不可）とコメントを変える
// - 空きにすると使用中の記録とコメントを消す（旧 Web 版と同じ）
// - エラー・使用不可にすると使用中の記録は消し、コメントは残す
export async function updateLaundryMachine(
  repo: LaundryRepository,
  viewerId: string,
  id: string,
  body: { status?: unknown; comment?: unknown },
  now = new Date()
): Promise<LaundryMachine> {
  const machine = await load(repo, id)
  const next: LaundryMachineUpdate = {
    status: machine.status,
    finishedAt: machine.finishedAt,
    comment: machine.comment,
    startedBy: machine.startedBy,
  }

  if (body.comment !== undefined) {
    if (body.comment !== null && typeof body.comment !== 'string') throw new UseCaseError(400, 'コメントが不正です')
    const text = (body.comment ?? '').trim()
    if (text.length > LAUNDRY_COMMENT_MAX) throw new UseCaseError(400, `コメントは${LAUNDRY_COMMENT_MAX}文字以内にしてください`)
    next.comment = text || null
  }

  if (body.status !== undefined) {
    const status = typeof body.status === 'string' ? SETTABLE[body.status] : undefined
    if (!status) throw new UseCaseError(400, 'status は available・error・outOfOrder のどれかです')
    next.status = status
    next.finishedAt = null
    next.startedBy = null
    if (status === 'available' && body.comment === undefined) next.comment = null
  }

  if (body.status === undefined && body.comment === undefined) throw new UseCaseError(400, '変更する項目がありません')
  return save(repo, machine, next, viewerId, now)
}
