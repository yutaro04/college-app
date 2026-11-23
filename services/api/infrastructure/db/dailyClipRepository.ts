import { DAILY_CLIPS_PER_DAY_MAX, type DailyClip, type DailyClipRepository, type DailyClipView } from '../../domain/media'

interface Row {
  id: string
  resident_id: string
  clip_date: string
  r2_key: string
  thumbnail_r2_key: string | null
  duration_ms: number | null
  caption: string | null
  created_at: string
}

interface ViewRow {
  id: string
  resident_id: string
  clip_date: string
  thumbnail_r2_key: string | null
  duration_ms: number | null
  created_at: string
  author_name: string
  author_avatar: string | null
}

const VIEW_SELECT = `SELECT c.id, c.resident_id, c.clip_date, c.thumbnail_r2_key, c.duration_ms, c.created_at,
                            r.display_name AS author_name, r.avatar_url AS author_avatar
                       FROM daily_clips c
                       JOIN residents r ON r.id = c.resident_id`

const toView = (r: ViewRow): DailyClipView => ({
  id: r.id,
  date: r.clip_date,
  residentId: r.resident_id,
  author: { id: r.resident_id, displayName: r.author_name, avatarUrl: r.author_avatar },
  durationMs: r.duration_ms,
  hasThumbnail: r.thumbnail_r2_key !== null,
  createdAt: r.created_at,
})

// created_at は ISO 8601（UTC, ミリ秒付き）で入れる
export class D1DailyClipRepository implements DailyClipRepository {
  constructor(private readonly db: D1Database) {}

  async listByDate(date: string): Promise<DailyClipView[]> {
    const { results } = await this.db
      .prepare(`${VIEW_SELECT} WHERE c.clip_date = ? ORDER BY c.created_at LIMIT 1000`)
      .bind(date)
      .all<ViewRow>()
    return results.map(toView)
  }

  async listByResident(residentId: string, from?: string, to?: string): Promise<DailyClipView[]> {
    const { results } = await this.db
      .prepare(
        `${VIEW_SELECT} WHERE c.resident_id = ? AND c.clip_date BETWEEN ? AND ?
          ORDER BY c.clip_date, c.created_at LIMIT 5000`
      )
      .bind(residentId, from ?? '0000-00-00', to ?? '9999-99-99')
      .all<ViewRow>()
    return results.map(toView)
  }

  async countByDate(from: string, to: string): Promise<{ date: string; count: number }[]> {
    const { results } = await this.db
      .prepare(
        `SELECT clip_date, clip_count FROM daily_clip_days
          WHERE clip_date BETWEEN ? AND ? AND clip_count > 0 ORDER BY clip_date`
      )
      .bind(from, to)
      .all<{ clip_date: string; clip_count: number }>()
    return results.map((r) => ({ date: r.clip_date, count: r.clip_count }))
  }

  async find(id: string): Promise<DailyClip | null> {
    const r = await this.db.prepare('SELECT * FROM daily_clips WHERE id = ?').bind(id).first<Row>()
    return r
      ? {
          id: r.id,
          residentId: r.resident_id,
          clipDate: r.clip_date,
          r2Key: r.r2_key,
          thumbnailR2Key: r.thumbnail_r2_key,
          durationMs: r.duration_ms,
          caption: r.caption,
          createdAt: r.created_at,
        }
      : null
  }

  async findView(id: string): Promise<DailyClipView | null> {
    const row = await this.db.prepare(`${VIEW_SELECT} WHERE c.id = ?`).bind(id).first<ViewRow>()
    return row ? toView(row) : null
  }

  async create(clip: Omit<DailyClip, 'createdAt'>, now: string): Promise<boolean> {
    // 上限の確認と追加を 1 文で行い、同時に投稿されても 1 日 3 本を超えないようにする
    const result = await this.db
      .prepare(
        `INSERT INTO daily_clips (id, resident_id, clip_date, r2_key, thumbnail_r2_key, duration_ms, caption, created_at)
         SELECT ?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8
          WHERE (SELECT COUNT(*) FROM daily_clips WHERE resident_id = ?2 AND clip_date = ?3) < ?9`
      )
      .bind(
        clip.id,
        clip.residentId,
        clip.clipDate,
        clip.r2Key,
        clip.thumbnailR2Key,
        clip.durationMs,
        clip.caption,
        now,
        DAILY_CLIPS_PER_DAY_MAX
      )
      .run()
    return result.meta.changes > 0
  }

  async delete(id: string): Promise<void> {
    await this.db.prepare('DELETE FROM daily_clips WHERE id = ?').bind(id).run()
  }
}
