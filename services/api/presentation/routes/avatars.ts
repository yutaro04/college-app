import { Hono } from 'hono'
import type { AppEnv } from '../env'
import { UseCaseError } from '../../application/errors'
import { getAvatar } from '../../application/residentAvatar'
import { R2MediaStorage } from '../../infrastructure/storage/r2MediaStorage'

// プロフィール画像の配信。トークンを付けずに読み込めるよう認証なし（URL は推測できない uuid で、差し替えると別の URL になる）
export const avatarsRoute = new Hono<AppEnv>()

avatarsRoute.onError((e, c) => {
  if (e instanceof UseCaseError) return c.json({ error: e.message }, e.status)
  throw e
})

// GET /avatars/:residentId/:file
avatarsRoute.get('/:residentId/:file', async (c) => {
  const object = await getAvatar(new R2MediaStorage(c.env.MEDIA), c.req.param('residentId'), c.req.param('file'))
  return new Response(object.body, {
    headers: {
      'Content-Type': object.contentType,
      'Content-Length': String(object.size),
      ETag: object.etag,
      'Cache-Control': 'public, max-age=31536000, immutable',
    },
  })
})
