<template>
    <section class="rank-center" aria-labelledby="rank-title">
        <header class="rank-heading">
            <span class="heading-icon" aria-hidden="true"
                ><el-icon><Trophy /></el-icon
            ></span>
            <h1 id="rank-title">榜单中心</h1>
        </header>

        <el-tabs v-model="activeBoard" class="rank-tabs" aria-label="歌曲榜单">
            <el-tab-pane
                v-for="board in boards"
                :key="board.value"
                :label="board.label"
                :name="board.value"
            >
                <template v-if="activeBoard === board.value">
                    <div class="rank-card" :aria-busy="loading">
                        <div v-if="loading" class="rank-state" role="status">
                            正在加载{{ board.label }}…
                        </div>
                        <div v-else-if="loadError" class="rank-state">
                            <p role="alert">{{ loadError }}</p>
                            <el-button plain @click="loadRank(board.value)">重新加载</el-button>
                        </div>
                        <el-empty
                            v-else-if="!songs.length"
                            description="这个榜单暂时没有歌曲"
                            :image-size="88"
                        />
                        <template v-else>
                            <div class="rank-row rank-labels" aria-hidden="true">
                                <span>排名</span>
                                <span>歌曲</span>
                                <span class="score-label">热度</span>
                            </div>
                            <ol class="rank-list" role="list">
                                <li v-for="(song, index) in songs" :key="song.id">
                                    <button
                                        class="rank-row rank-song"
                                        type="button"
                                        :disabled="song.id == null && !song.url"
                                        :aria-label="songLabel(song, index)"
                                        @click="requestPlaySong(song, songs)"
                                    >
                                        <span
                                            class="rank-position"
                                            :class="index < 3 ? `podium podium-${index + 1}` : ''"
                                            >{{ index + 1 }}</span
                                        >
                                        <span class="song-details">
                                            <img
                                                class="song-cover"
                                                :src="song.cover || COVER_FALLBACK"
                                                alt=""
                                                loading="lazy"
                                                width="44"
                                                height="44"
                                                @error="handleCoverError"
                                            />
                                            <span class="song-copy">
                                                <span class="song-name" :title="song.name">{{
                                                    song.name || '未知歌曲'
                                                }}</span>
                                                <span class="song-artist" :title="song.artist">{{
                                                    song.artist || '未知歌手'
                                                }}</span>
                                            </span>
                                        </span>
                                        <span class="song-score">{{ formatHeat(song) }}</span>
                                        <span v-if="song.id != null || song.url" class="play-icon" aria-hidden="true">
                                            <el-icon><VideoPlay /></el-icon>
                                        </span>
                                    </button>
                                </li>
                            </ol>
                        </template>
                    </div>
                </template>
            </el-tab-pane>
        </el-tabs>
    </section>
</template>

<script setup>
import { Trophy, VideoPlay } from '@element-plus/icons-vue'
import { onBeforeUnmount, ref, watch } from 'vue'
import { getRankList } from '../api/song'
import { COVER_FALLBACK, handleCoverError } from '../utils/cover'
import { requestPlaySong } from '../utils/player'

const boards = [
    { value: 'day', label: '日榜' },
    { value: 'week', label: '周榜' },
    { value: 'month', label: '月榜' },
    { value: 'new', label: '新歌榜' },
    { value: 'surge', label: '飙升榜' }
]

const activeBoard = ref('day')
const songs = ref([])
const loading = ref(true)
const loadError = ref('')
const heatFormatter = new Intl.NumberFormat('zh-CN', { maximumFractionDigits: 2 })
let pendingRequest

const formatHeat = (song) => heatFormatter.format(song.heat ?? song.playCount ?? 0)

const songLabel = (song, index) => {
    const action = song.id != null || song.url ? '播放' : '暂无音源'
    return `${action}，第 ${index + 1} 名，${song.name || '未知歌曲'}，${song.artist || '未知歌手'}，热度 ${formatHeat(song)}`
}

async function loadRank(type) {
    pendingRequest?.abort()
    const controller = new AbortController()
    pendingRequest = controller
    loading.value = true
    loadError.value = ''
    songs.value = []

    try {
        const rows = await getRankList(type, { signal: controller.signal })
        if (!controller.signal.aborted) songs.value = rows
    } catch (error) {
        if (!controller.signal.aborted) {
            loadError.value =
                error.response?.data?.message || error.message || '榜单加载失败，请稍后重试'
        }
    } finally {
        if (!controller.signal.aborted) loading.value = false
    }
}

watch(activeBoard, loadRank, { immediate: true })
onBeforeUnmount(() => pendingRequest?.abort())
</script>

<style scoped>
.rank-center {
    --el-color-primary: #e94860;
    container-type: inline-size;
    box-sizing: border-box;
    width: 100%;
    max-width: 1180px;
    margin-inline: auto;
    padding: clamp(20px, 3vw, 38px) clamp(14px, 4vw, 48px) 36px;
    color: #28384b;
}

.rank-heading {
    display: flex;
    align-items: center;
    gap: 14px;
    margin-bottom: 20px;
}

.heading-icon {
    display: grid;
    place-items: center;
    width: 46px;
    height: 46px;
    border-radius: 12px;
    background: #fce6ea;
    color: #c42f4c;
    font-size: 23px;
    flex: none;
}

.rank-heading h1 {
    margin: 0;
    font-size: clamp(23px, 3vw, 32px);
    font-weight: 700;
    line-height: 1.3;
}

.rank-tabs :deep(.el-tabs__header) {
    margin-bottom: 18px;
}

.rank-tabs :deep(.el-tabs__nav-wrap::after) {
    height: 1px;
    background: #e8edf3;
}

.rank-tabs :deep(.el-tabs__item) {
    padding-inline: clamp(9px, 2vw, 19px);
    color: #56677a;
}

.rank-tabs :deep(.el-tabs__item.is-active),
.rank-tabs :deep(.el-tabs__item:hover) {
    color: #bb3350;
}

.rank-tabs :deep(.el-tabs__item.is-active) {
    font-weight: 600;
}

.rank-card {
    min-height: 172px;
    background: #fff;
    border: 1px solid #e8edf3;
    border-radius: 14px;
}

.rank-state {
    min-height: 172px;
    box-sizing: border-box;
    display: flex;
    flex-direction: column;
    justify-content: center;
    align-items: center;
    gap: 12px;
    padding: 20px;
    color: #5b6b7e;
    text-align: center;
}

.rank-state p {
    margin: 0;
    overflow-wrap: anywhere;
}

.rank-list {
    margin: 0;
    padding: 0;
    list-style: none;
}

.rank-row {
    display: grid;
    grid-template-columns: 38px minmax(0, 1fr) minmax(54px, 120px) 28px;
    align-items: center;
    gap: 14px;
    box-sizing: border-box;
    padding-inline: 20px;
}

.rank-labels {
    min-height: 43px;
    color: #5b6b7e;
    font-size: 13px;
}

.rank-labels > :first-child {
    text-align: center;
}

.rank-song {
    width: 100%;
    min-height: 68px;
    padding-block: 10px;
    border: 0;
    border-top: 1px solid #edf0f5;
    background: transparent;
    color: inherit;
    font: inherit;
    text-align: left;
    cursor: pointer;
}

.rank-song:enabled:hover,
.rank-song:focus-visible {
    background: #fff5f7;
}

.rank-song:focus-visible {
    outline: 2px solid #d74360;
    outline-offset: -2px;
}

.rank-song:disabled {
    cursor: default;
}

.rank-position {
    display: grid;
    place-items: center;
    justify-self: center;
    width: 27px;
    height: 27px;
    color: #5b6b7e;
    font-size: 14px;
    font-variant-numeric: tabular-nums;
}

.podium {
    border-radius: 8px;
    color: #a02f45;
    background: #fce7ed;
    font-weight: 700;
}

.podium-1 {
    background: #fbdce5;
    color: #9c2943;
    transform: scale(1.09);
}

.song-details {
    display: flex;
    align-items: center;
    gap: 12px;
    min-width: 0;
}

.song-cover {
    flex: none;
    width: 44px;
    height: 44px;
    border-radius: 8px;
    background: #f1f4f8;
    object-fit: cover;
}

.song-copy {
    min-width: 0;
    display: grid;
    gap: 4px;
}

.song-name,
.song-artist {
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
}

.song-name {
    font-size: 14px;
    font-weight: 600;
}

.song-artist {
    color: #5b6b7e;
    font-size: 12px;
}

.score-label,
.song-score {
    text-align: right;
}

.song-score {
    color: #42536a;
    font-size: 14px;
    font-variant-numeric: tabular-nums;
    overflow-wrap: anywhere;
}

.play-icon {
    display: grid;
    place-items: center;
    color: #be3953;
    font-size: 22px;
}

@container (max-width: 520px) {
    .rank-row {
        grid-template-columns: 29px minmax(0, 1fr) minmax(40px, 75px) 20px;
        gap: 8px;
        padding-inline: 10px;
    }

    .song-details {
        gap: 8px;
    }

    .song-cover {
        width: 38px;
        height: 38px;
    }
}

@container (max-width: 330px) {
    .rank-row {
        grid-template-columns: 26px minmax(0, 1fr) minmax(36px, 52px);
        gap: 5px;
        padding-inline: 7px;
    }

    .song-cover {
        width: 31px;
        height: 31px;
    }

    .play-icon {
        display: none;
    }
}
</style>
