import { reactive } from 'vue'
import jsmediatags from 'jsmediatags'
import defaultCover from '../assets/default.jpg'

export const playbackModes = [
    { id: 'ordered', label: '顺序播放' },
    { id: 'shuffle', label: '随机播放' },
    { id: 'heart', label: '心动模式' },
    { id: 'repeat', label: '单曲循环' }
]

export const player = reactive({
    song: { id: null, name: '', artist: '', album: '', composer: '', cover: defaultCover, url: '' },
    queue: [],
    mode: 'ordered',
    isPlaying: false,
    currentTime: 0,
    duration: 0,
    volume: 1,
    isMuted: false
})

/** 设置当前歌曲并重置播放进度。 */
export function setSong(song) {
    if (!song) return
    player.song = { composer: '', ...song }
    if (!player.song.cover) player.song.cover = defaultCover
    player.currentTime = 0
    player.duration = 0
    player.isPlaying = false
}

/** 统一跳转入口：歌词点击和进度条均控制 PlayerBar 中的唯一音频元素。 */
export function seek(time, play = false) {
    if (!Number.isFinite(time)) return
    window.dispatchEvent(new CustomEvent('seek-audio', { detail: { time, play } }))
}

/**
 * 读取本地 MP3 的 ID3 标签，包括歌名、歌手、专辑、作曲和封面。
 * 仅使用标签中实际存在的字段，空标签保留当前值。
 */
export function loadLocalMetadata(url = player.song.url) {
    if (!url) return Promise.resolve()
    const song = player.song
    return fetch(url)
        .then((r) => {
            if (!r.ok) throw new Error('audio http ' + r.status)
            return r.blob()
        })
        .then(
            (blob) =>
                new Promise((resolve) => {
                    jsmediatags.read(blob, {
                        onSuccess: (tag) => {
                            if (player.song !== song) return resolve()
                            const t = tag.tags || {}
                            // 歌名/歌手以我们的为准（文件内嵌标签只写了郑中基一人），缺省时才用标签补
                            if (
                                t.title &&
                                (player.song.name === '加载中...' ||
                                    player.song.name === '未知歌曲')
                            )
                                player.song.name = t.title
                            if (t.album) player.song.album = t.album
                            // 作曲信息：jsmediatags 通过 tags.TCOM?.data 提供 TCOM 标签。
                            const composer = t.composer || t.TCOM?.data || ''
                            if (composer) player.song.composer = composer
                            if (
                                t.picture &&
                                (player.song.cover === defaultCover || !player.song.cover)
                            ) {
                                const { data, format } = t.picture
                                let binary = ''
                                for (const b of data) binary += String.fromCharCode(b)
                                player.song.cover = `data:${format};base64,${btoa(binary)}`
                            }
                            resolve()
                        },
                        onError: () => resolve()
                    })
                })
        )
        .catch(() => {})
}

export function setCurrentTime(t) {
    if (Number.isFinite(t)) player.currentTime = Math.max(0, t)
}
export function setDuration(d) {
    if (Number.isFinite(d)) player.duration = Math.max(0, d)
}
export function setPlaying(v) {
    player.isPlaying = Boolean(v)
}
export function setVolume(v) {
    if (!Number.isFinite(v)) return
    player.volume = Math.min(1, Math.max(0, v))
    if (player.volume > 0) player.isMuted = false
}
export function setMuted(m) {
    player.isMuted = Boolean(m)
}
export function getCurrentSong() {
    return player.song
}

// 固定记录所属账号，切换账号后的 pagehide 不能写进另一个账号。
let playbackOwner = null
/** 只恢复当前账号的播放状态，不自动播放。 */
export function restorePlayback() {
    const id = localStorage.getItem('current_user_id')
    playbackOwner = id
    let saved = null
    try {
        saved = id ? JSON.parse(localStorage.getItem(`last-playback:${id}`) || 'null') : null
    } catch {}
    player.song = {
        id: null,
        name: '',
        artist: '',
        album: '',
        composer: '',
        cover: defaultCover,
        url: ''
    }
    player.queue = []
    player.mode = playbackModes.some((mode) => mode.id === saved?.mode) ? saved.mode : 'ordered'
    player.currentTime = 0
    player.duration = 0
    player.isPlaying = false
    if (saved?.song && typeof saved.song.url === 'string' && saved.song.url) {
        player.song = { ...player.song, ...saved.song }
        setQueue(saved.song, saved.queue)
        player.currentTime = Number.isFinite(saved.currentTime) ? Math.max(0, saved.currentTime) : 0
        player.duration = Number.isFinite(saved.duration) ? Math.max(0, saved.duration) : 0
        player.volume = Number.isFinite(saved.volume) ? Math.min(1, Math.max(0, saved.volume)) : 1
        player.isMuted = Boolean(saved.isMuted)
    }
}
export function savePlayback() {
    const id = playbackOwner
    if (!id || !player.song.url) return
    // 内嵌封面可能是大体积 data URL，恢复时重新提取，避免撑满浏览器存储。
    const song = { ...player.song }
    if (song.cover?.startsWith('data:')) song.cover = defaultCover
    try {
        localStorage.setItem(
            `last-playback:${id}`,
            JSON.stringify({
                song,
                mode: player.mode,
                queue: player.queue.map(({ cover, ...track }) => ({
                    ...track,
                    cover: cover?.startsWith('data:') ? defaultCover : cover
                })),
                currentTime: player.currentTime,
                duration: player.duration,
                volume: player.volume,
                isMuted: player.isMuted
            })
        )
    } catch {}
}

/** 统一派发播放请求；保留歌曲的全部元数据，由 PlayerBar 执行播放。 */
export function trackKey(song) {
    return String(song.id ?? song.songId ?? song.url)
}

export function setQueue(song, queue) {
    const playable = new Map()
    for (const track of Array.isArray(queue) ? queue : []) {
        if (track?.url) playable.set(trackKey(track), { ...track })
    }
    playable.set(trackKey(song), { ...song })
    player.queue = [...playable.values()]
}

export function requestPlaySong(song, queue) {
    if (!song?.url) return false
    window.dispatchEvent(new CustomEvent('play-song', { detail: { song, queue } }))
    return true
}
