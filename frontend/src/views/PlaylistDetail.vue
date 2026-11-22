<template>
    <div v-if="loading || loadError" class="playlist-detail">
        <div class="back" @click="goBack">← 返回</div>
        <p v-if="loading" role="status">正在加载歌单…</p>
        <div v-else role="alert">{{ loadError }} <el-button @click="load">重新加载</el-button></div>
    </div>
    <div class="playlist-detail" v-else-if="playlist">
        <!-- 歌单顶部 -->
        <div class="playlist-header">
            <div class="cover">
                <img
                    :src="playlist.cover || defaultCover"
                    alt=""
                    loading="lazy"
                    @error="handleCoverError"
                />
            </div>

            <div class="info">
                <div class="tag">歌单</div>
                <h1>{{ playlist.name }}</h1>

                <div class="creator">
                    <img :src="playlist.cover || defaultCover" alt="" />
                    <span>系统歌单</span>
                    <span class="date">{{ songs.length }} 首歌曲</span>
                </div>

                <p>{{ playlist.description }}</p>

                <div class="buttons">
                    <el-button type="danger" round @click="playAll">
                        <el-icon>
                            <VideoPlay />
                        </el-icon>
                        播放全部
                    </el-button>

                    <el-button round>
                        <el-icon>
                            <Star />
                        </el-icon>
                        收藏
                    </el-button>

                    <el-button round>
                        <el-icon>
                            <Download />
                        </el-icon>
                        下载
                    </el-button>

                    <el-button circle>...</el-button>
                </div>
            </div>
        </div>

        <!-- Tab -->
        <div class="tabs">
            <div class="tab active">歌曲 {{ songs.length }}</div>
            <div class="tab">评论</div>
            <div class="tab">收藏</div>
        </div>

        <!-- 歌曲列表 -->
        <div class="song-table">
            <div class="table-head">
                <div>#</div>
                <div>标题</div>
                <div>专辑</div>
                <div>时长</div>
            </div>

            <div
                v-for="(song, index) in songs"
                :key="song.id"
                class="song-row"
                @click="openSong(song.id)"
            >
                <div class="index">{{ String(index + 1).padStart(2, '0') }}</div>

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
                <div class="duration">{{ formatDuration(song.duration) }}</div>
            </div>
        </div>
    </div>
    <div class="playlist-detail" v-else>
        <div class="back" @click="goBack">← 返回</div>
        <p class="not-found">歌单不存在</p>
    </div>
</template>

<script setup>
import { requestPlaySong } from '../utils/player'
import { ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { VideoPlay, Star, Download } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { getPlaylistById } from '../api/playlist'
import { formatDuration } from '../utils/format'
import { handleCoverError } from '../utils/cover'
import defaultCover from '../assets/default.jpg'

const route = useRoute()
const router = useRouter()

// 从接口获取歌单详情
const playlist = ref(null)
const songs = ref([])

const loading = ref(true)
const loadError = ref('')
let loadVersion = 0
const load = async () => {
    const version = ++loadVersion
    const id = route.params.id
    loading.value = true
    loadError.value = ''
    playlist.value = null
    songs.value = []
    try {
        const data = await getPlaylistById(id)
        if (version !== loadVersion) return
        playlist.value = data
        songs.value = data?.songs ?? []
    } catch (error) {
        if (version === loadVersion)
            loadError.value = error.response?.data?.message || error.message || '歌单加载失败'
    } finally {
        if (version === loadVersion) loading.value = false
    }
}
watch(() => route.params.id, load, { immediate: true })

const openSong = (id) => {
    router.push(`/main/song/${id}`)
}

/** 通知 PlayerBar 播放歌曲 */
const playSong = (song) => {
    if (!requestPlaySong(song, songs.value)) return
    ElMessage.success(`正在播放：${song.name}`)
}

const playAll = () => {
    playSong(songs.value[0])
}

const goBack = () => {
    router.back()
}
</script>

<style scoped>
.playlist-detail {
    min-height: 100%;
    padding: 40px 60px 130px;
    box-sizing: border-box;
    background: linear-gradient(to bottom, #f5f7fa, #fff 450px);
}

/* 顶部 */
.playlist-header {
    max-width: 1100px;
    margin: 0 auto 40px;
    display: flex;
    gap: 35px;
}

.cover {
    width: 240px;
    height: 240px;
    flex-shrink: 0;
    overflow: hidden;
    border-radius: 10px;
    box-shadow: 0 10px 30px rgba(0, 0, 0, 0.1);
}

.cover img {
    width: 100%;
    height: 100%;
    object-fit: cover;
}

.info {
    padding-top: 8px;
}

.tag {
    display: inline-block;
    padding: 4px 10px;
    border: 1px solid #f12727;
    border-radius: 4px;
    color: #f12727;
    font-size: 12px;
}

.info h1 {
    margin: 15px 0;
    font-size: 30px;
}

.creator {
    display: flex;
    align-items: center;
    gap: 8px;
    color: #666;
    font-size: 13px;
}

.creator img {
    width: 30px;
    height: 30px;
    border-radius: 50%;
}

.date {
    color: #aaa;
    margin-left: 10px;
}

.info p {
    max-width: 700px;
    margin: 18px 0;
    color: #777;
    font-size: 13px;
    line-height: 1.8;
}

.buttons {
    display: flex;
    gap: 10px;
}

/* Tab */
.tabs {
    max-width: 1100px;
    margin: 0 auto 15px;
    display: flex;
    gap: 35px;
    border-bottom: 1px solid #eee;
}

.tab {
    padding: 0 5px 13px;
    color: #888;
    cursor: pointer;
}

.tab.active {
    color: #222;
    font-weight: 600;
    border-bottom: 3px solid #f12727;
}

/* 歌曲表格 */
.song-table {
    max-width: 1100px;
    margin: 0 auto;
}

.table-head,
.song-row {
    display: grid;
    grid-template-columns: 60px 1fr 250px 80px;
    align-items: center;
}

.table-head {
    height: 50px;
    color: #999;
    font-size: 13px;
}

.song-row {
    height: 70px;
    border-radius: 8px;
    cursor: pointer;
}

.song-row:hover {
    background: #f8f9fb;
}

.index {
    text-align: center;
    color: #aaa;
}

.title {
    display: flex;
    align-items: center;
    gap: 12px;
}

.small-cover {
    position: relative;
    width: 48px;
    height: 48px;
    overflow: hidden;
    border-radius: 5px;
}

.small-cover img {
    width: 100%;
    height: 100%;
    object-fit: cover;
}

.row-play {
    position: absolute;
    inset: 0;
    display: flex;
    align-items: center;
    justify-content: center;
    color: white;
    background: rgba(0, 0, 0, 0.45);
    opacity: 0;
}

.small-cover:hover .row-play {
    opacity: 1;
}

.song-name {
    margin-bottom: 5px;
}

.singer {
    color: #999;
    font-size: 12px;
}

.album {
    color: #666;
    font-size: 13px;
}

.duration {
    color: #999;
    font-size: 13px;
}

.not-found {
    margin: 60px auto;
    text-align: center;
    color: #909399;
}
</style>
