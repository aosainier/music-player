<template>
    <div class="home">
        <!-- Banner -->
        <section class="banner">
            <div class="banner-left">
                <div class="small-title">MUSIC FOR EVERY MOMENT</div>
                <h1>发现属于你的音乐</h1>
                <p>好音乐，让生活变得更加美好</p>
                <el-button type="danger" round @click="playSong(hotSongs[0])">
                    <el-icon>
                        <VideoPlay />
                    </el-icon>
                    开始听歌
                </el-button>
            </div>
            <div class="banner-right">
                <el-icon>
                    <Headset />
                </el-icon>
            </div>
        </section>

        <RecommendationSection class="section" />

        <!-- 推荐歌单 -->
        <section class="section">
            <div class="section-title">
                <div>
                    <h2>推荐歌单</h2>
                    <p>发现更多精彩音乐</p>
                </div>
                <span class="more" @click="goPlaylists">查看更多 →</span>
            </div>
            <div class="playlist-grid">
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
        </section>

        <!-- 歌曲列表（热门 / 新歌） -->
        <section v-for="sec in sections" :key="sec.title" class="section">
            <div class="section-title">
                <div>
                    <h2>{{ sec.title }}</h2>
                    <p>{{ sec.desc }}</p>
                </div>
            </div>
            <div class="song-list">
                <div
                    v-for="(song, index) in sec.songs"
                    :key="song.id"
                    class="song-item"
                    @dblclick="playSong(song)"
                >
                    <div class="song-index">{{ String(index + 1).padStart(2, '0') }}</div>
                    <div class="song-cover">
                        <img
                            :src="song.cover || defaultCover"
                            :alt="song.name"
                            loading="lazy"
                            @error="handleCoverError"
                        />
                        <div
                            class="song-play"
                            :class="{ 'is-playing': isSongPlaying(song) }"
                            @click.stop="toggleSong(song)"
                        >
                            <span v-if="isSongPlaying(song)" class="pause-icon"></span>
                            <span v-else class="play-triangle"></span>
                        </div>
                    </div>
                    <div class="song-info">
                        <div class="song-name">{{ song.name }}</div>
                        <div class="song-meta">
                            <span class="song-tag hot-tag">{{ sec.hotTag }}</span>
                            <span class="song-tag origin-tag">原唱</span>
                            <span class="song-singer">{{ song.artist }}</span>
                        </div>
                    </div>
                    <div class="song-actions">
                        <el-icon class="action-icon" @click.stop>
                            <Download />
                        </el-icon>
                        <el-icon class="action-icon" @click.stop>
                            <Star />
                        </el-icon>
                        <el-icon class="action-icon" @click.stop>
                            <MoreFilled />
                        </el-icon>
                    </div>
                </div>
            </div>
        </section>
    </div>
</template>

<script setup>
import { requestPlaySong } from '../utils/player'
import { ref, computed, onMounted, onBeforeUnmount } from 'vue'
import { VideoPlay, Headset, Star, Download, MoreFilled } from '@element-plus/icons-vue'
import { useRouter } from 'vue-router'
import { getSongKey } from '../utils/song'
import { handleCoverError } from '../utils/cover'
import { getSongs, getRanking } from '../api/song'
import { getPlaylists } from '../api/playlist'
import RecommendationSection from '../components/RecommendationSection.vue'
import defaultCover from '../assets/default.jpg'

const router = useRouter()

// 从接口获取数据
const playlists = ref([])
const hotSongs = ref([])
const newSongs = ref([])

// 歌曲分区配置
const sections = computed(() => [
    { title: '热门歌曲', desc: '最近大家都在听', songs: hotSongs.value, hotTag: '超70%人播放' },
    { title: '新歌推荐', desc: '最新上线的音乐', songs: newSongs.value, hotTag: '小众佳作' }
])

onMounted(async () => {
    const [pls, songs, ranking] = await Promise.all([getPlaylists(), getSongs(), getRanking()])
    playlists.value = pls.slice(0, 4)
    // 热门 = 播放次数 Top5（无播放记录时退化为最新几首，避免空区）
    const hotIds = new Set(ranking.slice(0, 5).map((s) => s.id))
    hotSongs.value = ranking.length ? ranking.slice(0, 5) : songs.slice(0, 5)
    // 新歌 = 最新入库，排除已进热门的
    newSongs.value = songs.filter((s) => !hotIds.has(s.id)).slice(0, 4)
})

const playingSongKey = ref('')

const isSongPlaying = (song) => playingSongKey.value === getSongKey(song)

// 封面播放/暂停
const toggleSong = (song) => {
    if (!song) return
    if (isSongPlaying(song)) {
        window.dispatchEvent(new CustomEvent('toggle-play'))
        return
    }
    playSong(song)
}

// 播放歌曲（由 PlayerBar 确认后再提示）
const playSong = (song) => {
    requestPlaySong(song, newSongs.value.includes(song) ? newSongs.value : hotSongs.value)
}

// 同步 PlayerBar 播放状态
const handlePlayStateChange = (event) => {
    const { songKey, playing } = event.detail || {}
    playingSongKey.value = playing ? songKey : ''
}

const openPlaylist = (id) => router.push(`/main/playlist/${id}`)

const goPlaylists = () => router.push('/main/playlists')

onMounted(() => window.addEventListener('play-state-change', handlePlayStateChange))
onBeforeUnmount(() => window.removeEventListener('play-state-change', handlePlayStateChange))
</script>

<style scoped>
.home {
    padding: 25px 35px 120px;
    box-sizing: border-box;
}

/* Banner */
.banner {
    height: 250px;
    padding: 0 70px;
    display: flex;
    align-items: center;
    justify-content: space-between;
    margin-bottom: 40px;
    border-radius: 14px;
    overflow: hidden;
    background: linear-gradient(135deg, #ffe3e7, #f3f5f8);
}

.banner-left h1 {
    margin: 10px 0;
    font-size: 32px;
    color: #222;
}

.small-title {
    color: #f12727;
    font-size: 12px;
    letter-spacing: 3px;
}

.banner-left p {
    margin: 0 0 25px;
    color: #888;
}

.banner-right {
    width: 180px;
    height: 180px;
    display: flex;
    align-items: center;
    justify-content: center;
    border-radius: 50%;
    background: rgba(255, 255, 255, 0.6);
}

.banner-right .el-icon {
    font-size: 90px;
    color: #f12727;
}

/* Section */
.section {
    margin-bottom: 45px;
}

.section-title {
    display: flex;
    justify-content: space-between;
    align-items: center;
    margin-bottom: 20px;
}

.section-title h2 {
    margin: 0 0 5px;
    font-size: 22px;
}

.section-title p {
    margin: 0;
    color: #999;
    font-size: 13px;
}

.more {
    color: #888;
    font-size: 13px;
    cursor: pointer;
}

/* 推荐歌单 */
.playlist-grid {
    display: grid;
    grid-template-columns: repeat(6, 1fr);
    gap: 20px;
}

.playlist-card {
    cursor: pointer;
}

.playlist-cover {
    position: relative;
    aspect-ratio: 1;
    overflow: hidden;
    border-radius: 9px;
}

.playlist-cover img {
    width: 100%;
    height: 100%;
    display: block;
    object-fit: cover;
    transition: transform 0.3s;
}

.playlist-card:hover img {
    transform: scale(1.06);
}

.play-count {
    position: absolute;
    right: 8px;
    top: 8px;
    padding: 4px 7px;
    border-radius: 10px;
    color: #fff;
    background: rgba(0, 0, 0, 0.55);
    font-size: 11px;
}

.playlist-play {
    position: absolute;
    right: 10px;
    bottom: 10px;
    width: 40px;
    height: 40px;
    display: flex;
    align-items: center;
    justify-content: center;
    border-radius: 50%;
    color: #f12727;
    background: #fff;
    opacity: 0;
    transition: 0.2s;
}

.playlist-card:hover .playlist-play {
    opacity: 1;
}

.playlist-name {
    margin-top: 10px;
    font-size: 14px;
    color: #333;
}

/* 歌曲列表 */
.song-list {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    column-gap: 35px;
    row-gap: 8px;
}

.song-item {
    height: 82px;
    box-sizing: border-box;
    display: flex;
    align-items: center;
    padding: 8px 12px;
    border-radius: 15px;
    cursor: default;
    transition:
        background 0.2s ease,
        box-shadow 0.2s ease;
}

.song-item:hover {
    background: #fff;
    box-shadow: 0 8px 25px rgba(0, 0, 0, 0.05);
}

.song-index {
    width: 32px;
    flex-shrink: 0;
    color: #a6a9b2;
    font-size: 13px;
    text-align: center;
}

.song-cover {
    position: relative;
    width: 66px;
    height: 66px;
    flex-shrink: 0;
    overflow: hidden;
    border-radius: 9px;
}

.song-cover img {
    width: 100%;
    height: 100%;
    display: block;
    object-fit: cover;
    transition: transform 0.25s ease;
}

.song-item:hover .song-cover img {
    transform: scale(1.04);
}

.song-play {
    position: absolute;
    inset: 0;
    display: flex;
    align-items: center;
    justify-content: center;
    background: rgba(0, 0, 0, 0.2);
    opacity: 0;
    cursor: pointer;
    transition: opacity 0.2s ease;
}

.song-item:hover .song-play,
.song-play.is-playing {
    opacity: 1;
}

.play-triangle {
    width: 0;
    height: 0;
    margin-left: 4px;
    border-top: 13px solid transparent;
    border-bottom: 13px solid transparent;
    border-left: 20px solid #fff;
    filter: drop-shadow(0 1px 2px rgba(0, 0, 0, 0.25));
}

.pause-icon {
    width: 18px;
    height: 22px;
    display: flex;
    align-items: center;
    justify-content: space-between;
}

.pause-icon::before,
.pause-icon::after {
    content: '';
    width: 5px;
    height: 20px;
    border-radius: 2px;
    background: #fff;
    box-shadow: 0 1px 2px rgba(0, 0, 0, 0.25);
}

.song-info {
    flex: 1;
    min-width: 0;
    margin-left: 14px;
}

.song-name {
    margin-bottom: 7px;
    overflow: hidden;
    white-space: nowrap;
    text-overflow: ellipsis;
    font-size: 15px;
    line-height: 20px;
    color: #30333b;
}

.song-meta {
    display: flex;
    align-items: center;
    min-width: 0;
    gap: 6px;
    overflow: hidden;
}

.song-tag {
    flex-shrink: 0;
    padding: 2px 5px;
    border-radius: 4px;
    font-size: 11px;
    line-height: 16px;
}

.hot-tag {
    color: #ff5c64;
    background: #fff0f1;
    border: 1px solid #ffd4d7;
}

.origin-tag {
    color: #f19b24;
    background: #fff8e9;
    border: 1px solid #ffe2a7;
}

.song-singer {
    min-width: 0;
    overflow: hidden;
    white-space: nowrap;
    text-overflow: ellipsis;
    color: #9699a3;
    font-size: 12px;
}

.song-actions {
    display: flex;
    align-items: center;
    gap: 18px;
    margin-left: 12px;
    flex-shrink: 0;
    color: #8d93a1;
}

.action-icon {
    font-size: 20px;
    cursor: pointer;
    opacity: 0;
    transition:
        color 0.2s ease,
        transform 0.2s ease,
        opacity 0.2s ease;
}

.song-item:hover .action-icon {
    opacity: 1;
}

.action-icon:hover {
    color: #555b68;
    transform: scale(1.08);
}

/* 响应式 */
@media (max-width: 1200px) {
    .playlist-grid {
        grid-template-columns: repeat(4, 1fr);
    }

    .song-list {
        column-gap: 20px;
    }
}

@media (max-width: 900px) {
    .playlist-grid {
        grid-template-columns: repeat(3, 1fr);
    }

    .song-list {
        grid-template-columns: 1fr;
    }
}

@media (max-width: 600px) {
    .home {
        padding: 20px 15px 120px;
    }

    .banner {
        padding: 0 30px;
    }

    .banner-right {
        width: 120px;
        height: 120px;
    }

    .banner-right .el-icon {
        font-size: 60px;
    }

    .playlist-grid {
        grid-template-columns: repeat(2, 1fr);
        gap: 15px;
    }

    .song-item {
        padding: 8px;
    }

    .song-actions {
        gap: 10px;
        margin-left: 5px;
    }

    .action-icon {
        font-size: 18px;
    }
}
</style>
