// ランドリー（4 階。男女別）の使用状況。寮生が自分で「開始」「取り出した」を押す自己申告式

export type LaundryRoom = 'men' | 'women'
export type LaundryMachineKind = 'washerS' | 'washerA' | 'dryer'
// finished は保存しない（active で終了予定時刻を過ぎたものを finished として返す）
export type LaundryMachineStatus = 'available' | 'active' | 'finished' | 'error' | 'outOfOrder'

export interface LaundryMachine {
  id: string
  room: LaundryRoom
  kind: LaundryMachineKind
  number: number
  status: LaundryMachineStatus
  finishedAt: string | null
  comment: string | null
  // 開始したのが自分か（誰が使っているかは返さない）
  startedByMe: boolean
  updatedAt: string
}

// 保存する状態（finished を含まない）
export type StoredLaundryStatus = 'available' | 'active' | 'error' | 'outOfOrder'

export interface LaundryMachineRecord {
  id: string
  room: LaundryRoom
  kind: LaundryMachineKind
  number: number
  status: StoredLaundryStatus
  finishedAt: string | null
  comment: string | null
  startedBy: string | null
  updatedAt: string
}

export interface LaundryMachineUpdate {
  status: StoredLaundryStatus
  finishedAt: string | null
  comment: string | null
  startedBy: string | null
}

export interface LaundryRepository {
  list(): Promise<LaundryMachineRecord[]>
  find(id: string): Promise<LaundryMachineRecord | null>
  // expectedUpdatedAt と一致するときだけ書く（同時に押されたときの上書きを防ぐ）。書けなければ null
  update(id: string, expectedUpdatedAt: string, next: LaundryMachineUpdate, now: string): Promise<LaundryMachineRecord | null>
}

// 1 回の運転の長さ（旧 Web 版と同じ）
export function durationMinutes(kind: LaundryMachineKind): number {
  return kind === 'dryer' ? 90 : 60
}

export const LAUNDRY_COMMENT_MAX = 100

export function presentMachine(record: LaundryMachineRecord, viewerId: string, now: Date): LaundryMachine {
  const finished =
    record.status === 'active' && record.finishedAt !== null && new Date(record.finishedAt).getTime() <= now.getTime()
  return {
    id: record.id,
    room: record.room,
    kind: record.kind,
    number: record.number,
    status: finished ? 'finished' : record.status,
    finishedAt: record.finishedAt,
    comment: record.comment,
    startedByMe: record.startedBy !== null && record.startedBy === viewerId,
    updatedAt: record.updatedAt,
  }
}
