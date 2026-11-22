<template>
    <Transition name="lyric-page">
        <div v-if="visible" class="lyric-player">
            <div class="song-page-viewport">
                <div
                    class="lyric-pane"
                    :class="{ 'show-comments': commentsOpen }"
                    :inert="commentsOpen"
                >
                    <!-- 顶部 -->
                    <div class="lyric-header">
                        <button class="back-button" @click="close">
                            <span>⌄</span>
                        </button>

                        <div class="header-song">
                            <div class="header-song-name">
                                {{ currentSong.name || '未知歌曲' }}
                            </div>
                            <div class="header-song-info">
                                <span>专辑：{{ currentSong.album || '未知专辑' }}</span>
                                <span>歌手：{{ currentSong.artist || '未知歌手' }}</span>
                                <span>来源：搜索页</span>
                            </div>
                        </div>

                        <div class="header-actions">
                            <span>播放器模式</span>
                            <span>⛶</span>
                            <span>−</span>
                            <span>□</span>
                            <span class="close-button" @click="close">×</span>
                        </div>
                    </div>

                    <!-- 主体 -->
                    <div class="lyric-content">
                        <!-- 左侧唱片 -->
                        <div class="record-area">
                            <div class="record-wrapper">
                                <svg
                                    class="needle"
                                    :class="{ playing: isPlaying }"
                                    viewBox="0 0 220 170"
                                    aria-hidden="true"
                                >
                                    <circle
                                        cx="18"
                                        cy="18"
                                        r="16"
                                        fill="#292a28"
                                        stroke="#ffffff18"
                                    />
                                    <path
                                        d="M18 18 C25 53 34 86 46 106 Q57 119 86 143"
                                        fill="none"
                                        stroke="#e8e8e5"
                                        stroke-width="6"
                                        stroke-linecap="round"
                                    />
                                    <circle cx="18" cy="18" r="9" fill="#fafaf8" />
                                    <circle cx="18" cy="18" r="3.5" fill="#c5c5c2" />
                                    <g transform="translate(84 141) rotate(42)">
                                        <rect
                                            x="-9"
                                            y="-4"
                                            width="29"
                                            height="8"
                                            rx="2"
                                            fill="#dddeda"
                                        />
                                        <rect
                                            x="13"
                                            y="-7"
                                            width="15"
                                            height="14"
                                            rx="3"
                                            fill="#fafaf8"
                                        />
                                        <path
                                            d="M16 0h8"
                                            stroke="#cccec9"
                                            stroke-width="1.5"
                                            stroke-linecap="round"
                                        />
                                    </g>
                                </svg>

                                <div class="record" :class="{ playing: isPlaying }">
                                    <div class="record-lines"></div>
                                    <div class="record-cover">
                                        <img :src="currentSong.cover" :alt="currentSong.name" />
                                    </div>
                                </div>
                            </div>
                        </div>

                        <!-- 右侧歌词 -->
                        <div class="lyrics-area">
                            <div class="tabs">
                                <div class="tab active">歌词</div>
                                <div class="tab">百科</div>
                                <div class="tab">相似推荐</div>
                            </div>

                            <div
                                ref="lyricsList"
                                class="lyrics-list"
                                @scroll.passive="updateBrowsedLyric"
                                @wheel.passive="browseLyrics"
                                @mouseleave="endLyricBrowse"
                            >
                                <div
                                    v-for="(line, index) in lyrics"
                                    :key="`${line.start}-${index}`"
                                    class="lyric-line"
                                    :class="{
                                        active: index === activeLyric,
                                        browsing: index === browsedLyric
                                    }"
                                >
                                    <span>{{ line.text }}</span>
                                    <button
                                        v-if="index === browsedLyric && Number.isFinite(line.start)"
                                        class="lyric-time"
                                        type="button"
                                        :aria-label="
                                            '跳转到 ' +
                                            formatTime(Math.max(0, line.start + lyricOffset))
                                        "
                                        @click="jumpToLyric(line.start + lyricOffset)"
                                    >
                                        <span aria-hidden="true">▶</span>
                                        {{ formatTime(Math.max(0, line.start + lyricOffset)) }}
                                    </button>
                                </div>

                                <div v-if="lyricLoading" class="empty-lyrics">歌词加载中...</div>
                                <div v-else-if="lyrics.length === 0" class="empty-lyrics">
                                    {{ lyricError || '暂无歌词' }}
                                </div>
                            </div>
                        </div>
                    </div>
                </div>
                <SongComments
                    :visible="commentsOpen"
                    :song="currentSong"
                    @close="commentsOpen = false"
                    @count="commentCount = $event"
                />
            </div>
            <!-- 底部播放器 -->
            <div class="bottom-bar">
                <div
                    ref="progressBar"
                    class="bottom-progress"
                    @mousedown="startProgressDrag"
                    @mouseenter="showHoverTip = true"
                    @mouseleave="showHoverTip = false"
                    @mousemove="updateHoverTip"
                >
                    <div class="bottom-progress-fill" :style="{ width: progressPercent + '%' }">
                        <div class="progress-dot"></div>
                    </div>
                    <div
                        v-if="duration && (showHoverTip || isDraggingProgress)"
                        class="progress-time-tooltip"
                        :style="{ left: tipX + 'px' }"
                    >
                        {{ formatTime(tipTime) }} / {{ formatTime(duration) }}
                    </div>
                </div>

                <div class="bottom-content">
                    <div class="bottom-song">
                        <img :src="currentSong.cover" :alt="currentSong.name" />
                        <div>
                            <div class="bottom-song-name">
                                {{ currentSong.name || '未知歌曲' }}
                            </div>
                            <div class="bottom-song-singer">
                                {{ currentSong.artist || '未知歌手' }}
                            </div>
                        </div>
                    </div>

                    <div class="song-social">
                        <button
                            class="heart-entry"
                            :class="{ 'is-liked': heartLiked, 'state-pending': !heartReady }"
                            :aria-pressed="heartLiked"
                            :title="heartLiked ? '取消喜欢' : '喜欢'"
                            @click="toggleCurrentFavorite"
                        >
                            <svg
                                width="24"
                                height="24"
                                viewBox="0 0 24 24"
                                fill="none"
                                stroke="currentColor"
                                stroke-width="1.5"
                                stroke-linecap="round"
                                stroke-linejoin="round"
                            >
                                <path
                                    d="M20.8 4.6a5.5 5.5 0 0 0-7.8 0L12 5.7l-1.1-1.1a5.5 5.5 0 0 0-7.8 7.8L12 21l8.8-8.6a5.5 5.5 0 0 0 0-7.8Z"
                                />
                            </svg>
                        </button>
                        <button
                            class="comment-entry"
                            :class="{ selected: commentsOpen }"
                            :disabled="!currentSong.id"
                            title="歌曲评论"
                            aria-label="打开歌曲评论"
                            @click="commentsOpen = !commentsOpen"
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
                                <path d="M7 9h9M7 13h6" /></svg
                            ><sup v-if="commentCount">{{
                                commentCount > 9999
                                    ? (commentCount / 10000).toFixed(1) + '万'
                                    : commentCount
                            }}</sup>
                        </button>
                    </div>
                    <div class="bottom-controls">
                        <PlaybackMode />
                        <button
                            :disabled="player.queue.length < 2"
                            title="上一首"
                            @click="previous"
                        >
                            <PlaybackIcon name="previous" />
                        </button>
                        <button class="play-button" @click="togglePlay">
                            <PlaybackIcon :name="isPlaying ? 'pause' : 'play'" />
                        </button>
                        <button :disabled="player.queue.length < 2" title="下一首" @click="next">
                            <PlaybackIcon name="next" />
                        </button>
                        <button>☷</button>
                    </div>

                    <div class="bottom-actions">
                        <span>极高</span>
                        <span>＋</span>
                        <span>词</span>
                        <VolumeControl />
                        <span>•••</span>
                    </div>
                </div>
            </div>
        </div>
    </Transition>
</template>

<script setup>
import { ref, computed, watch, nextTick, onUnmounted } from 'vue'

import SongComments from './SongComments.vue'
import { commentCounts, setCommentCount } from '../utils/commentCounts'
import VolumeControl from './VolumeControl.vue'
import PlaybackMode from './PlaybackMode.vue'
import PlaybackIcon from './PlaybackIcon.vue'
import { useSongLike } from '../composables/useSongLike'
import commentRequest from '../api/request'
const commentsOpen = ref(false)
const commentCount = computed({
    get: () => commentCounts[String(currentSong.value?.id)],
    set: (value) => setCommentCount(currentSong.value?.id, value)
})

import { player, seek } from '../utils/player'
import { fetchLyricWithMeta, findActiveLyricIndex } from '../utils/lyrics'

const props = defineProps({
    visible: {
        type: Boolean,
        default: false
    },
    song: {
        type: Object,
        default: null
    }
})

const emit = defineEmits(['close'])

const currentSong = computed(() => props.song || player.song)

// 爱心（服务端真数据，与迷你播放条同源同步）
const {
    liked: heartLiked,
    ready: heartReady,
    toggle: toggleCurrentFavorite
} = useSongLike(() => currentSong.value)

watch(
    () => [props.visible, currentSong.value.id],
    async ([visible, id]) => {
        if (!visible) {
            commentsOpen.value = false
            return
        }
        if (!id) return
        try {
            const response = await commentRequest.get(`/songs/${encodeURIComponent(id)}/comments`)
            if (
                currentSong.value.id === id &&
                response.data?.success &&
                commentCounts[String(id)] == null
            )
                commentCount.value = response.data.data.total
        } catch {
            /* 面板打开后显示具体加载错误 */
        }
    },
    { immediate: true }
)
const isPlaying = computed(() => player.isPlaying)
const currentTime = computed(() => player.currentTime)
const duration = computed(() => player.duration)

const lyrics = ref([])
const lyricOffset = ref(0)
const lyricLoading = ref(false)
const lyricError = ref('')
let lyricReqId = 0
let lyricPollTimer
const LYRIC_POLL_MS = 5000

function stopLyricPolling() {
    clearTimeout(lyricPollTimer)
    lyricPollTimer = undefined
}

function pollLyric(id, song) {
    lyricPollTimer = setTimeout(async () => {
        if (id !== lyricReqId || !props.visible) return
        try {
            const { lyrics: list, offset, status } = await fetchLyricWithMeta(song)
            if (id !== lyricReqId || !props.visible) return
            if (list.length) {
                lyrics.value = list
                lyricOffset.value = offset
                lyricError.value = ''
                activeLyric.value = findActiveLyricIndex(list, player.currentTime, offset)
                nextTick(() => scrollToActiveLyric(true))
            } else if (status === 'pending' || status === 'running') {
                pollLyric(id, song)
            } else if (status === 'review') {
                lyricError.value = '歌词待复核'
            }
        } catch {
            // 当前页面保留无歌词提示，重新打开时会再次读取。
        }
    }, LYRIC_POLL_MS)
}
const activeLyric = ref(-1)
const browsedLyric = ref(-1)
let browsingLyrics = false
const lyricsList = ref(null)

const progressBar = ref(null)
const isDraggingProgress = ref(false)
const showHoverTip = ref(false)
const hoverRatio = ref(0)

// tooltip 时间：hover/拖动时跟手，平时跟播放进度
const tipTime = computed(() =>
    (showHoverTip.value || isDraggingProgress.value) && duration.value
        ? hoverRatio.value * duration.value
        : currentTime.value
)
const tipX = computed(() => {
    if (!progressBar.value || !duration.value) return 0
    const w = progressBar.value.clientWidth
    const ratio =
        showHoverTip.value || isDraggingProgress.value
            ? hoverRatio.value
            : currentTime.value / duration.value
    return Math.min(Math.max(ratio * w, 52), w - 52)
})

function updateHoverTip(event) {
    if (!progressBar.value || !duration.value) return
    const rect = progressBar.value.getBoundingClientRect()
    hoverRatio.value = Math.min(1, Math.max(0, (event.clientX - rect.left) / rect.width))
}

const progressPercent = computed(() => {
    if (!duration.value || duration.value <= 0) return 0

    return Math.min(100, Math.max(0, (currentTime.value / duration.value) * 100))
})

watch(
    currentTime,
    (time) => {
        const index = findActiveLyricIndex(lyrics.value, time, lyricOffset.value)
        if (index === activeLyric.value) return

        activeLyric.value = index
        scrollToActiveLyric()
    },
    { immediate: true }
)

watch(
    () => currentSong.value?.id ?? currentSong.value?.url,
    () => {
        loadLyrics()
    },
    { immediate: true }
)

watch(
    () => props.visible,
    (visible) => {
        if (visible) {
            loadLyrics()
        } else {
            stopLyricPolling()
            lyricReqId++
            lyricLoading.value = false
        }
    }
)

async function loadLyrics() {
    stopLyricPolling()
    if (!props.visible) return
    browsingLyrics = false
    browsedLyric.value = -1
    const id = ++lyricReqId
    // 还没有真实歌曲（占位“加载中...”）时不发请求，避免刷屏 proxy error
    const song = currentSong.value
    if (
        !song ||
        (!song.id &&
            !song.songId &&
            (!song.name || song.name === '加载中...' || song.name === '未知歌曲'))
    ) {
        lyricLoading.value = false
        lyrics.value = []
        return
    }
    lyricLoading.value = true
    lyricError.value = ''
    lyrics.value = []
    lyricOffset.value = 0
    activeLyric.value = -1
    try {
        // 传整个 song 对象：有 id 走 /songs/{id}/lyric，无 id 走 by-name 兜底
        const { lyrics: list, offset, status } = await fetchLyricWithMeta(song)
        if (id !== lyricReqId) return
        lyrics.value = list
        lyricOffset.value = offset
        if (list.length === 0) {
            lyricError.value = status === 'review' ? '歌词待复核' : '暂时没有歌词'
            if (status === 'pending' || status === 'running') pollLyric(id, song)
        }
        activeLyric.value = findActiveLyricIndex(
            lyrics.value,
            player.currentTime,
            lyricOffset.value
        )
        nextTick(() => {
            scrollToActiveLyric(true)
        })
    } catch (e) {
        if (id !== lyricReqId) return
        lyricError.value = '歌词加载失败'
    } finally {
        if (id === lyricReqId) lyricLoading.value = false
    }
}

function updateBrowsedLyric() {
    const container = lyricsList.value
    if (!container || !browsingLyrics) return
    const center = container.scrollTop + container.clientHeight / 2
    let closest = Infinity
    container.querySelectorAll('.lyric-line').forEach((line, index) => {
        const distance = Math.abs(line.offsetTop + line.offsetHeight / 2 - center)
        if (distance >= closest) return
        closest = distance
        browsedLyric.value = index
    })
}

function browseLyrics(event) {
    if (!event.deltaY || event.ctrlKey) return
    browsingLyrics = true
    updateBrowsedLyric()
}

function endLyricBrowse() {
    if (!browsingLyrics) return
    browsingLyrics = false
    browsedLyric.value = -1
    scrollToActiveLyric()
}

function jumpToLyric(time) {
    browsingLyrics = false
    browsedLyric.value = -1
    seek(time, true)
    scrollToActiveLyric()
}

function scrollToActiveLyric(instant = false) {
    nextTick(() => {
        if (!lyricsList.value || (!instant && browsingLyrics)) return

        const activeElement = lyricsList.value.querySelector('.lyric-line.active')
        if (!activeElement) return

        const container = lyricsList.value
        const targetTop =
            activeElement.offsetTop - container.clientHeight / 2 + activeElement.clientHeight / 2

        container.scrollTo({
            top: Math.max(0, targetTop),
            behavior: instant ? 'auto' : 'smooth'
        })
    })
}

function seekToLyric(time) {
    if (!Number.isFinite(time)) return
    // 歌词点击 / 进度条统一走 player.seek -> 唯一 Audio
    seek(time)
}

function formatTime(time) {
    if (!time || !Number.isFinite(time)) return '00:00'
    const m = Math.floor(time / 60)
    const s = Math.floor(time % 60)
    return `${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`
}

function startProgressDrag(event) {
    if (!progressBar.value || !duration.value) return

    isDraggingProgress.value = true
    hoverRatio.value = ratioOf(event)
    updateProgressFromMouse(event)

    document.addEventListener('mousemove', handleProgressDrag)
    document.addEventListener('mouseup', stopProgressDrag)
}

function handleProgressDrag(event) {
    if (!isDraggingProgress.value) return
    updateProgressFromMouse(event)
}

function stopProgressDrag() {
    isDraggingProgress.value = false
    document.removeEventListener('mousemove', handleProgressDrag)
    document.removeEventListener('mouseup', stopProgressDrag)
}

function ratioOf(event) {
    const rect = progressBar.value.getBoundingClientRect()
    return Math.min(1, Math.max(0, (event.clientX - rect.left) / rect.width))
}

function updateProgressFromMouse(event) {
    if (!progressBar.value || !duration.value) return

    hoverRatio.value = ratioOf(event)
    seekToLyric(hoverRatio.value * duration.value)
}

function togglePlay() {
    window.dispatchEvent(new CustomEvent('toggle-play'))
}

function previous() {
    window.dispatchEvent(new CustomEvent('previous-song'))
}

function next() {
    window.dispatchEvent(new CustomEvent('next-song'))
}

function close() {
    emit('close')
}

onUnmounted(() => {
    stopLyricPolling()
    lyricReqId++
    document.removeEventListener('mousemove', handleProgressDrag)
    document.removeEventListener('mouseup', stopProgressDrag)
})
</script>

<style scoped>
.state-pending svg {
    visibility: hidden;
}

.song-social .heart-entry.is-liked {
    color: #ff3759;
}
.heart-entry.is-liked svg {
    fill: currentColor;
}

/* 两个页面共用同一个可视区域，播放器独立固定在下方。 */
.song-page-viewport {
    position: absolute;
    inset: 0 0 90px;
    overflow: hidden;
}
.lyric-pane {
    position: absolute;
    inset: 0;
    transform: translateY(0);
    transition: transform 450ms cubic-bezier(0.4, 0, 0.2, 1);
    will-change: transform;
}
.lyric-pane.show-comments {
    transform: translateY(-100%);
    pointer-events: none;
}
.song-page-viewport :deep(.comments-panel) {
    inset: 0;
}
@media (prefers-reduced-motion: reduce) {
    .lyric-pane {
        transition: none;
    }
}

.comment-entry {
    position: relative;
    display: inline-flex;
    align-items: center;
    justify-content: center;
}
.comment-entry sup {
    position: absolute;
    top: -2px;
    left: 22px;
    font-size: 10px;
    white-space: nowrap;
}
.comment-entry.selected {
    color: #fff;
}
.comment-entry:disabled {
    opacity: 0.35;
    cursor: default;
}

* {
    box-sizing: border-box;
}

.lyric-player {
    position: fixed;
    inset: 0;
    z-index: 10000;
    overflow: hidden;
    color: #fff;
    background:
        radial-gradient(circle at 25% 45%, rgba(80, 80, 80, 0.25), transparent 35%),
        linear-gradient(135deg, #454646, #303131);
}

/* 顶部 */
.lyric-header {
    height: 100px;
    display: flex;
    align-items: center;
    padding: 0 45px;
}

.back-button {
    width: 45px;
    height: 45px;
    border: none;
    background: transparent;
    color: #aaa;
    cursor: pointer;
    font-size: 36px;
    display: flex;
    align-items: center;
    justify-content: center;
}

.back-button span {
    transform: translateY(-7px);
}

.back-button:hover,
.close-button:hover {
    color: #fff;
}

.header-song {
    margin-left: 28px;
}

.header-song-name {
    font-size: 26px;
    font-weight: 600;
    margin-bottom: 10px;
}

.header-song-info {
    display: flex;
    gap: 28px;
    color: #999;
    font-size: 14px;
}

.header-actions {
    margin-left: auto;
    display: flex;
    align-items: center;
    gap: 22px;
    color: #aaa;
    font-size: 14px;
}

.close-button {
    font-size: 25px;
    cursor: pointer;
}

/* 主体 */
.lyric-content {
    position: absolute;
    top: 100px;
    left: 0;
    right: 0;
    bottom: 0;
    display: flex;
}

/* 唱片 */
.record-area {
    width: 50%;
    display: flex;
    align-items: center;
    justify-content: center;
}

.record-wrapper {
    position: relative;
    width: min(78%, 400px, 52vh);
    aspect-ratio: 1;
}

.record {
    position: absolute;
    inset: 0;
    animation: rotate-record 18s linear infinite paused;
    border-radius: 50%;
    background: repeating-radial-gradient(
        circle,
        #0b0b0b 0px,
        #0b0b0b 2px,
        #171717 3px,
        #0b0b0b 5px
    );
    box-shadow:
        0 0 0 10px #292929,
        0 10px 40px rgba(0, 0, 0, 0.7);
}

.record.playing {
    animation-play-state: running;
}

.record-lines {
    position: absolute;
    inset: 0;
    border-radius: 50%;
    background: repeating-radial-gradient(
        circle,
        transparent 0,
        transparent 10px,
        rgba(255, 255, 255, 0.025) 11px,
        transparent 12px
    );
}

.record-cover {
    position: absolute;
    left: 50%;
    top: 50%;
    width: 65%;
    height: 65%;
    transform: translate(-50%, -50%);
    overflow: hidden;
    border-radius: 50%;
    background: #000;
}

.record-cover img {
    width: 100%;
    height: 100%;
    object-fit: cover;
}

/* 唱针绕轴心摆动，暂停时抬离唱片。 */
.needle {
    position: absolute;
    z-index: 5;
    top: -26%;
    left: 45.8%;
    width: 51%;
    overflow: visible;
    pointer-events: none;
    transform-origin: 8.182% 10.588%;
    transform: rotate(-33deg);
    transition: transform 480ms cubic-bezier(0.22, 0.75, 0.25, 1);
    filter: drop-shadow(0 3px 3px #0005);
}

.needle.playing {
    transform: rotate(0);
}

@media (prefers-reduced-motion: reduce) {
    .record.playing {
        animation-play-state: paused;
    }
    .needle {
        transition: none;
    }
}

/* 歌词 */
.lyrics-area {
    width: 50%;
    padding: 50px 80px 30px 20px;
}

.tabs {
    display: flex;
    width: max-content;
    padding: 4px;
    border-radius: 24px;
    background: rgba(255, 255, 255, 0.08);
    margin-bottom: 35px;
}

.tab {
    padding: 8px 18px;
    border-radius: 20px;
    color: #999;
    cursor: pointer;
}

.tab.active {
    color: #fff;
    background: rgba(255, 255, 255, 0.13);
    font-weight: 600;
}

.lyrics-list {
    position: relative;
    overscroll-behavior-y: contain;
    height: calc(100% - 70px);
    mask-image: linear-gradient(transparent, #000 10%, #000 82%, transparent);
    overflow-y: auto;
    scrollbar-width: none;
    padding: 150px 0;
}

.lyrics-list::-webkit-scrollbar {
    display: none;
}

.lyric-time {
    flex: none;
    display: inline-flex;
    align-items: center;
    gap: 4px;
    padding: 3px 8px;
    border: 1px solid #ffffff30;
    border-radius: 999px;
    background: #ffffff08;
    color: #ffffffb3;
    font:
        12px/1.2 system-ui,
        sans-serif;
    font-variant-numeric: tabular-nums;
    cursor: pointer;
    transition: background 160ms;
}

.lyric-time:hover,
.lyric-time:focus-visible {
    color: #fff;
    background: #ffffff1f;
}

.lyric-line {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 12px;
    font-size: 20px;
    line-height: 2.6;
    color: rgba(255, 255, 255, 0.25);
    transition:
        color 0.25s,
        transform 0.25s;
}

.lyric-line.browsing {
    color: #fff;
}

.lyric-line.active {
    color: #fff;
    font-weight: 600;
}

.empty-lyrics {
    color: #666;
    font-size: 18px;
    padding-top: 50px;
}

/* 底部 */
.bottom-bar {
    position: absolute;
    left: 0;
    right: 0;
    bottom: 0;
    height: 90px;
    background: rgba(47, 48, 48, 0.98);
}

.bottom-progress {
    position: relative;
    height: 5px;
    background: #3b3b3b;
    cursor: pointer;
    user-select: none;
}

.bottom-progress-fill {
    position: relative;
    height: 100%;
    background: #ddd;
}

.progress-dot {
    position: absolute;
    right: -5px;
    top: 50%;
    width: 10px;
    height: 10px;
    border-radius: 50%;
    background: #fff;
    transform: translateY(-50%);
    opacity: 0;
}

.bottom-progress:hover {
    height: 6px;
}

.bottom-progress:hover .progress-dot {
    opacity: 1;
}

.progress-time-tooltip {
    position: absolute;
    bottom: 14px;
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

.bottom-content {
    height: 85px;
    display: flex;
    align-items: center;
    padding: 0 45px;
}

.bottom-song {
    width: auto;
    max-width: 240px;
    min-width: 0;
    flex-shrink: 1;
    display: flex;
    align-items: center;
    gap: 12px;
}

.bottom-song img {
    width: 50px;
    height: 50px;
    border-radius: 5px;
    object-fit: cover;
}

.bottom-song > div {
    min-width: 0;
}
.bottom-song-name,
.bottom-song-singer {
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
}
.song-social {
    display: flex;
    align-items: center;
    gap: 15px;
    margin: 0 30px 0 22px;
    flex-shrink: 0;
}
.song-social button {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    width: 28px;
    height: 32px;
    padding: 0;
    border: 0;
    color: #c5c7c7;
    background: transparent;
    cursor: pointer;
}
.song-social button:hover {
    color: #fff;
}
@media (max-width: 700px) {
    .bottom-song {
        max-width: 130px;
    }
    .song-social {
        margin: 0 12px;
        gap: 10px;
    }
    .bottom-actions {
        display: none;
    }
    .bottom-content {
        padding: 0 16px;
    }
    .bottom-controls {
        gap: 12px;
    }
}
.bottom-song-name {
    font-size: 14px;
    margin-bottom: 5px;
}

.bottom-song-singer {
    color: #aaa;
    font-size: 12px;
}

.bottom-controls {
    flex: 1;
    display: flex;
    justify-content: center;
    align-items: center;
    gap: 25px;
}

.bottom-controls button {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    width: 32px;
    height: 32px;
    padding: 0;
    border: none;
    background: transparent;
    color: #999;
    font-size: 18px;
    cursor: pointer;
}

.bottom-controls button:hover {
    color: #fff;
}

.bottom-controls .play-button {
    width: 50px;
    height: 50px;
    border-radius: 50%;
    background: #292929;
    color: #fff;
}

.bottom-actions {
    width: 25%;
    display: flex;
    justify-content: flex-end;
    align-items: center;
    gap: 20px;
    color: #aaa;
    font-size: 13px;
}

@keyframes rotate-record {
    from {
        transform: rotate(0deg);
    }

    to {
        transform: rotate(360deg);
    }
}

.lyric-page-enter-active,
.lyric-page-leave-active {
    transition: transform 0.35s ease;
}

.lyric-page-enter-from,
.lyric-page-leave-to {
    transform: translateY(100%);
}
</style>
