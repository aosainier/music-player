<template>
    <div class="player-bar">
        <!-- 进度条：hover 预览 + 拖动 seek，tooltip 显示 xx:xx / xx:xx -->
        <div
            ref="progressBar"
            class="top-progress"
            :class="{ active: showProgressTime || isScrubbing }"
            @mouseenter="handleProgressMouseEnter"
            @mousemove="handleProgressMouseMove"
            @mouseleave="handleProgressMouseLeave"
            @mousedown="startScrub"
        >
            <div class="progress-track"></div>
            <div
                v-if="showPreview"
                class="progress-preview"
                :style="{ width: previewPercent + '%' }"
            ></div>
            <div class="progress-fill" :style="{ width: playPercent + '%' }"></div>
            <div v-if="duration" class="progress-dot" :style="{ left: dotPercent + '%' }"></div>

            <div
                v-if="showTooltip"
                class="progress-time-tooltip"
                :style="{ left: tooltipX + 'px' }"
            >
                {{ formatTime(tooltipTime) }} / {{ formatTime(duration) }}
            </div>
        </div>

        <!-- 歌曲信息 -->
        <div class="song-info" title="点击打开歌词" @click="openLyric">
            <img :src="currentSong.cover" :alt="currentSong.name" @error="handleCoverError" />
            <div class="song-text">
                <div class="song-name">{{ currentSong.name }}</div>
                <div class="artist">{{ currentSong.artist }}</div>
                <div v-if="currentSong.composer" class="composer">
                    作曲：{{ currentSong.composer }}
                </div>
                <div v-if="currentSong.album" class="album">{{ currentSong.album }}</div>
                <div v-if="audioError" class="audio-error" role="alert" :title="audioError">
                    {{ audioError }}
                </div>
            </div>
        </div>

        <!-- 喜欢 + 评论入口（评论打开主界面评论面板） -->
        <div class="song-stats">
            <button
                class="stat-button"
                :class="{ liked: songLiked, 'state-pending': !likeReady }"
                :disabled="songLikeBusy"
                :title="songLiked ? '取消喜欢' : '喜欢'"
                @click="toggleSongLike"
            >
                <svg
                    width="24"
                    height="24"
                    viewBox="0 0 24 24"
                    :fill="songLiked ? 'currentColor' : 'none'"
                    stroke="currentColor"
                    stroke-width="1.5"
                    stroke-linecap="round"
                    stroke-linejoin="round"
                    aria-hidden="true"
                >
                    <path
                        d="M20.8 4.6a5.5 5.5 0 0 0-7.8 0L12 5.7l-1.1-1.1a5.5 5.5 0 0 0-7.8 7.8L12 21l8.8-8.6a5.5 5.5 0 0 0 0-7.8Z"
                    />
                </svg>
            </button>
            <button
                class="stat-button"
                :disabled="!currentSong.id"
                title="歌曲评论"
                aria-label="打开歌曲评论"
                @click="openComments"
            >
                <svg
                    width="24"
                    height="24"
                    viewBox="0 0 24 24"
                    fill="none"
                    stroke="currentColor"
                    stroke-width="1.5"
                >
                    <path d="M20 11.5a8 8 0 0 1-8 8H5l-3 2v-10a9 9 0 0 1 18 0Z" />
                    <path d="M7 9h9M7 13h6" />
                </svg>
                <span v-if="commentCount != null">{{ formatCount(commentCount) }}</span>
            </button>
        </div>

        <!-- 播放控制 -->
        <div class="player">
            <div class="controls">
                <PlaybackMode v-if="!roomPlayback" />
                <button
                    class="control-button"
                    :disabled="roomPlayback ? !canControlRoom : player.queue.length < 2"
                    @click="previous"
                    title="上一首"
                >
                    <PlaybackIcon name="previous" />
                </button>
                <button class="play" :disabled="roomPlayback && !canControlRoom" @click="togglePlay" title="播放 / 暂停">
                    <PlaybackIcon :name="isPlaying ? 'pause' : 'play'" />
                </button>
                <button
                    class="control-button"
                    :disabled="roomPlayback ? !canControlRoom : player.queue.length < 2"
                    @click="next"
                    title="下一首"
                >
                    <PlaybackIcon name="next" />
                </button>
            </div>
        </div>

        <!-- 右侧操作 -->
        <div class="actions">
            <span v-if="currentSong.id != null || resolvedPlayUrl" class="playback-time">
                {{ formatTime(currentTime) }} / {{ formatTime(duration) }}
            </span>
            <VolumeControl />
            <button class="action-button" title="播放列表">☰</button>
        </div>

        <audio
            :volume="player.volume"
            :muted="player.isMuted"
            ref="audio"
            :src="resolvedPlayUrl"
            @timeupdate="updateTime"
            @loadedmetadata="loaded"
            @play="handlePlay"
            @playing="handlePlaying"
            @waiting="stopPlaybackReport"
            @seeking="handleSeeking"
            @seeked="handleSeeked"
            @pause="handlePause"
            @ended="handleEnded"
            @error="handleAudioError"
        ></audio>
    </div>
</template>

<script setup>
import { ref, computed, nextTick, onMounted, onBeforeUnmount, onUnmounted, watch } from 'vue'
import { ElMessage } from 'element-plus'
import defaultCover from '../assets/default.jpg'
import VolumeControl from './VolumeControl.vue'
import PlaybackMode from './PlaybackMode.vue'
import PlaybackIcon from './PlaybackIcon.vue'
import { commentCounts, setCommentCount } from '../utils/commentCounts'
import { recordRecent } from '../utils/musicLibrary'
import { reportPlay, reportPlayProgress, getCommentCount, getLikedSongs, getSongPlayUrl } from '../api/song'
import { currentSession } from '../api/sessionRefresh'
import { useSongLike } from '../composables/useSongLike'
import { formatCount } from '../utils/format'
import { handleCoverError } from '../utils/cover'
import { createPlayReportTracker, registerPlaybackFlush } from '../utils/playReport'
import { getSongKey } from '../utils/song'
import { createPlaybackUrlManager, isLocalMetadataUrl } from '../utils/playbackUrlManager'
import { roomPlayback, shouldSyncRoomPosition } from '../utils/roomPlayback'
import {
    player,
    setSong,
    setResolvedPlayUrl,
    setCurrentTime,
    setDuration,
    setPlaying,
    setAudioError,
    markAudioRecovered,
    loadLocalMetadata,
    restorePlayback,
    savePlayback,
    setQueue,
    trackKey
} from '../utils/player'

restorePlayback()
let resumeTime = player.currentTime
let lastSavedAt = 0
watch(
    () => [player.song, player.isPlaying, player.volume, player.isMuted, player.mode, player.queue],
    savePlayback,
    {
        deep: true
    }
)
watch(
    () => player.currentTime,
    () => {
        if (Date.now() - lastSavedAt > 2000) {
            savePlayback()
            lastSavedAt = Date.now()
        }
    }
)

const emit = defineEmits(['open-lyric', 'open-comments'])
const audio = ref(null)
const canControlRoom = computed(() => roomPlayback.value?.isHost && roomPlayback.value?.connected)

// 直接使用全局 player 状态
const currentSong = computed(() => player.song)
const resolvedPlayUrl = computed(() => player.playUrl)
const isPlaying = computed(() => player.isPlaying)
const currentTime = computed(() => player.currentTime)
const duration = computed(() => player.duration)
const audioError = computed(() => player.audioError)
const playbackSession = currentSession()
const playbackReport = createPlayReportTracker(
    (report) => reportPlay(report, playbackSession),
    undefined,
    (report) => reportPlayProgress(report, playbackSession)
)
const urlManager = createPlaybackUrlManager({ fetchPlayUrl: getSongPlayUrl })
let mediaPlaying = false
const getReportSongId = (song = currentSong.value) => song.id ?? song.songId

// 喜欢 + 评论计数（与全屏歌词页同源，爱心一处切换两处同步）
const {
    liked: songLiked,
    ready: likeReady,
    likeCount: songLikeCount,
    busy: songLikeBusy,
    toggle: toggleSongLike
} = useSongLike(() => currentSong.value)

const commentCount = computed(() => commentCounts[String(currentSong.value?.id)])
watch(
    () => currentSong.value?.id,
    async (id) => {
        if (!id) return
        try {
            const previous = commentCounts[String(id)]
            const count = await getCommentCount(id)
            if (commentCounts[String(id)] === previous) setCommentCount(id, count)
        } catch {
            /* 徽标拉取失败静默为 0 */
        }
    },
    { immediate: true }
)

const openComments = () => {
    if (!currentSong.value.id) return
    emit('open-comments', { ...currentSong.value })
}

// 进度条 hover / 拖动
const progressBar = ref(null)
const showProgressTime = ref(false)
const isScrubbing = ref(false)
const hoverRatio = ref(0)

const playPercent = computed(() =>
    duration.value > 0 ? Math.min(100, Math.max(0, (currentTime.value / duration.value) * 100)) : 0
)
// hover 或拖动时显示预览位置，否则只显示播放进度
const showPreview = computed(
    () => duration.value > 0 && (showProgressTime.value || isScrubbing.value)
)
const previewPercent = computed(() => Math.min(100, Math.max(0, hoverRatio.value * 100)))
const dotPercent = computed(() => (showPreview.value ? previewPercent.value : playPercent.value))
const showTooltip = computed(
    () => duration.value > 0 && (showProgressTime.value || isScrubbing.value)
)
const tooltipTime = computed(() => hoverRatio.value * (duration.value || 0))
const tooltipX = computed(() => {
    if (!progressBar.value || !duration.value) return 0
    const w = progressBar.value.clientWidth
    return Math.min(Math.max(hoverRatio.value * w, 48), w - 48)
})

const ratioFromEvent = (event) => {
    const rect = progressBar.value.getBoundingClientRect()
    return Math.min(1, Math.max(0, (event.clientX - rect.left) / rect.width))
}

const seekToRatio = (ratio) => {
    if (!audio.value || !duration.value) return
    const t = ratio * duration.value
    audio.value.currentTime = t
    setCurrentTime(t)
}

const handleProgressMouseEnter = () => {
    if (duration.value) showProgressTime.value = true
}

const handleProgressMouseLeave = () => {
    if (!isScrubbing.value) showProgressTime.value = false
}

const handleProgressMouseMove = (event) => {
    if (!duration.value || !progressBar.value) return
    hoverRatio.value = ratioFromEvent(event)
    showProgressTime.value = true
    if (isScrubbing.value && !roomPlayback.value) seekToRatio(hoverRatio.value)
}

const startScrub = (event) => {
    if (!duration.value || !progressBar.value || (roomPlayback.value && !canControlRoom.value)) return
    suspendPlaybackReport()
    isScrubbing.value = true
    hoverRatio.value = ratioFromEvent(event)
    if (!roomPlayback.value) seekToRatio(hoverRatio.value)
    window.addEventListener('mousemove', handleProgressMouseMove)
    window.addEventListener('mouseup', stopScrub)
    window.addEventListener('blur', stopScrub)
}

const stopScrub = (event) => {
    if (event?.type === 'mouseup' && isScrubbing.value && canControlRoom.value) {
        roomPlayback.value.seek(hoverRatio.value * duration.value)
    }
    isScrubbing.value = false
    showProgressTime.value = false
    window.removeEventListener('mousemove', handleProgressMouseMove)
    window.removeEventListener('mouseup', stopScrub)
    window.removeEventListener('blur', stopScrub)
    resumePlaybackReport()
}

let playVersion = 0
let pendingNoticeVersion = 0
let reportedErrorVersion = 0

const playNewSong = (event) => {
    const song = event.detail?.song ?? event.detail
    if (!song || (song.id == null && song.songId == null && !song.url)) {
        ElMessage.error('当前歌曲缺少音频地址，无法播放')
        return
    }
    if (roomPlayback.value) {
        const queued = roomPlayback.value.snapshot.queue.find((track) => trackKey(track) === trackKey(song))
        if (canControlRoom.value && queued) {
            roomPlayback.value.play(queued)
        } else {
            ElMessage.info('请在一起听歌页面选择房间队列中的歌曲')
        }
        return
    }
    setQueue(song, event.detail.queue)
    playTrack(song, true)
}

const reportMissingOrInvalidAudio = (version = playVersion, customMessage = '') => {
    stopPlaybackReport()
    setPlaying(false)
    notifyPlayState(false)
    pendingNoticeVersion = 0
    const msg =
        customMessage || `音频加载失败，请确认音频文件已就绪（${currentSong.value.name || '当前歌曲'}）`
    setAudioError(msg)
    if (reportedErrorVersion !== version) {
        reportedErrorVersion = version
        ElMessage.error(msg)
    }
}

const handleAudioError = async () => {
    if (!resolvedPlayUrl.value) return
    const version = playVersion
    const savedTime = Math.max(audio.value?.currentTime || 0, player.currentTime || 0)
    const shouldResumePlay = player.isPlaying || Boolean(audio.value && !audio.value.paused)
    stopPlaybackReport()

    try {
        const refreshed = await urlManager.refreshAfterError(currentSong.value, player)
        if (refreshed.stale || version !== playVersion) return
        if (!refreshed.skipped) {
            resumeTime = savedTime
            setResolvedPlayUrl(refreshed)
            await nextTick()
            if (version !== playVersion || !audio.value) return
            audio.value.load()
            if (shouldResumePlay) {
                try {
                    await audio.value.play()
                } catch (err) {
                    if (version !== playVersion || err?.name === 'AbortError') return
                    if (err?.name === 'NotAllowedError') {
                        setPlaying(false)
                        return
                    }
                    reportMissingOrInvalidAudio(version)
                }
            }
            return
        }
        reportMissingOrInvalidAudio(version)
    } catch (error) {
        if (version !== playVersion) return
        reportMissingOrInvalidAudio(version, error?.response?.data?.message || error?.message)
    }
}

const playTrack = async (song, announce = false, autoplay = true) => {
    stopPlaybackReport()
    if (isScrubbing.value) stopScrub()
    playbackReport.reset(getReportSongId(song))
    const version = ++playVersion
    if (announce) pendingNoticeVersion = version
    reportedErrorVersion = 0
    const sameTrackRecovery =
        trackKey(player.song) === trackKey(song) &&
        Boolean(player.audioError || audio.value?.error)

    resumeTime = 0

    setSong({
        ...song,
        id: song.id ?? song.songId ?? null,
        name: song.name || '读取歌曲信息中...',
        artist: song.artist || song.singer || '未知歌手',
        album: song.album || '未知专辑',
        cover: song.cover || defaultCover
    })

    setCurrentTime(0)
    setDuration(0)
    setPlaying(false)
    setAudioError('')
    hoverRatio.value = 0
    showProgressTime.value = false

    let resolved
    try {
        resolved = await urlManager.resolveForTrack(song)
    } catch (error) {
        if (version !== playVersion) return
        reportMissingOrInvalidAudio(version, error?.response?.data?.message || error?.message)
        return
    }
    if (resolved.stale || version !== playVersion || !audio.value) return

    setResolvedPlayUrl(resolved)

    // 仅对本地静态音频读取 ID3 标签，避免拉取大体积远端 MinIO 文件
    if (isLocalMetadataUrl(resolved.url, resolved.temporary)) {
        loadLocalMetadata(resolved.url)
    }

    // 等 Vue 把新 url 刷进 <audio :src> 再加载，否则 src 还是旧值（首次为空串），
    // load()/play() 会静默失败，表现为"点了没反应"
    await nextTick()
    if (version !== playVersion || !audio.value) return
    audio.value.load()
    if (!autoplay) return

    try {
        await audio.value.play()
        if (version === playVersion && !audio.value?.error) {
            setAudioError('')
            if (pendingNoticeVersion === playVersion) {
                pendingNoticeVersion = 0
                ElMessage.success(`正在播放：${currentSong.value.name || '当前歌曲'}`)
            }
            if (sameTrackRecovery) {
                markAudioRecovered()
            }
        }
    } catch (err) {
        if (version !== playVersion || err?.name === 'AbortError') return
        if (err?.name === 'NotAllowedError') {
            pendingNoticeVersion = 0
            setPlaying(false)
            return
        }
        reportMissingOrInvalidAudio(version)
    }
}

/** 广播播放状态给首页等处的歌曲行（▶/⏸ 图标同步） */
const notifyPlayState = (playing) => {
    window.dispatchEvent(
        new CustomEvent('play-state-change', {
            detail: { songKey: getSongKey(player.song), playing }
        })
    )
}

const handlePlay = () => {
    if (audio.value?.error) return
    recordRecent(player.song)
    setAudioError('')
    setPlaying(true)
    notifyPlayState(true)
}

const resumePlaybackReport = () => {
    const media = audio.value
    if (mediaPlaying && media && !media.paused && !media.ended && !media.seeking && !isScrubbing.value) {
        playbackReport.resume(getReportSongId(), media.currentTime)
    }
}

const suspendPlaybackReport = () => {
    const media = audio.value
    if (media && !media.seeking) {
        playbackReport.suspend(media.currentTime, media.duration)
    } else {
        playbackReport.suspend()
    }
}

const stopPlaybackReport = () => {
    mediaPlaying = false
    suspendPlaybackReport()
}

const handlePlaying = () => {
    urlManager.markPlaybackHealthy()
    mediaPlaying = true
    resumePlaybackReport()
}

const handleSeeking = () => {
    // 此时 currentTime 已经跳转，只丢弃旧的计时起点。
    playbackReport.suspend()
}

const handleSeeked = () => {
    const media = audio.value
    if (media && !media.paused && !media.ended && media.readyState >= HTMLMediaElement.HAVE_FUTURE_DATA) {
        handlePlaying()
    }
}

const handlePause = () => {
    stopPlaybackReport()
    setPlaying(false)
    notifyPlayState(false)
}
const handleTogglePlay = () => togglePlay()

const togglePlay = () => {
    if (roomPlayback.value) {
        if (canControlRoom.value) roomPlayback.value.toggle()
        return
    }
    return toggleLocalPlay()
}

const toggleLocalPlay = async (roomTarget = null) => {
    if (!audio.value || (currentSong.value.id == null && !resolvedPlayUrl.value)) return

    if (audio.value.paused) {
        const version = ++playVersion
        reportedErrorVersion = 0
        const recovering = Boolean(player.audioError || audio.value.error)
        const needsRefresh =
            urlManager.shouldRefreshBeforePlay(currentSong.value, player) || recovering
        if (audio.value.ended) {
            stopPlaybackReport()
            playbackReport.reset(getReportSongId())
            resumeTime = 0
        }
        if (needsRefresh) {
            resumeTime = audio.value.ended
                ? 0
                : audio.value.currentTime || resumeTime || player.currentTime || 0
            setAudioError('')
            let resolved
            try {
                resolved = await urlManager.resolveForTrack(currentSong.value, { resetRetry: true })
            } catch (error) {
                if (version !== playVersion) return
                reportMissingOrInvalidAudio(
                    version,
                    error?.response?.data?.message || error?.message
                )
                return
            }
            if (resolved.stale || version !== playVersion || !audio.value) return
            setResolvedPlayUrl(resolved)
            await nextTick()
            if (version !== playVersion || !audio.value) return
            audio.value.load()
        }
        if (roomTarget && (!roomPlayback.value?.snapshot.playing ||
            trackKey(roomPlayback.value.song ?? {}) !== trackKey(currentSong.value))) return
        try {
            await audio.value.play()
            if (version === playVersion && !audio.value?.error) {
                setAudioError('')
                if (recovering) {
                    if (isLocalMetadataUrl(player.playUrl, player.playUrlTemporary)) {
                        loadLocalMetadata(player.playUrl)
                    }
                    markAudioRecovered()
                }
            }
        } catch (err) {
            if (version !== playVersion || err?.name === 'AbortError') return
            if (err?.name === 'NotAllowedError') {
                setPlaying(false)
                return
            }
            reportMissingOrInvalidAudio(version)
        }
        return
    }

    stopPlaybackReport()
    audio.value.pause()
}

const updateTime = () => {
    const media = audio.value
    if (!media) return
    setCurrentTime(media.currentTime)
    if (media.seeking) {
        playbackReport.suspend()
    } else if (mediaPlaying && !isScrubbing.value) {
        playbackReport.sample(media.currentTime, media.duration)
    }
}

const loaded = () => {
    if (!audio.value) return
    setDuration(audio.value.duration)
    const room = roomPlayback.value
    if ((room?.song || resumeTime > 0) && Number.isFinite(audio.value.duration)) {
        const restored = room?.song && trackKey(room.song) === trackKey(currentSong.value)
            ? Math.min(room.position(), audio.value.duration)
            : resumeTime < audio.value.duration ? resumeTime : 0
        suspendPlaybackReport()
        audio.value.currentTime = restored
        setCurrentTime(restored)
        resumeTime = 0
    }
}

const handleEnded = () => {
    stopPlaybackReport()
    playbackReport.reset(null)
    setPlaying(false)
    setCurrentTime(0)
    if (roomPlayback.value) {
        if (canControlRoom.value && roomPlayback.value.snapshot.playing) roomPlayback.value.step(1, true)
        return
    }
    changeTrack(1, true)
}

let changeVersion = 0
async function changeTrack(direction, ended = false) {
    const change = ++changeVersion
    const version = playVersion
    const { queue, mode, song } = player
    if (ended && mode === 'repeat') {
        await playTrack(song)
        return
    }
    if (queue.length < 2) return

    const current = queue.findIndex((track) => trackKey(track) === trackKey(song))
    if (current < 0) return
    if (mode === 'shuffle' || mode === 'heart') {
        const candidates = queue.filter((track) => trackKey(track) !== trackKey(song))
        let pool = candidates
        if (mode === 'heart') {
            try {
                const liked = new Set((await getLikedSongs()).map(trackKey))
                const favorites = candidates.filter((track) => liked.has(trackKey(track)))
                pool = [...candidates, ...favorites, ...favorites]
            } catch {
                // 收藏暂时不可用时，仍可在当前队列内随机切歌。
            }
        }
        if (change !== changeVersion || version !== playVersion || mode !== player.mode || roomPlayback.value) return
        await playTrack(pool[Math.floor(Math.random() * pool.length)])
        return
    }

    const target = current + direction
    if (ended && target >= queue.length) return
    await playTrack(queue[(target + queue.length) % queue.length])
}

const stepTrack = (direction) => {
    if (roomPlayback.value) {
        if (canControlRoom.value) roomPlayback.value.step(direction)
        return
    }
    return changeTrack(direction)
}
const previous = () => stepTrack(-1)
const next = () => stepTrack(1)

const openLyric = () => {
    emit('open-lyric', { ...currentSong.value })
}

const formatTime = (time) => {
    if (!time || !Number.isFinite(time)) return '00:00'

    const minutes = Math.floor(time / 60)
    const seconds = Math.floor(time % 60)
    return `${String(minutes).padStart(2, '0')}:${String(seconds).padStart(2, '0')}`
}

const flushPlayback = () => {
    updateTime()
    playbackReport.flush()
}

const handlePageHide = () => {
    flushPlayback()
    savePlayback()
}

const unregisterPlaybackFlush = registerPlaybackFlush(flushPlayback)
onBeforeUnmount(unregisterPlaybackFlush)

onMounted(() => {
    window.addEventListener('pagehide', handlePageHide)
    if (isLocalMetadataUrl(player.playUrl, player.playUrlTemporary)) {
        loadLocalMetadata(player.playUrl)
    }
    window.addEventListener('play-song', playNewSong)
    window.addEventListener('previous-song', previous)
    window.addEventListener('next-song', next)
    window.addEventListener('toggle-play', handleTogglePlay)
    window.addEventListener('seek-audio', handleSeekAudio)
})

onBeforeUnmount(stopPlaybackReport)

onUnmounted(() => {
    savePlayback()
    urlManager.cancel()
    window.removeEventListener('pagehide', handlePageHide)
    ++playVersion
    window.removeEventListener('play-song', playNewSong)
    window.removeEventListener('previous-song', previous)
    window.removeEventListener('next-song', next)
    window.removeEventListener('toggle-play', handleTogglePlay)
    window.removeEventListener('seek-audio', handleSeekAudio)
    window.removeEventListener('mousemove', handleProgressMouseMove)
    window.removeEventListener('mouseup', stopScrub)
    window.removeEventListener('blur', stopScrub)
})

const handleSeekAudio = (event) => {
    if (!audio.value) return

    const time = Number(event.detail?.time)

    if (!Number.isFinite(time)) return

    const maxTime = duration.value || audio.value.duration

    if (!maxTime) return

    const targetTime = Math.max(0, Math.min(time, maxTime))
    if (roomPlayback.value) {
        if (canControlRoom.value) roomPlayback.value.seek(targetTime, event.detail?.play)
        return
    }

    if (targetTime !== audio.value.currentTime) {
        suspendPlaybackReport()
        audio.value.currentTime = targetTime
    }
    if (event.detail?.play && audio.value.paused) togglePlay()

    // 立即同步全局状态
    setCurrentTime(targetTime)
}

let syncingRoom = false
let appliedRoom = null
let lastRoomPlayback = ''
let lastRoomQueue = null

async function syncRoomAudio() {
    if (syncingRoom || !audio.value) return
    syncingRoom = true
    try {
        while (roomPlayback.value && roomPlayback.value !== appliedRoom) {
            const target = roomPlayback.value
            const { snapshot, song } = target
            appliedRoom = target
            if (snapshot.queue !== lastRoomQueue) {
                setQueue(song, snapshot.queue)
                lastRoomQueue = snapshot.queue
            }
            if (!song) {
                ++playVersion
                audio.value.pause()
                continue
            }
            const fingerprint = JSON.stringify([snapshot.code, snapshot.songId, snapshot.playing, snapshot.position, snapshot.updatedAt])
            const playbackChanged = fingerprint !== lastRoomPlayback
            if (trackKey(song) !== trackKey(player.song) || !player.playUrl) {
                audio.value.pause()
                await playTrack(song, false, false)
            }
            if (!roomPlayback.value || !audio.value || !player.playUrl) continue
            if (roomPlayback.value !== target) continue
            lastRoomPlayback = fingerprint

            const media = audio.value
            const expected = target.position()
            const seekTarget = Number.isFinite(media.duration) ? Math.min(expected, media.duration) : expected
            if (Number.isFinite(media.duration)) {
                if (shouldSyncRoomPosition(media.currentTime, seekTarget, playbackChanged || target.force)) {
                    suspendPlaybackReport()
                    media.currentTime = seekTarget
                    setCurrentTime(seekTarget)
                }
            } else {
                resumeTime = seekTarget
            }
            if (!snapshot.playing) {
                media.pause()
            } else if (media.paused && (playbackChanged || target.force) &&
                (!Number.isFinite(media.duration) || seekTarget < media.duration)) {
                toggleLocalPlay(target)
            }
        }
    } finally {
        syncingRoom = false
    }
}

watch(roomPlayback, (target, previous) => {
    if (!target) {
        ++playVersion
        urlManager.cancel()
        audio.value?.pause()
        appliedRoom = null
        lastRoomPlayback = ''
        lastRoomQueue = null
    } else {
        if (!previous) {
            ++playVersion
            urlManager.cancel()
            audio.value?.pause()
        }
        syncRoomAudio()
    }
}, { flush: 'sync' })
</script>

<style scoped>
.state-pending svg {
    visibility: hidden;
}

.stat-button svg {
    width: 24px;
    height: 24px;
    flex-shrink: 0;
}

.player-bar {
    position: fixed;
    left: 0;
    right: 0;
    bottom: 0;
    z-index: 9999;
    height: 75px;
    display: flex;
    align-items: center;
    padding: 0 35px;
    box-sizing: border-box;
    background: #fff;
    border-top: 1px solid #eee;
    box-shadow: 0 -3px 15px rgba(0, 0, 0, 0.05);
}

/* 进度条（网易云式：hover 变粗 + 预览 + 时间 tooltip） */
.top-progress {
    position: absolute;
    top: -9px;
    left: 0;
    right: 0;
    height: 21px;
    display: flex;
    align-items: center;
    cursor: pointer;
    z-index: 20;
}

.progress-track {
    position: absolute;
    left: 0;
    right: 0;
    height: 3px;
    background: #e5e5e5;
    transition: height 0.15s ease;
}

.top-progress.active .progress-track {
    height: 6px;
}

.progress-fill,
.progress-preview {
    position: absolute;
    left: 0;
    height: 3px;
    pointer-events: none;
    transition: height 0.15s ease;
}

.top-progress.active .progress-fill,
.top-progress.active .progress-preview {
    height: 6px;
}

.progress-fill {
    background: #f12727;
    z-index: 2;
}

.progress-preview {
    background: rgba(241, 39, 39, 0.3);
    z-index: 1;
}

.progress-dot {
    position: absolute;
    top: 50%;
    width: 12px;
    height: 12px;
    border-radius: 50%;
    background: #fff;
    border: 1px solid #ddd;
    box-sizing: border-box;
    box-shadow: 0 1px 4px rgba(0, 0, 0, 0.2);
    transform: translate(-50%, -50%) scale(0.6);
    opacity: 0;
    z-index: 6;
    pointer-events: none;
    transition:
        opacity 0.15s ease,
        transform 0.15s ease;
}

.top-progress.active .progress-dot {
    opacity: 1;
    transform: translate(-50%, -50%) scale(1);
}

.progress-time-tooltip {
    position: absolute;
    bottom: 22px;
    min-width: 96px;
    padding: 5px 12px;
    border-radius: 12px;
    box-sizing: border-box;
    background: rgba(0, 0, 0, 0.85);
    color: #fff;
    font-size: 12px;
    line-height: 18px;
    text-align: center;
    white-space: nowrap;
    transform: translateX(-50%);
    z-index: 30;
    pointer-events: none;
}

/* 歌曲信息 */
.song-info {
    width: auto;
    max-width: 230px;
    display: flex;
    align-items: center;
    flex-shrink: 1;
    min-width: 0;
    cursor: pointer;
    padding: 4px 8px;
    margin-left: -8px;
    border-radius: 8px;
}

.song-info img {
    width: 52px;
    height: 52px;
    flex-shrink: 0;
    object-fit: cover;
    border-radius: 50%;
}

.song-text {
    min-width: 0;
    margin-left: 12px;
    max-width: 150px;
}

.song-name,
.album {
    overflow: hidden;
    white-space: nowrap;
    text-overflow: ellipsis;
}

.song-name {
    margin-bottom: 5px;
    color: #333;
    font-size: 14px;
}

.artist {
    overflow: hidden;
    white-space: nowrap;
    text-overflow: ellipsis;
    color: #999;
    font-size: 12px;
}

.composer {
    margin-top: 3px;
    color: #bbb;
    font-size: 11px;
}

.album {
    margin-top: 3px;
    color: #bbb;
    font-size: 11px;
}

.audio-error {
    margin-top: 3px;
    color: #f12727;
    font-size: 11px;
    overflow: hidden;
    white-space: nowrap;
    text-overflow: ellipsis;
}

/* 播放控制 */
.player {
    flex: 1;
    max-width: 700px;
    display: flex;
    justify-content: center;
    margin: 0 auto;
}

.controls {
    display: flex;
    align-items: center;
    gap: 22px;
}

.control-button,
.action-button,
.controls .play {
    display: flex;
    align-items: center;
    justify-content: center;
    border: none;
    cursor: pointer;
    font-size: 18px;
}

.control-button,
.action-button {
    background: transparent;
    transition:
        color 0.2s,
        transform 0.2s;
}

.control-button {
    width: 32px;
    height: 32px;
    padding: 0;
    color: #555;
}

.action-button {
    padding: 5px;
    color: #777;
}

.control-button:hover,
.action-button:hover {
    color: #333;
}

.control-button:hover,
.action-button:hover,
.controls .play:hover {
    transform: none;
}

.controls .play {
    width: 42px;
    height: 42px;
    padding: 0;
    border-radius: 50%;
    background: #f12727;
    color: #fff;
    transition:
        transform 0.2s,
        background 0.2s;
}

.controls .play:hover {
    background: #e51f1f;
}

/* 右侧操作 */
.actions {
    width: 240px;
    display: flex;
    align-items: center;
    justify-content: flex-end;
    gap: 16px;
    flex-shrink: 0;
}

.playback-time {
    color: #888;
    font-size: 12px;
    font-variant-numeric: tabular-nums;
    white-space: nowrap;
}

audio {
    display: none;
}

/* 响应式 */
@media (max-width: 900px) {
    .player-bar {
        padding: 0 20px;
    }

    .song-info {
        width: auto;
        max-width: 190px;
    }

    .actions {
        width: 120px;
        gap: 10px;
    }

    .player {
        max-width: 500px;
    }
}

@media (max-width: 700px) {
    .song-info {
        width: auto;
        max-width: 150px;
    }

    .song-info img {
        width: 45px;
        height: 45px;
    }

    .actions {
        width: auto;
    }

    .actions .action-button {
        display: none;
    }

    .controls {
        gap: 15px;
    }
}

/* 喜欢 + 评论入口（歌曲信息与播放控制之间） */
.song-stats {
    display: flex;
    align-items: center;
    gap: 16px;
    margin-left: 16px;
    flex-shrink: 0;
}

.stat-button {
    display: flex;
    align-items: center;
    gap: 5px;
    border: none;
    background: transparent;
    padding: 5px 0;
    color: #777;
    font-size: 17px;
    cursor: pointer;
    transition:
        color 0.2s,
        transform 0.2s;
}

.stat-button:hover {
    color: #333;
    transform: none;
}

.stat-button span {
    font-size: 12px;
    color: #999;
}

.stat-button.liked,
.stat-button.liked span {
    color: #f12727;
}

.stat-button:disabled {
    opacity: 1;
    cursor: default;
    transform: none;
}

@media (max-width: 900px) {
    .song-stats {
        gap: 10px;
        margin-left: 8px;
    }
}

@media (max-width: 700px) {
    .stat-button span {
        display: none;
    }
}
</style>
