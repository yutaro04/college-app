import { AVATAR_CONTENT_TYPES, AVATAR_MAX_BYTES, type ResidentProfile, type ResidentRepository } from '../domain/resident'
import type { MediaObject, MediaStorage } from '../domain/media'
import { UseCaseError } from './errors'

// R2 のキーは avatars/<residentId>/<uuid>.jpg。avatar_url にはこれを配る API の URL（<origin>/avatars/...）を入れる。
// 画像は AsyncImage などトークンを付けられない読み込み方で表示するので、配信は認証なし（URL は推測できない uuid）
const AVATAR_FILE_RE = /^[0-9a-f-]{36}\.jpg$/

export interface AvatarDeps {
  residents: ResidentRepository
  storage: MediaStorage
}

// PUT /residents/me/avatar — 新しい画像を置いてから avatar_url を差し替え、前に上げた画像を消す
export async function setMyAvatar(
  deps: AvatarDeps,
  residentId: string,
  file: unknown,
  origin: string
): Promise<ResidentProfile> {
  if (!(file instanceof File) || file.size === 0) throw new UseCaseError(400, '画像ファイル（file）を添えてください')
  if (file.size > AVATAR_MAX_BYTES) throw new UseCaseError(400, '画像が大きすぎます')
  if (!AVATAR_CONTENT_TYPES.includes(file.type)) throw new UseCaseError(400, 'JPEG の画像を送ってください')

  const previous = await deps.residents.findProfile(residentId)
  if (!previous) throw new UseCaseError(404, 'not_found')

  const key = `avatars/${residentId}/${crypto.randomUUID()}.jpg`
  await deps.storage.put(key, await file.arrayBuffer(), 'image/jpeg')
  try {
    await deps.residents.updateProfile(residentId, { avatarUrl: `${origin}/${key}` })
  } catch (e) {
    await deps.storage.delete(key)
    throw e
  }
  await deleteOwned(deps.storage, previous.avatarUrl)
  return requireProfile(deps.residents, residentId)
}

// DELETE /residents/me/avatar — 画像を外す（アプリではイニシャルの丸に戻る）
export async function deleteMyAvatar(deps: AvatarDeps, residentId: string): Promise<ResidentProfile> {
  const previous = await deps.residents.findProfile(residentId)
  if (!previous) throw new UseCaseError(404, 'not_found')
  await deps.residents.updateProfile(residentId, { avatarUrl: null })
  await deleteOwned(deps.storage, previous.avatarUrl)
  return requireProfile(deps.residents, residentId)
}

// GET /avatars/:residentId/:file
export async function getAvatar(storage: MediaStorage, residentId: string, file: string): Promise<MediaObject> {
  if (!AVATAR_FILE_RE.test(file)) throw new UseCaseError(404, 'not_found')
  const object = await storage.get(`avatars/${residentId}/${file}`)
  if (!object) throw new UseCaseError(404, 'not_found')
  return object
}

// Google のアイコン（初回ログイン時の初期値）など、自分の R2 に無い URL は消さない
async function deleteOwned(storage: MediaStorage, avatarUrl: string | null): Promise<void> {
  if (!avatarUrl) return
  let path: string
  try {
    path = new URL(avatarUrl).pathname
  } catch {
    return
  }
  if (path.startsWith('/avatars/')) await storage.delete(path.slice(1))
}

async function requireProfile(residents: ResidentRepository, residentId: string): Promise<ResidentProfile> {
  const resident = await residents.findProfile(residentId)
  if (!resident) throw new UseCaseError(404, 'not_found')
  return resident
}
