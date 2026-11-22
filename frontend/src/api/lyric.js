import request from './request'

export function getLyricBySongId(songId, withMeta = false) {
  if (!songId) return Promise.resolve(withMeta ? { lrc: '', offset: 0 } : '')
  return request.get(`/songs/${songId}/lyric`).then((res) => {
    const body = res.data ?? res
    const data = body?.data ?? body
    if (typeof data === 'string') {
      return withMeta ? { lrc: data, offset: 0 } : data
    }
    if (withMeta) {
      return { lrc: data?.lrc ?? '', offset: Number(data?.lyricOffset) || 0, status: data?.status }
    }
    return data?.lrc ?? ''
  })
}

export function getLyricByName(name, artist, withMeta = false) {
  if (!name) return Promise.resolve(withMeta ? { lrc: '', offset: 0 } : '')
  return request.get('/songs/lyric/by-name', { params: { name, artist } }).then((res) => {
    const body = res.data ?? res
    const data = body?.data ?? body
    if (typeof data === 'string') {
      return withMeta ? { lrc: data, offset: 0 } : data
    }
    if (withMeta) {
      return { lrc: data?.lrc ?? '', offset: Number(data?.lyricOffset) || 0, status: data?.status }
    }
    return data?.lrc ?? ''
  })
}