import type {
  LaundryMachineKind,
  LaundryMachineRecord,
  LaundryMachineUpdate,
  LaundryRepository,
  StoredLaundryStatus,
} from '../../domain/laundry'

interface Row {
  id: string
  room: 'men' | 'women'
  kind: 'washer_s' | 'washer_a' | 'dryer'
  number: number
  status: 'available' | 'active' | 'error' | 'out_of_order'
  finished_at: string | null
  comment: string | null
  started_by: string | null
  updated_at: string
}

const KIND: Record<Row['kind'], LaundryMachineKind> = { washer_s: 'washerS', washer_a: 'washerA', dryer: 'dryer' }
const STATUS_FROM_DB: Record<Row['status'], StoredLaundryStatus> = {
  available: 'available',
  active: 'active',
  error: 'error',
  out_of_order: 'outOfOrder',
}
const STATUS_TO_DB: Record<StoredLaundryStatus, Row['status']> = {
  available: 'available',
  active: 'active',
  error: 'error',
  outOfOrder: 'out_of_order',
}

function toRecord(row: Row): LaundryMachineRecord {
  return {
    id: row.id,
    room: row.room,
    kind: KIND[row.kind],
    number: row.number,
    status: STATUS_FROM_DB[row.status],
    finishedAt: row.finished_at,
    comment: row.comment,
    startedBy: row.started_by,
    updatedAt: row.updated_at,
  }
}

const COLUMNS = 'id, room, kind, number, status, finished_at, comment, started_by, updated_at'

export class D1LaundryRepository implements LaundryRepository {
  constructor(private readonly db: D1Database) {}

  async list(): Promise<LaundryMachineRecord[]> {
    const { results } = await this.db
      .prepare(`SELECT ${COLUMNS} FROM laundry_machines ORDER BY room, sort_order`)
      .all<Row>()
    return results.map(toRecord)
  }

  async find(id: string): Promise<LaundryMachineRecord | null> {
    const row = await this.db.prepare(`SELECT ${COLUMNS} FROM laundry_machines WHERE id = ?`).bind(id).first<Row>()
    return row ? toRecord(row) : null
  }

  async update(
    id: string,
    expectedUpdatedAt: string,
    next: LaundryMachineUpdate,
    now: string
  ): Promise<LaundryMachineRecord | null> {
    const row = await this.db
      .prepare(
        `UPDATE laundry_machines
            SET status = ?, finished_at = ?, comment = ?, started_by = ?, updated_at = ?
          WHERE id = ? AND updated_at = ?
          RETURNING ${COLUMNS}`
      )
      .bind(STATUS_TO_DB[next.status], next.finishedAt, next.comment, next.startedBy, now, id, expectedUpdatedAt)
      .first<Row>()
    return row ? toRecord(row) : null
  }
}
