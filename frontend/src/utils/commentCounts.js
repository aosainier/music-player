import { reactive } from 'vue'

// 主页、歌词页和评论列表共用同一份按歌曲隔离的数量。
let cached = {}
try {
    const value = JSON.parse(localStorage.getItem('song-comment-counts') || '{}')
    if (value && typeof value === 'object' && !Array.isArray(value)) cached = value
} catch {}
export const commentCounts = reactive(cached)
export function setCommentCount(songId, count) {
    const value = Number(count)
    if (songId == null || !Number.isFinite(value) || value < 0) return
    commentCounts[String(songId)] = value
    try {
        localStorage.setItem('song-comment-counts', JSON.stringify(commentCounts))
    } catch {}
}
