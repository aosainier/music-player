<template>
    <div class="playlist-wall">
        <!-- 返回 -->
        <div class="back" @click="goBack">← 返回</div>

        <h2 class="page-title">歌单</h2>

        <div v-if="loading" class="empty" role="status">正在加载…</div>
        <div v-else-if="loadError" class="empty" role="alert">
            {{ loadError }} <el-button @click="loadData">重新加载</el-button>
        </div>
        <div class="playlist-grid" v-else-if="playlists.length">
            <div
                v-for="playlist in playlists"
                :key="playlist.id"
                class="playlist-card"
                @click="openPlaylist(playlist.id)"
            >
                <div class="playlist-cover">
                    <img
                        :src="playlist.cover || defaultCover"
                        :alt="playlist.name"
                        loading="lazy"
                        @error="handleCoverError"
                    />
                    <div class="play-count">🎵 {{ playlist.songCount }} 首</div>
                    <div class="playlist-play">
                        <el-icon>
                            <VideoPlay />
                        </el-icon>
                    </div>
                </div>
                <div class="playlist-name">{{ playlist.name }}</div>
            </div>
        </div>

        <div v-else class="empty">暂时没有歌单</div>
    </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { VideoPlay } from '@element-plus/icons-vue'
import { getPlaylists } from '../api/playlist'
import { handleCoverError } from '../utils/cover'
import defaultCover from '../assets/default.jpg'

const router = useRouter()
const playlists = ref([])

const loading = ref(true)
const loadError = ref('')
const loadData = async () => {
    if (loading.value && loadError.value) return
    loading.value = true
    loadError.value = ''
    try {
        playlists.value = await getPlaylists()
    } catch (error) {
        loadError.value = error.response?.data?.message || error.message || '加载失败，请稍后重试'
    } finally {
        loading.value = false
    }
}
onMounted(loadData)

const openPlaylist = (id) => router.push(`/main/playlist/${id}`)

const goBack = () => {
    router.back()
}
</script>

<style scoped>
.playlist-wall {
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

.playlist-grid {
    max-width: 1100px;
    margin: 0 auto;
    display: grid;
    grid-template-columns: repeat(4, 1fr);
    gap: 25px;
}

.playlist-card {
    cursor: pointer;
}

.playlist-cover {
    position: relative;
    aspect-ratio: 1;
    border-radius: 12px;
    overflow: hidden;
}

.playlist-cover img {
    width: 100%;
    height: 100%;
    object-fit: cover;
}

.play-count {
    position: absolute;
    top: 8px;
    right: 8px;
    padding: 2px 8px;
    border-radius: 10px;
    color: #fff;
    font-size: 12px;
    background: rgba(0, 0, 0, 0.4);
}

.playlist-play {
    position: absolute;
    right: 10px;
    bottom: 10px;
    width: 36px;
    height: 36px;
    display: flex;
    align-items: center;
    justify-content: center;
    color: #fff;
    border-radius: 50%;
    background: #f56c6c;
    opacity: 0;
    transition: opacity 0.2s;
}

.playlist-card:hover .playlist-play {
    opacity: 1;
}

.playlist-name {
    margin-top: 8px;
    font-size: 14px;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
}

.empty {
    max-width: 1100px;
    margin: 60px auto;
    text-align: center;
    color: #909399;
}
</style>
