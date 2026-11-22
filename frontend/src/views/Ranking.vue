<template>
    <div class="ranking">
        <!-- 返回 -->
        <div class="back" @click="goBack">← 返回</div>

        <h2 class="page-title">🏆 播放排行榜</h2>

        <div v-if="loading" class="empty" role="status">正在加载…</div>
        <div v-else-if="loadError" class="empty" role="alert">
            {{ loadError }} <el-button @click="loadData">重新加载</el-button>
        </div>
        <div class="song-table" v-else-if="songs.length">
            <div class="song-row header">
                <div class="index">#</div>
                <div class="title">歌曲</div>
                <div class="album">专辑</div>
                <div class="plays">播放次数</div>
            </div>

            <div
                v-for="(song, index) in songs"
                :key="song.id"
                class="song-row"
                @click="openSong(song.id)"
            >
                <div class="index" :class="{ top: index < 3 }">{{ index + 1 }}</div>

                <div class="title">
                    <div class="small-cover">
                        <img
                            :src="song.cover || defaultCover"
                            alt=""
                            loading="lazy"
                            @error="handleCoverError"
                        />
                        <div class="row-play" @click.stop="playSong(song)">
                            <el-icon>
                                <VideoPlay />
                            </el-icon>
                        </div>
                    </div>
                    <div>
                        <div class="song-name">{{ song.name }}</div>
                        <div class="singer">{{ song.artist }}</div>
                    </div>
                </div>

                <div class="album">{{ song.album }}</div>
                <div class="plays">{{ song.playCount ?? 0 }}</div>
            </div>
        </div>

        <div v-else class="empty">还没有播放记录，去听几首歌吧</div>
    </div>
</template>

<script setup>
import { requestPlaySong } from '../utils/player'
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { VideoPlay } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { getRanking } from '../api/song'
import { handleCoverError } from '../utils/cover'
import defaultCover from '../assets/default.jpg'

const router = useRouter()
const songs = ref([])

const loading = ref(true)
const loadError = ref('')
const loadData = async () => {
    if (loading.value && loadError.value) return
    loading.value = true
    loadError.value = ''
    try {
        songs.value = await getRanking()
    } catch (error) {
        loadError.value = error.response?.data?.message || error.message || '加载失败，请稍后重试'
    } finally {
        loading.value = false
    }
}
onMounted(loadData)

const openSong = (id) => {
    router.push(`/main/song/${id}`)
}

/** 通知 PlayerBar 播放歌曲 */
const playSong = (song) => {
    if (!requestPlaySong(song, songs.value)) return
    ElMessage.success(`正在播放：${song.name}`)
}

const goBack = () => {
    router.back()
}
</script>

<style scoped>
.ranking {
    min-height: 100%;
    padding: 40px 60px 130px;
    box-sizing: border-box;
    background: linear-gradient(to bottom, #f5f7fa, #fff 450px);
}

.back {
    display: inline-block;
    margin-bottom: 20px;
    color: #606266;
    cursor: pointer;
}

.back:hover {
    color: #409eff;
}

.page-title {
    max-width: 1100px;
    margin: 0 auto 25px;
}

.song-table {
    max-width: 1100px;
    margin: 0 auto;
    background: #fff;
    border-radius: 12px;
    overflow: hidden;
}

.song-row {
    display: grid;
    grid-template-columns: 50px 1fr 220px 100px;
    align-items: center;
    gap: 15px;
    padding: 10px 25px;
    cursor: pointer;
}

.song-row:not(.header):hover {
    background: #f5f7fa;
}

.song-row.header {
    color: #909399;
    font-size: 13px;
    cursor: default;
}

.index {
    color: #909399;
    font-weight: 500;
}

.index.top {
    color: #f56c6c;
    font-size: 16px;
}

.title {
    display: flex;
    align-items: center;
    gap: 12px;
    min-width: 0;
}

.small-cover {
    position: relative;
    width: 42px;
    height: 42px;
    flex-shrink: 0;
    border-radius: 6px;
    overflow: hidden;
}

.small-cover img {
    width: 100%;
    height: 100%;
    object-fit: cover;
}

.row-play {
    position: absolute;
    inset: 0;
    display: none;
    align-items: center;
    justify-content: center;
    color: #fff;
    background: rgba(0, 0, 0, 0.35);
}

.small-cover:hover .row-play {
    display: flex;
}

.song-name {
    font-weight: 500;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
}

.singer {
    font-size: 12px;
    color: #909399;
}

.album {
    color: #606266;
    font-size: 13px;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
}

.plays {
    color: #909399;
    font-size: 13px;
}

.empty {
    max-width: 1100px;
    margin: 60px auto;
    text-align: center;
    color: #909399;
}
</style>
