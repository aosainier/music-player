import { ref } from 'vue'
import { isTemporaryOrMinioUrl } from './playbackUrlManager'

// 第一版本地保存，按登录账号隔离；不代表服务端同步收藏。
export const libraryVersion = ref(0)
function storageKey(type) {
    const userId = localStorage.getItem('current_user_id')
    return userId ? `music-library:${userId}:${type}` : null
}
export function librarySongs(type) {
    libraryVersion.value
    const key = storageKey(type)
    if (!key) return []
    try {
        const data = JSON.parse(localStorage.getItem(key) || '[]')
        return Array.isArray(data) ? data : []
    } catch {
        return []
    }
}
function write(type, songs) {
    const key = storageKey(type)
    if (!key) return false
    try {
        localStorage.setItem(key, JSON.stringify(songs))
        libraryVersion.value++
        return true
    } catch {
        return false
    }
}
export function songIdentity(song) {
    return String(song?.id ?? song?.url ?? '')
}
function snapshot(song) {
    const rawUrl = typeof song.url === 'string' ? song.url : ''
    return {
        id: song.id ?? song.songId ?? null,
        name: song.name,
        artist: song.artist,
        album: song.album,
        cover: song.cover,
        url: rawUrl && !isTemporaryOrMinioUrl(rawUrl) ? rawUrl : '',
        duration: song.duration
    }
}
export function isFavorite(song) {
    return librarySongs('favorites').some((item) => songIdentity(item) === songIdentity(song))
}
export function toggleFavorite(song) {
    if (!song?.url && !song?.id) return false
    const songs = librarySongs('favorites')
    const existing = songs.some((item) => songIdentity(item) === songIdentity(song))
    return write(
        'favorites',
        existing
            ? songs.filter((item) => songIdentity(item) !== songIdentity(song))
            : [{ ...snapshot(song), addedAt: Date.now() }, ...songs]
    )
}
export function recordRecent(song) {
    if (!song || (song.id == null && song.songId == null && !song.url)) return
    const songs = librarySongs('recent').filter((item) => songIdentity(item) !== songIdentity(song))
    write('recent', [{ ...snapshot(song), playedAt: Date.now() }, ...songs].slice(0, 100))
}
export function clearRecent() {
    return write('recent', [])
}
