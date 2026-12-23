<template>
    <div class="song-detail">

        <!-- 返回 -->
        <div class="back" @click="goBack">
            ← 返回
        </div>

        <el-skeleton v-if="loading" :rows="4" animated />
        <div v-else-if="!song" class="not-found">
            <h2>{{ loadError || '歌曲不存在' }}</h2>
            <button @click="goBack">
                返回
            </button>
        </div>

        <!-- 歌曲详情 -->
        <div v-else>

            <div class="song-main">

                <!-- 左边封面 -->
                <div class="cover-box">
                    <img :src="song.cover || defaultCover" alt="歌曲封面" @error="handleCoverError">
                </div>

                <!-- 右边歌曲信息 -->
                <div class="song-info">

                    <h1>{{ song.name }}</h1>

                    <p>
                        <span class="label">歌手：</span>
                        {{ song.artist }}
                    </p>

                    <p>
                        <span class="label">专辑：</span>
                        {{ song.album }}
                    </p>

                    <p>
                        <span class="label">时长：</span>
                        {{ formatDuration(song.duration) }}
                    </p>

                    <button class="play-btn" @click="playSong">
                        ▶ 播放
                    </button>
                    <el-button
                        v-if="song.id"
                        link
                        class="report-button"
                        @click="reportDialog?.open('SONG', song.id)"
                    >
                        举报歌曲
                    </el-button>

                </div>

            </div>

            <!-- 歌曲介绍 -->
            <div class="description">

                <h2>歌曲介绍</h2>

                <p>
                    这里是歌曲的详细介绍。
                </p>

                <p>
                    以后这里可以从 Java 后端获取歌曲简介、
                    歌词、发行时间等信息。
                </p>

            </div>

            <RecommendationSection v-if="song.id != null" :song-id="song.id" class="description" />
        </div>

        <ContentReportDialog ref="reportDialog" />
    </div>
</template>

<script setup>
import { ref, watch } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { requestPlaySong } from '../utils/player'
import { getSongById } from '../api/song'
import { formatDuration } from '../utils/format'
import defaultCover from '../assets/default.jpg'
import { handleCoverError } from '../utils/cover'
import ContentReportDialog from '../components/ContentReportDialog.vue'
import RecommendationSection from '../components/RecommendationSection.vue'

const router = useRouter()
const route = useRoute()

// 从接口获取歌曲
const song = ref(null)
const reportDialog = ref(null)
const loading = ref(false)
const loadError = ref('')

watch(() => route.params.id, async (id, _previous, onCleanup) => {
    const controller = new AbortController()
    onCleanup(() => controller.abort())
    song.value = null
    loadError.value = ''
    loading.value = /^\d+$/.test(id ?? '')
    if (!loading.value) return

    try {
        const data = await getSongById(id, { signal: controller.signal })
        if (!controller.signal.aborted) song.value = data
    } catch (error) {
        if (!controller.signal.aborted && error.response?.status !== 404) loadError.value = '歌曲加载失败'
    } finally {
        if (!controller.signal.aborted) loading.value = false
    }
}, { immediate: true })

/** 通知 PlayerBar 播放歌曲 */
const playSong = () => {
    if (!song.value) return
    requestPlaySong({ ...song.value, cover: song.value.cover || defaultCover })
}

// 返回上一页
const goBack = () => {
    router.back()
}
</script>

<style scoped>
.song-detail {
    padding: 30px 40px 100px;
}

/* 返回按钮 */
.back {
    display: inline-block;
    margin-bottom: 30px;
    color: #666;
    font-size: 14px;
    cursor: pointer;
}

.back:hover {
    color: #000;
}

/* 歌曲主体 */
.song-main {
    display: flex;
    padding: 40px;
    background: #fff;
    border-radius: 10px;
}

/* 封面 */
.cover-box {
    width: 260px;
    height: 260px;
    flex-shrink: 0;
    margin-right: 50px;
}

.cover-box img {
    width: 100%;
    height: 100%;
    border-radius: 8px;
    object-fit: cover;
}

/* 歌曲信息 */
.song-info {
    flex: 1;
}

.song-info h1 {
    margin: 10px 0 30px;
    font-size: 32px;
}

.song-info p {
    margin: 15px 0;
    color: #555;
    font-size: 14px;
}

.label {
    color: #999;
}

/* 播放按钮 */
.report-button {
    margin-left: 12px;
}

.play-btn {
    margin-top: 30px;
    padding: 10px 25px;
    border: none;
    border-radius: 20px;
    background: #e91e63;
    color: #fff;
    font-size: 14px;
    cursor: pointer;
}

.play-btn:hover {
    opacity: 0.9;
}

/* 歌曲介绍 */
.description {
    margin-top: 30px;
    padding: 30px;
    background: #fff;
    border-radius: 10px;
}

.description h2 {
    margin: 0 0 20px;
    font-size: 20px;
}

.description p {
    margin: 10px 0;
    color: #666;
    line-height: 1.8;
}

/* 歌曲不存在 */
.not-found {
    padding: 60px;
    text-align: center;
    background: #fff;
    border-radius: 10px;
}

.not-found button {
    margin-top: 20px;
    padding: 8px 20px;
    border: none;
    border-radius: 5px;
    cursor: pointer;
}
</style>
