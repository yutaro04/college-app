import type { ResidentRef } from './resident'


export type ResidentPhotoKind = 'face' | 'paper_directory' | 'gallery'

export interface ResidentPhoto {
  id: string
  residentId: string
  kind: ResidentPhotoKind
  r2Key: string
  caption: string | null
  sortOrder: number
  createdAt: string
}

export interface Event {
  id: string
  title: string
  eventDate: string
  /** カレンダー（Google カレンダー由来）のイベント ID。カレンダー外で作ったイベントは null */
  calendarEventId: string | null
  createdByResidentId: string | null
  createdAt: string
}

export interface EventVideoClip {
  id: string
  eventId: string
  residentId: string
  r2Key: string
  durationMs: number | null
  createdAt: string
}

export type MemoryVideoStatus = 'pending' | 'processing' | 'completed' | 'failed'

export interface EventMemoryVideo {
  id: string
  eventId: string
  requestedByResidentId: string
  musicR2Key: string
  status: MemoryVideoStatus
  outputR2Key: string | null
  errorMessage: string | null
  createdAt: string
  completedAt: string | null
}

/** 日記（setlog 風）の日常の 2 秒クリップ。1 人 1 日 3 本まで、みんなが見られる */
export interface DailyClip {
  id: string
  residentId: string
  /** 端末ローカルの日付 yyyy-MM-dd */
  clipDate: string
  r2Key: string
  /** 一覧用の小さな JPEG。0009 より前に投稿された分は null */
  thumbnailR2Key: string | null
  durationMs: number | null
  caption: string | null
  createdAt: string
}

/** 1 人が 1 日に投稿できる本数。消せば枠が戻る */
export const DAILY_CLIPS_PER_DAY_MAX = 3
/** 日常クリップ 1 本の上限サイズ。アプリは 2 秒・720p（横長）に切り出してから送る（1MB 前後） */
export const DAILY_CLIP_MAX_BYTES = 10 * 1024 * 1024
export const THUMBNAIL_MAX_BYTES = 512 * 1024
export const THUMBNAIL_CONTENT_TYPES = ['image/jpeg']

/** API が返す日常クリップ。動画は `GET /daily-clips/:id/file`、サムネイルは `/thumbnail` で取る */
export interface DailyClipView {
  id: string
  date: string
  residentId: string
  author: ResidentRef
  durationMs: number | null
  hasThumbnail: boolean
  createdAt: string
}

export interface DailyClipRepository {
  /** その日のみんなのクリップ（古い順） */
  listByDate(date: string): Promise<DailyClipView[]>
  /** 本人のクリップ（日付順）。from/to が無ければ全部 */
  listByResident(residentId: string, from?: string, to?: string): Promise<DailyClipView[]>
  /** 日ごとの本数（`daily_clip_days`。0 本の日は返さない） */
  countByDate(from: string, to: string): Promise<{ date: string; count: number }[]>
  find(id: string): Promise<DailyClip | null>
  findView(id: string): Promise<DailyClipView | null>
  /** 本人のその日の本数が上限未満のときだけ作る。作れなければ false */
  create(clip: Omit<DailyClip, 'createdAt'>, now: string): Promise<boolean>
  delete(id: string): Promise<void>
}

// ── イベントの 2 秒クリップ（日記の「イベント」。参加者みんなで撮ってみんなで見る） ──

/** 1 本あたりの上限サイズ。アプリは 2 秒・1080p に切り出してから送る（数 MB）ので余裕を持たせている */
export const EVENT_CLIP_MAX_BYTES = 30 * 1024 * 1024
/** 1 人が 1 イベントに投稿できる本数 */
export const EVENT_CLIPS_PER_RESIDENT_MAX = 20
export const EVENT_CLIP_CONTENT_TYPES = ['video/mp4', 'video/quicktime']

/** 一覧用。クリップ数を添える */
export interface EventSummary {
  id: string
  title: string
  eventDate: string
  clipCount: number
}

/** API が返すクリップ。動画本体は `GET /events/:eventId/clips/:clipId/file` で取る */
export interface EventClipView {
  id: string
  eventId: string
  residentId: string
  author: ResidentRef
  durationMs: number | null
  createdAt: string
}

export interface EventRepository {
  find(id: string): Promise<Event | null>
  create(title: string, eventDate: string, residentId: string, now: string): Promise<Event>
  listWithClipCounts(from: string, to: string): Promise<EventSummary[]>
}

export interface EventClipRepository {
  find(id: string): Promise<EventClipView | null>
  /** r2_key を含む生の行（ファイル取得・削除用） */
  findRow(id: string): Promise<EventVideoClip | null>
  list(eventId: string): Promise<EventClipView[]>
  countByResident(eventId: string, residentId: string): Promise<number>
  create(clip: Omit<EventVideoClip, 'createdAt'>): Promise<void>
  delete(id: string): Promise<void>
}

/** R2 などのオブジェクトストレージ */
export interface MediaObject {
  body: ReadableStream
  size: number
  contentType: string
  etag: string
}

export interface MediaStorage {
  put(key: string, body: ArrayBuffer | ReadableStream, contentType: string): Promise<void>
  get(key: string): Promise<MediaObject | null>
  delete(key: string): Promise<void>
}
