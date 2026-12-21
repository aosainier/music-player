/** LRC 解析、当前歌词定位和后端获取。 */
import { getLyricBySongId, getLyricByName } from '../api/lyric'

/**
 * 解析行首带一到三位分钟的 LRC 时间戳。
 * 返回按时间排序的 {start, end, text} 数组，时间单位为秒，末行 end 为 Infinity。
 */
export function parseLrc(lrcText) {
    if (!lrcText || typeof lrcText !== 'string') return []
    const out = []
    for (const line of lrcText.split(/\r?\n/)) {
        const m = line.trim().match(/^\[(\d{1,3}):([0-5]\d)(?:[.:](\d{1,3}))?\](.*)$/)
        if (!m) continue
        const text = m[4].trim()
        if (!text) continue
        let ms = 0
        if (m[3]) ms = m[3].length === 1 ? +m[3] * 100 : m[3].length === 2 ? +m[3] * 10 : +m[3]
        out.push({ start: +m[1] * 60 + +m[2] + ms / 1000, end: 0, text })
    }
    out.sort((a, b) => a.start - b.start)
    out.forEach((l, i) => (l.end = i < out.length - 1 ? out[i + 1].start : Infinity))
    return out
}

/** 查找 start + offset 不超过当前时间的最后一行，尚未开始时返回 -1。 */
export function findActiveLyricIndex(lyrics, currentTime, offset = 0) {
    if (!Array.isArray(lyrics) || !lyrics.length || !Number.isFinite(currentTime)) return -1
    const off = Number.isFinite(offset) ? offset : 0
    let lo = 0,
        hi = lyrics.length - 1,
        ans = -1
    while (lo <= hi) {
        const mid = (lo + hi) >> 1
        if (lyrics[mid].start + off <= currentTime) {
            ans = mid
            lo = mid + 1
        } else hi = mid - 1
    }
    return ans
}

/* 后端按音频版本缓存歌词。每次打开歌词页重新获取发布状态。 */
export async function fetchLyricWithMeta(songOrId) {
    const id = typeof songOrId === 'object' ? (songOrId?.id ?? songOrId?.songId) : songOrId
    let body = { lrc: '', offset: 0 }
    if (id) body = await getLyricBySongId(id, true)
    else if (songOrId?.name && songOrId.name !== '加载中...' && songOrId.name !== '未知歌曲')
        body = await getLyricByName(songOrId.name, songOrId.artist, true)
    return { lyrics: parseLrc(body.lrc), offset: +body.offset || 0, status: body.status }
}

export async function fetchLyrics(song) {
    try {
        return (await fetchLyricWithMeta(song)).lyrics
    } catch {
        return []
    }
}
