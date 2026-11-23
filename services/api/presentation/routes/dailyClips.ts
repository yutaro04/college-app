import { Hono } from 'hono'
import type { Context } from 'hono'
import type { AppEnv } from '../env'
import { requireAuth } from '../middleware/auth'
import { UseCaseError } from '../../application/errors'
import {
  countDailyClips,
  deleteDailyClip,
  getDailyClipFile,
  getDailyClipThumbnail,
  listDailyClipsOn,
  listMyDailyClips,
  postDailyClip,
  type DailyClipDeps,
} from '../../application/dailyClips'
import type { MediaObject } from '../../domain/media'
import { D1DailyClipRepository } from '../../infrastructure/db/dailyClipRepository'
import { R2MediaStorage } from '../../infrastructure/storage/r2MediaStorage'

// 日記の「日常」（setlog 風の 2 秒）。1 人 1 日 3 本まで、みんなが見られる
export const dailyClipsRoute = new Hono<AppEnv>()
dailyClipsRoute.use('*', requireAuth)

dailyClipsRoute.onError((e, c) => {
  if (e instanceof UseCaseError) return c.json({ error: e.message }, e.status)
  throw e
})

const deps = (c: Context<AppEnv>): DailyClipDeps => ({
  clips: new D1DailyClipRepository(c.env.DB),
  storage: new R2MediaStorage(c.env.MEDIA),
})

// 動画・サムネイルの中身は変わらない（撮り直しは別のクリップになる）ので、端末で長くキャッシュしてよい
const fileResponse = (object: MediaObject) =>
  new Response(object.body, {
    headers: {
      'Content-Type': object.contentType,
      'Content-Length': String(object.size),
      ETag: object.etag,
      'Cache-Control': 'private, max-age=31536000, immutable',
    },
  })

// GET /daily-clips?date= — その日のみんなのクリップ（古い順）
dailyClipsRoute.get('/', async (c) => {
  const clips = await listDailyClipsOn(new D1DailyClipRepository(c.env.DB), c.req.query('date'))
  return c.json({ clips })
})

// GET /daily-clips/mine?from=&to= — 自分のクリップ（日付順）。期間を省くと全部
dailyClipsRoute.get('/mine', async (c) => {
  const clips = await listMyDailyClips(
    new D1DailyClipRepository(c.env.DB),
    c.get('auth').residentId,
    c.req.query('from'),
    c.req.query('to')
  )
  return c.json({ clips })
})

// GET /daily-clips/counts?from=&to= — 日ごとのみんなの本数（62 日まで）
dailyClipsRoute.get('/counts', async (c) => {
  const counts = await countDailyClips(new D1DailyClipRepository(c.env.DB), c.req.query('from'), c.req.query('to'))
  return c.json({ counts })
})

// POST /daily-clips — multipart {date, file, thumbnail?, durationMs?, caption?}。1 人 1 日 3 本まで（超えたら 409）
dailyClipsRoute.post('/', async (c) => {
  const form = await c.req.parseBody().catch(() => {
    throw new UseCaseError(400, 'multipart/form-data で送ってください')
  })
  const clip = await postDailyClip(deps(c), c.get('auth').residentId, {
    date: form.date,
    file: form.file,
    thumbnail: form.thumbnail,
    durationMs: form.durationMs,
    caption: form.caption,
  })
  return c.json({ clip }, 201)
})

// GET /daily-clips/:id/file — 動画本体
dailyClipsRoute.get('/:id/file', async (c) => fileResponse(await getDailyClipFile(deps(c), c.req.param('id'))))

// GET /daily-clips/:id/thumbnail — 一覧用の JPEG（0009 より前の分には無く 404）
dailyClipsRoute.get('/:id/thumbnail', async (c) =>
  fileResponse(await getDailyClipThumbnail(deps(c), c.req.param('id')))
)

// DELETE /daily-clips/:id — 自分のクリップを削除（その日の枠が戻る）
dailyClipsRoute.delete('/:id', async (c) => {
  await deleteDailyClip(deps(c), c.get('auth').residentId, c.req.param('id'))
  return c.body(null, 204)
})
