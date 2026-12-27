<template>
    <section class="listening-report" aria-labelledby="listening-title">
        <div class="report-content">
            <div class="report-heading">
                <h1 id="listening-title">听歌报告</h1>
                <router-link class="annual-link" to="/main/annual-report">年度听歌回顾 ↗</router-link>
            </div>

            <div v-if="reportLoading" class="overview" role="status" aria-label="正在加载听歌概览">
                <el-card v-for="index in 3" :key="index" shadow="never" class="stat-card">
                    <el-skeleton :rows="1" animated />
                </el-card>
            </div>
            <div v-else-if="reportError" class="state" role="alert">
                <span>{{ reportError }}</span>
                <el-button plain size="small" @click="loadReport">重新加载报告</el-button>
            </div>
            <div v-else-if="report" class="overview">
                <el-card shadow="never" class="stat-card">
                    <div class="stat-label">
                        <el-icon><Headset /></el-icon>累计听歌时长
                    </div>
                    <div class="stat-value">
                        {{ formatListeningTime(report.totalDurationSeconds) }}
                    </div>
                </el-card>
                <el-card shadow="never" class="stat-card">
                    <div class="stat-label">
                        <el-icon><VideoPlay /></el-icon>累计播放次数
                    </div>
                    <div class="stat-value">
                        {{ numberFormat.format(report.totalPlayCount ?? 0) }}<small>次</small>
                    </div>
                </el-card>
                <el-card shadow="never" class="stat-card">
                    <div class="stat-label">
                        <el-icon><User /></el-icon>最爱歌手
                    </div>
                    <div class="stat-value">{{ report.topArtists?.[0]?.artist || '暂无' }}</div>
                </el-card>
            </div>

            <div class="list-panel">
                <el-tabs v-model="activeTab" class="report-tabs">
                    <el-tab-pane name="favorites" label="最常听歌曲 Top 5">
                        <div v-if="reportLoading" class="state" role="status">
                            正在加载常听歌曲…
                        </div>
                        <div v-else-if="reportError" class="state" role="alert">
                            常听歌曲暂时无法加载，请重试上方的报告。
                        </div>
                        <el-empty
                            v-else-if="!topSongs.length"
                            :image-size="80"
                            description="暂无常听歌曲"
                        />
                        <ol v-else class="song-list">
                            <li
                                v-for="(song, index) in topSongs"
                                :key="song.songId"
                                class="song-row top-row"
                                :class="{ playable: Boolean(song.songId && song.name) }"
                                @click="playReportSong(song, topSongs)"
                            >
                                <span class="song-rank">{{ index + 1 }}</span>
                                <img
                                    class="song-cover"
                                    :src="songCover(song)"
                                    alt=""
                                    loading="lazy"
                                    @error="handleCoverError"
                                />
                                <div class="song-info">
                                    <span class="song-name">{{ song.name || '已下架歌曲' }}</span>
                                    <span class="song-artist">{{ song.artist || '未知歌手' }}</span>
                                </div>
                                <span class="row-value"
                                    >{{ numberFormat.format(song.playCount ?? 0) }} 次播放</span
                                >
                            </li>
                        </ol>
                    </el-tab-pane>

                    <el-tab-pane name="history" label="最近播放历史" lazy>
                        <div v-if="historyState === 'loading'" class="state" role="status">
                            正在加载播放历史…
                        </div>
                        <div v-else-if="historyState === 'error'" class="state" role="alert">
                            <span>{{ historyError }}</span>
                            <el-button plain size="small" @click="loadHistory(historyPage)"
                                >重新加载历史</el-button
                            >
                        </div>
                        <template v-else>
                            <el-empty
                                v-if="!historyItems.length"
                                :image-size="80"
                                description="暂无有效播放记录"
                            />
                            <ul v-else class="song-list">
                                <li
                                    v-for="song in historyItems"
                                    :key="song.id"
                                    class="song-row history-row"
                                    :class="{ playable: Boolean(song.songId && song.name) }"
                                    @click="playReportSong(song, historyItems)"
                                >
                                    <img
                                        class="song-cover"
                                        :src="songCover(song)"
                                        alt=""
                                        loading="lazy"
                                        @error="handleCoverError"
                                    />
                                    <div class="song-info">
                                        <span class="song-name">{{
                                            song.name || '已下架歌曲'
                                        }}</span>
                                        <span class="song-artist">{{
                                            song.artist || '未知歌手'
                                        }}</span>
                                    </div>
                                    <time class="row-value" :datetime="song.playedAt || undefined">
                                        {{ playTimeLabel(song.playedAt) }}
                                    </time>
                                </li>
                            </ul>
                        </template>
                        <el-pagination
                            v-if="historyTotal > pageSize"
                            class="history-pagination"
                            :current-page="historyPage"
                            :page-size="pageSize"
                            :total="historyTotal"
                            size="small"
                            layout="prev, pager, next"
                            aria-label="播放历史分页"
                            @current-change="loadHistory"
                        />
                    </el-tab-pane>
                </el-tabs>
            </div>
        </div>
    </section>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { Headset, User, VideoPlay } from '@element-plus/icons-vue'
import { getListeningReport, getPlayHistory } from '../api/listening'
import { COVER_FALLBACK, handleCoverError } from '../utils/cover'
import { requestPlaySong } from '../utils/player'

const numberFormat = new Intl.NumberFormat('zh-CN')
const activeTab = ref('favorites')
const report = ref(null)
const reportLoading = ref(true)
const reportError = ref('')
const topSongs = computed(() => report.value?.topSongs?.slice(0, 5) ?? [])

const pageSize = 20
const historyPage = ref(1)
const historyTotal = ref(0)
const historyItems = ref([])
const historyState = ref('idle')
const historyError = ref('')

let reportRequest
let historyRequest

async function loadReport() {
    reportRequest?.abort()
    const request = new AbortController()
    reportRequest = request
    reportLoading.value = true
    reportError.value = ''
    try {
        const data = await getListeningReport({ signal: request.signal })
        if (!request.signal.aborted) report.value = data
    } catch (error) {
        if (!request.signal.aborted) {
            reportError.value = error.response?.data?.message || error.message || '听歌报告加载失败'
        }
    } finally {
        if (!request.signal.aborted) reportLoading.value = false
    }
}

async function loadHistory(page) {
    historyRequest?.abort()
    const request = new AbortController()
    historyRequest = request
    historyPage.value = page
    historyState.value = 'loading'
    historyError.value = ''
    try {
        const data = await getPlayHistory({ page, pageSize, signal: request.signal })
        if (!request.signal.aborted) {
            historyItems.value = data?.items ?? []
            historyTotal.value = data?.total ?? 0
            historyState.value = 'ready'
        }
    } catch (error) {
        if (!request.signal.aborted) {
            historyError.value =
                error.response?.data?.message || error.message || '播放历史加载失败'
            historyState.value = 'error'
        }
    }
}

watch(activeTab, (tab) => {
    if (tab === 'history' && historyState.value === 'idle') loadHistory(1)
})

onMounted(loadReport)
onBeforeUnmount(() => {
    reportRequest?.abort()
    historyRequest?.abort()
})

function formatListeningTime(seconds) {
    const total = Math.max(0, Math.floor(Number(seconds) || 0))
    const hours = Math.floor(total / 3600)
    const minutes = Math.floor((total % 3600) / 60)
    if (hours) return `${numberFormat.format(hours)} 小时 ${minutes} 分钟`
    return `${minutes} 分钟 ${total % 60} 秒`
}

function songCover(song) {
    return (
        song.cover ||
        (song.songId && song.name ? `/api/songs/${song.songId}/cover` : COVER_FALLBACK)
    )
}

function playTimeLabel(value) {
    return value ? value.replace('T', ' ').slice(0, 16) : '—'
}

function toPlayableTrack(song) {
    return {
        id: song.songId,
        name: song.name,
        artist: song.artist || '未知歌手',
        cover: songCover(song)
    }
}

function playReportSong(song, list) {
    if (!song?.songId || !song?.name) return
    const queue = list.filter((item) => item?.songId && item?.name).map(toPlayableTrack)
    requestPlaySong(toPlayableTrack(song), queue)
}
</script>

<style scoped>
.listening-report {
    box-sizing: border-box;
    padding: 34px clamp(16px, 4vw, 58px) 42px;
    color: #263545;
    --el-color-primary: #e94860;
}

.report-content {
    max-width: 1100px;
    margin: 0 auto;
}

.report-heading {
    display: flex;
    align-items: center;
    justify-content: space-between;
    margin-bottom: 22px;
    flex-wrap: wrap;
    gap: 12px;
}
.annual-link {
    background: #fff0ec;
    border-radius: 22px;
    padding: 10px 16px;
    color: #a73d32;
    font-weight: 600;
    text-decoration: none;
}
.annual-link:hover { background: #ffded6; }
h1 {
    margin: 0;
    font-size: clamp(24px, 3vw, 32px);
    line-height: 1.3;
    font-weight: 700;
}

.overview {
    display: grid;
    grid-template-columns: repeat(3, minmax(0, 1fr));
    gap: 16px;
    margin-bottom: 26px;
}

.stat-card {
    --el-card-border-radius: 13px;
    --el-card-border-color: #e9edf2;
    --el-card-padding: 18px 20px;
    background: linear-gradient(160deg, #fff1f3, #fff 85%);
}

.stat-card:nth-child(n + 2) {
    background: linear-gradient(160deg, #f4f6f9, #fff 85%);
}

.stat-label {
    display: flex;
    align-items: center;
    gap: 8px;
    color: #617084;
    font-size: 14px;
}

.stat-label .el-icon {
    padding: 5px;
    border-radius: 8px;
    background: #fce6ea;
    color: #e44860;
}

.stat-value {
    margin-top: 12px;
    font-size: clamp(18px, 2.2vw, 25px);
    font-weight: 650;
    line-height: 1.4;
    overflow-wrap: anywhere;
}

.stat-value small {
    margin-left: 5px;
    font-size: 14px;
    color: #617084;
    font-weight: 400;
}

.list-panel {
    padding: 0 18px 14px;
    border: 1px solid #e9edf2;
    border-radius: 14px;
    background: #fff;
}

.report-tabs {
    --el-tabs-header-height: 48px;
}

.report-tabs :deep(.el-tabs__header) {
    margin-bottom: 7px;
}

.song-list {
    list-style: none;
    margin: 0;
    padding: 0;
}

.song-row.playable {
    cursor: pointer;
    border-radius: 8px;
}

.song-row.playable:hover {
    background: #fff5f7;
}

.song-row {
    display: grid;
    grid-template-columns: 44px minmax(0, 1fr) auto;
    align-items: center;
    gap: 12px;
    padding: 9px 8px;
}

.song-row + .song-row {
    border-top: 1px solid #eff1f4;
}

.top-row {
    grid-template-columns: 24px 44px minmax(0, 1fr) auto;
}

.song-rank {
    color: #d63d54;
    font-weight: 600;
    text-align: center;
}

.song-cover {
    width: 44px;
    height: 44px;
    border-radius: 7px;
    object-fit: cover;
    background: #f4f6f9;
}

.song-info {
    display: flex;
    min-width: 0;
    flex-direction: column;
    gap: 5px;
}

.song-info span {
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
}

.song-name {
    font-size: 14px;
    font-weight: 550;
}

.song-artist,
.row-value {
    color: #617084;
    font-size: 13px;
}

.row-value {
    text-align: right;
    font-variant-numeric: tabular-nums;
}

.state {
    display: flex;
    align-items: center;
    justify-content: center;
    flex-wrap: wrap;
    gap: 10px;
    min-height: 110px;
    padding: 12px;
    color: #617084;
    text-align: center;
    font-size: 14px;
}

.history-pagination {
    justify-content: flex-end;
    margin-top: 16px;
}

@media (max-width: 920px) {
    .overview {
        gap: 10px;
    }

    .stat-card {
        --el-card-padding: 13px;
    }

    .report-tabs :deep(.el-tabs__item) {
        padding: 0 10px;
    }
}

@media (max-width: 720px) {
    .overview {
        grid-template-columns: 1fr;
    }

    .list-panel {
        padding-inline: 10px;
    }

    .song-row {
        grid-template-columns: 36px minmax(0, 1fr);
        gap: 5px 9px;
        padding-inline: 2px;
    }

    .top-row {
        grid-template-columns: 16px 36px minmax(0, 1fr);
    }

    .song-cover {
        width: 36px;
        height: 36px;
        grid-row: span 2;
    }

    .song-rank {
        grid-row: span 2;
    }

    .row-value {
        text-align: left;
    }
}
</style>
