import request from './request'
import { unwrapResponse } from './response'

/** 歌曲行 cover 为空时指向后端封面接口（同 api/song.js） */
const withCover = (s) => (s ? { ...s, cover: s.cover || `/api/songs/${s.id}/cover` } : s)

/** 歌单列表（系统歌单） */
export function getPlaylists() {
    return request.get('/playlists').then((res) => unwrapResponse(res) ?? [])
}

/** 歌单详情（含歌曲列表） */
export function getPlaylistById(id) {
    return request.get(`/playlists/${id}`).then((res) => {
        const data = unwrapResponse(res) ?? null
        if (data?.songs) {
            data.songs = data.songs.map(withCover)
        }
        return data
    })
}
