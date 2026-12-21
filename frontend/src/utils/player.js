import { reactive } from 'vue'
import jsmediatags from 'jsmediatags'
import defaultCover from '../assets/default.jpg'
import { isTemporaryOrMinioUrl } from './playbackUrlManager'

export const playbackModes = [
    { id: 'ordered', label: '顺序播放' },
    { id: 'shuffle', label: '随机播放' },
    { id: 'heart', label: '心动模式' },
    { id: 'repeat', label: '单曲循环' }
]

export const player = reactive({
    song: { id: null, name: '', artist: '', album: '', composer: '', cover: defaultCover, url: '' },
    playUrl: '',
    playUrlExpiresAt: null,
    playUrlTemporary: false,
    queue: [],
    mode: 'ordered',
    isPlaying: false,
    currentTime: 0,
    duration: 0,
    volume: 1,
    isMuted: false,
    audioError: '',
    audioRecoverySeq: 0
})

/** 设置当前歌曲并重置播放进度与已签发地址。 */
export function setSong(song) {
    if (!song) return
    player.song = { composer: '', ...song, id: song.id ?? song.songId ?? null }
    if (!player.song.cover) player.song.cover = defaultCover
    player.playUrl = ''
    player.playUrlExpiresAt = null
    player.playUrlTemporary = false
    player.currentTime = 0
    player.duration = 0
    player.isPlaying = false
    player.audioError = ''
}

export function setResolvedPlayUrl({ url = '', expiresAt = null, temporary = false } = {}) {
    player.playUrl = url || ''
    player.playUrlExpiresAt = expiresAt ?? null
    player.playUrlTemporary = Boolean(temporary)
}

export function setAudioError(message = '') {
    player.audioError = String(message || '')
}

export function markAudioRecovered() {
    player.audioRecoverySeq += 1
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

function sanitizePersistedSong(song) {
    if (!song) return null
    const id = song.id ?? song.songId ?? null
    const rawUrl = typeof song.url === 'string' ? song.url : ''
    const persistedUrl = rawUrl && !isTemporaryOrMinioUrl(rawUrl) ? rawUrl : ''
    return {
        id,
        name: song.name || '',
        artist: song.artist || '',
        album: song.album || '',
        composer: song.composer || '',
        cover: song.cover?.startsWith('data:') ? defaultCover : song.cover || defaultCover,
        duration: song.duration ?? null,
        url: persistedUrl
    }
}

// 固定记录所属账号，切换账号后的 pagehide 不能写进另一个账号。
let playbackOwner = null
/** 只恢复当前账号的播放状态（不持久化临时签名地址），不自动播放。 */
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
    player.playUrl = ''
    player.playUrlExpiresAt = null
    player.playUrlTemporary = false
    player.queue = []
    player.mode = playbackModes.some((mode) => mode.id === saved?.mode) ? saved.mode : 'ordered'
    player.currentTime = 0
    player.duration = 0
    player.isPlaying = false
    player.audioError = ''
    const restoredSong = saved?.song ? sanitizePersistedSong(saved.song) : null
    if (restoredSong && (restoredSong.id != null || restoredSong.url)) {
        player.song = { ...player.song, ...restoredSong }
        setQueue(restoredSong, saved.queue)
        player.currentTime = Number.isFinite(saved.currentTime) ? Math.max(0, saved.currentTime) : 0
        player.duration = Number.isFinite(saved.duration) ? Math.max(0, saved.duration) : 0
        player.volume = Number.isFinite(saved.volume) ? Math.min(1, Math.max(0, saved.volume)) : 1
        player.isMuted = Boolean(saved.isMuted)
    }
}
export function savePlayback() {
    const id = playbackOwner
    if (!id || (player.song.id == null && !player.song.url)) return
    const song = sanitizePersistedSong(player.song)
    try {
        localStorage.setItem(
            `last-playback:${id}`,
            JSON.stringify({
                song,
                mode: player.mode,
                queue: player.queue.map(sanitizePersistedSong).filter(Boolean),
                currentTime: player.currentTime,
                duration: player.duration,
                volume: player.volume,
                isMuted: player.isMuted
            })
        )
    } catch {}
}

/** 统一派发播放请求；保留歌曲的全部元数据，由 PlayerBar 统一取址并执行播放。 */
export function trackKey(song) {
    return String(song.id ?? song.songId ?? song.url)
}

export function setQueue(song, queue) {
    const playable = new Map()
    for (const track of Array.isArray(queue) ? queue : []) {
        if (track && (track.id != null || track.songId != null || track.url)) {
            playable.set(trackKey(track), { ...track })
        }
    }
    if (song && (song.id != null || song.songId != null || song.url)) {
        playable.set(trackKey(song), { ...song })
    }
    player.queue = [...playable.values()]
}

export function requestPlaySong(song, queue) {
    if (!song || (song.id == null && song.songId == null && !song.url)) return false
    window.dispatchEvent(new CustomEvent('play-song', { detail: { song, queue } }))
    return true
}
