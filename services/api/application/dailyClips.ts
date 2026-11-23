import {
  DAILY_CLIP_MAX_BYTES,
  DAILY_CLIPS_PER_DAY_MAX,
  EVENT_CLIP_CONTENT_TYPES,
  THUMBNAIL_CONTENT_TYPES,
  THUMBNAIL_MAX_BYTES,
  type DailyClipRepository,
  type DailyClipView,
  type MediaObject,
  type MediaStorage,
} from '../domain/media'
import { UseCaseError } from './errors'

const DATE_RE = /^\d{4}-\d{2}-\d{2}$/
const CAPTION_MAX = 200
/** 月表示の本数を取る期間の上限（カレンダーの 1 か月 + 前後） */
const COUNT_RANGE_DAYS_MAX = 62

export interface DailyClipDeps {
  clips: DailyClipRepository
  storage: MediaStorage
}

// GET /daily-clips?date= — その日のみんなのクリップ
export async function listDailyClipsOn(clips: DailyClipRepository, date: unknown): Promise<DailyClipView[]> {
  if (!isDate(date)) throw new UseCaseError(400, 'date を yyyy-MM-dd で指定してください')
  return clips.listByDate(date)
}

// GET /daily-clips/mine?from=&to= — 本人のクリップ。期間を省くと全部（連続日数・思い出ビデオ用）
export async function listMyDailyClips(
  clips: DailyClipRepository,
  residentId: string,
  from: unknown,
  to: unknown
): Promise<DailyClipView[]> {
  if (from === undefined && to === undefined) return clips.listByResident(residentId)
  requireRange(from, to, Infinity)
  return clips.listByResident(residentId, from as string, to as string)
}

// GET /daily-clips/counts?from=&to= — 日ごとのみんなの本数（カレンダーの月表示用）
export async function countDailyClips(
  clips: DailyClipRepository,
  from: unknown,
  to: unknown
): Promise<{ date: string; count: number }[]> {
  requireRange(from, to, COUNT_RANGE_DAYS_MAX)
  return clips.countByDate(from as string, to as string)
}

// POST /daily-clips — multipart {date, file, thumbnail?, durationMs?, caption?}。1 人 1 日 3 本まで（消せば枠が戻る）。
// 動画とサムネイルを R2 に置いてから行を作る（作れなければ R2 からも消す）
export async function postDailyClip(
  deps: DailyClipDeps,
  residentId: string,
  input: { date: unknown; file: unknown; thumbnail: unknown; durationMs: unknown; caption: unknown },
  now = new Date()
): Promise<DailyClipView> {
  const date = input.date
  if (!isDate(date)) throw new UseCaseError(400, 'date を yyyy-MM-dd で指定してください')
  // 端末の日付は UTC より最大 1 日進むので、明日までは受け付ける
  const tomorrow = new Date(now.getTime() + 86_400_000).toISOString().slice(0, 10)
  if (date > tomorrow) throw new UseCaseError(400, '未来の日付には投稿できません')

  const file = input.file
  if (!(file instanceof File) || file.size === 0) throw new UseCaseError(400, '動画ファイル（file）を添えてください')
  if (file.size > DAILY_CLIP_MAX_BYTES) throw new UseCaseError(400, '動画が大きすぎます')
  const contentType = file.type || 'video/mp4'
  if (!EVENT_CLIP_CONTENT_TYPES.includes(contentType)) throw new UseCaseError(400, 'mp4 の動画を送ってください')

  const thumbnail = input.thumbnail instanceof File && input.thumbnail.size > 0 ? input.thumbnail : null
  if (thumbnail) {
    if (thumbnail.size > THUMBNAIL_MAX_BYTES) throw new UseCaseError(400, 'サムネイルが大きすぎます')
    if (!THUMBNAIL_CONTENT_TYPES.includes(thumbnail.type)) throw new UseCaseError(400, 'サムネイルは JPEG で送ってください')
  }
  const durationMs = parseDuration(input.durationMs)
  const caption = parseCaption(input.caption)

  const id = crypto.randomUUID()
  const r2Key = `daily/${residentId}/${date}/${id}.mp4`
  const thumbnailR2Key = thumbnail ? `daily/${residentId}/${date}/${id}.jpg` : null
  await deps.storage.put(r2Key, await file.arrayBuffer(), contentType)
  if (thumbnail && thumbnailR2Key) await deps.storage.put(thumbnailR2Key, await thumbnail.arrayBuffer(), thumbnail.type)

  let created: boolean
  try {
    created = await deps.clips.create(
      { id, residentId, clipDate: date, r2Key, thumbnailR2Key, durationMs, caption },
      now.toISOString()
    )
  } catch (e) {
    created = false
    await removeObjects(deps.storage, r2Key, thumbnailR2Key)
    throw e
  }
  if (!created) {
    await removeObjects(deps.storage, r2Key, thumbnailR2Key)
    throw new UseCaseError(409, `1 日に投稿できるのは ${DAILY_CLIPS_PER_DAY_MAX} 本までです`)
  }
  return (await deps.clips.findView(id))!
}

// GET /daily-clips/:id/file — 動画本体（みんな見られる）
export async function getDailyClipFile(deps: DailyClipDeps, id: string): Promise<MediaObject> {
  const clip = await deps.clips.find(id)
  const object = clip ? await deps.storage.get(clip.r2Key) : null
  if (!object) throw new UseCaseError(404, 'クリップが見つかりません')
  return object
}

// GET /daily-clips/:id/thumbnail — 一覧用の JPEG
export async function getDailyClipThumbnail(deps: DailyClipDeps, id: string): Promise<MediaObject> {
  const clip = await deps.clips.find(id)
  const object = clip?.thumbnailR2Key ? await deps.storage.get(clip.thumbnailR2Key) : null
  if (!object) throw new UseCaseError(404, 'サムネイルが見つかりません')
  return object
}

// DELETE /daily-clips/:id — 自分のクリップだけ消せる（消すとその日の枠が戻る）
export async function deleteDailyClip(deps: DailyClipDeps, residentId: string, id: string): Promise<void> {
  const clip = await deps.clips.find(id)
  if (!clip) throw new UseCaseError(404, 'クリップが見つかりません')
  if (clip.residentId !== residentId) throw new UseCaseError(403, '自分のクリップだけ削除できます')
  await deps.clips.delete(id)
  await removeObjects(deps.storage, clip.r2Key, clip.thumbnailR2Key)
}

async function removeObjects(storage: MediaStorage, ...keys: (string | null)[]) {
  for (const key of keys) if (key) await storage.delete(key).catch(() => {})
}

function isDate(value: unknown): value is string {
  return typeof value === 'string' && DATE_RE.test(value) && !Number.isNaN(Date.parse(value))
}

function requireRange(from: unknown, to: unknown, maxDays: number) {
  if (!isDate(from) || !isDate(to)) throw new UseCaseError(400, 'from と to を yyyy-MM-dd で指定してください')
  const days = (Date.parse(to) - Date.parse(from)) / 86_400_000
  if (!(days >= 0 && days <= maxDays)) throw new UseCaseError(400, '期間が不正です')
}

function parseDuration(value: unknown): number | null {
  if (value === undefined || value === null || value === '') return null
  const n = Number(value)
  if (!Number.isInteger(n) || n <= 0 || n > 60_000) throw new UseCaseError(400, 'durationMs が不正です')
  return n
}

function parseCaption(value: unknown): string | null {
  if (value === undefined || value === null) return null
  if (typeof value !== 'string') throw new UseCaseError(400, 'caption が不正です')
  const caption = value.trim()
  if (caption.length > CAPTION_MAX) throw new UseCaseError(400, `caption は ${CAPTION_MAX} 文字までです`)
  return caption || null
}
