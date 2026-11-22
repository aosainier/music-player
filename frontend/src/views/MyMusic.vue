<template>
    <div class="my-music">
        <div class="library-heading">
            <div class="library-cover" :class="{ recent }">
                <img
                    v-if="headerCover"
                    :src="headerCover"
                    alt="我喜欢的音乐封面"
                    @error="coverFailed = true"
                />
                <el-icon v-else :size="45"><Clock v-if="recent" /><StarFilled v-else /></el-icon>
            </div>
            <div>
                <span class="eyebrow">我的音乐空间</span>
                <h1>{{ recent ? '最近播放' : '我喜欢的音乐' }}</h1>
                <p>{{ recent ? '重温最近听过的旋律' : '把喜欢的旋律，留在这里' }}</p>
                <span class="count"
                    >{{ songs.length }} 首{{ recent ? ' · 最多保留100首' : '' }}</span
                >
            </div>
        </div>
        <div class="library-actions">
            <el-button type="danger" round :disabled="!songs.length" @click="play(songs[0])"
                ><el-icon><VideoPlay /></el-icon>播放第一首</el-button
            ><el-button v-if="recent && songs.length" text @click="clear">清空记录</el-button
            ><span>{{
                recent ? '当前记录保存在本机浏览器' : '喜欢的歌曲保存在账号里，换设备也能看到'
            }}</span>
        </div>
        <div v-if="!songs.length" class="empty">
            <el-icon :size="42"><Clock v-if="recent" /><Star v-else /></el-icon>
            <h3>{{ recent ? '还没有播放记录' : '还没有喜欢的歌曲' }}</h3>
            <p>
                {{
                    recent
                        ? '播放歌曲后，会自动记录在这里。'
                        : '在播放器点击爱心，就能收藏喜欢的歌曲。'
                }}
            </p>
            <el-button @click="router.push('/main/songs')">去发现音乐</el-button>
        </div>
        <div v-else class="song-table">
            <div class="song-row table-heading">
                <span>#</span><span>歌曲</span><span class="album">专辑</span
                ><span class="time">{{ recent ? '播放时间' : '时长' }}</span
                ><span></span>
            </div>
            <div
                v-for="(song, index) in songs"
                :key="songIdentity(song)"
                class="song-row"
                @dblclick="play(song)"
            >
                <span class="index">{{ String(index + 1).padStart(2, '0') }}</span>
                <div class="song-info">
                    <button class="cover-play" @click="play(song)" aria-label="播放歌曲">
                        <img
                            :src="song.cover || defaultCover"
                            alt=""
                            @error="handleCoverError"
                        /><span>▶</span>
                    </button>
                    <div class="song-text">
                        <button
                            class="song-name"
                            @click="song.id && router.push('/main/song/' + song.id)"
                        >
                            {{ song.name }}
                        </button>
                        <p>{{ song.artist }}</p>
                    </div>
                </div>
                <span class="album">{{ song.album || '未知专辑' }}</span
                ><span class="time">{{
                    recent
                        ? new Date(song.playedAt).toLocaleString('zh-CN', {
                              month: '2-digit',
                              day: '2-digit',
                              hour: '2-digit',
                              minute: '2-digit'
                          })
                        : formatDuration(song.duration)
                }}</span
                ><button
                    class="heart"
                    :class="{ liked: isLiked(song) }"
                    @click="favorite(song)"
                    :title="isLiked(song) ? '取消喜欢' : '喜欢'"
                >
                    <svg
                        width="24"
                        height="24"
                        viewBox="0 0 24 24"
                        :fill="isLiked(song) ? 'currentColor' : 'none'"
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
            </div>
        </div>
    </div>
</template>
<script setup>
import { computed, ref, watch, onMounted, onUnmounted, inject } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Clock, Star, StarFilled, VideoPlay } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { librarySongs, songIdentity, clearRecent } from '../utils/musicLibrary'
import { getLikedSongs, setSongLike } from '../api/song'
import { requestPlaySong } from '../utils/player'
import { formatDuration } from '../utils/format'
import { handleCoverError, coverBackgroundColor } from '../utils/cover'
import defaultCover from '../assets/default.jpg'
const route = useRoute(),
    router = useRouter()
const recent = computed(() => route.path.endsWith('/recent'))

// 我喜欢的音乐来自服务端（跨设备跟随账号）；最近播放保持本机记录
const likedSongs = ref([])
const likedIds = computed(() => new Set(likedSongs.value.map((song) => String(song.id))))
const songs = computed(() => (recent.value ? librarySongs('recent') : likedSongs.value))

// 页头封面随最新喜欢的一首歌变化：最近播放页保持原渐变，无喜欢的歌或封面加载失败时回退
const firstLikedCover = computed(() =>
    recent.value || !likedSongs.value.length ? '' : likedSongs.value[0]?.cover || defaultCover
)
const coverFailed = ref(false)
watch(firstLikedCover, () => {
    coverFailed.value = false
})
const headerCover = computed(() => (coverFailed.value ? '' : firstLikedCover.value))
const libraryBackground = inject('libraryBackground', null)
let backgroundVersion = 0
watch(
    headerCover,
    (cover) => {
        const version = ++backgroundVersion
        if (!libraryBackground) return
        if (!cover) {
            libraryBackground.value = ''
            return
        }
        const image = new Image()
        image.crossOrigin = 'anonymous'
        image.onload = () => {
            if (version !== backgroundVersion) return
            try {
                const canvas = document.createElement('canvas')
                canvas.width = canvas.height = 24
                const context = canvas.getContext('2d', { willReadFrequently: true })
                context.drawImage(image, 0, 0, 24, 24)
                const pixels = context.getImageData(0, 0, 24, 24).data
                libraryBackground.value = coverBackgroundColor(pixels)
            } catch {
                libraryBackground.value = ''
            }
        }
        image.onerror = () => {
            if (version === backgroundVersion) libraryBackground.value = ''
        }
        image.src = cover
    },
    { immediate: true }
)
onUnmounted(() => {
    ++backgroundVersion
    if (libraryBackground) libraryBackground.value = ''
})

let likesVersion = 0
async function loadLikes() {
    const version = ++likesVersion
    try {
        const data = await getLikedSongs()
        if (version === likesVersion) likedSongs.value = data
    } catch {
        /* 失败时保留已有列表，不伪装成空收藏。 */
    }
}
function onLikeChanged(event) {
    const change = event.detail
    if (!change?.id) return
    if (!change.liked)
        likedSongs.value = likedSongs.value.filter((song) => String(song.id) !== String(change.id))
    else if (change.song)
        likedSongs.value = [
            change.song,
            ...likedSongs.value.filter((song) => String(song.id) !== String(change.id))
        ]
    loadLikes()
}
onMounted(() => {
    window.addEventListener('song-like-changed', onLikeChanged)
    loadLikes()
})
onUnmounted(() => window.removeEventListener('song-like-changed', onLikeChanged))
// 回到收藏 Tab 时刷新顺序（刚在别处点过爱心）
watch(recent, (isRecent) => {
    if (!isRecent) loadLikes()
})

function isLiked(song) {
    return likedIds.value.has(String(song.id))
}

function play(song) {
    requestPlaySong(song, songs.value)
}

async function favorite(song) {
    if (!song?.id) return
    if (!localStorage.getItem('token')) {
        ElMessage.warning('请先登录后喜欢歌曲')
        return
    }
    const next = !isLiked(song)
    try {
        const data = await setSongLike(song.id, next)
        likedSongs.value = next
            ? [{ ...song }, ...likedSongs.value]
            : likedSongs.value.filter((item) => String(item.id) !== String(song.id))
        // 广播给播放条/歌词页，同一首歌的爱心即时同步
        window.dispatchEvent(
            new CustomEvent('song-like-changed', { detail: { id: song.id, ...data } })
        )
    } catch (error) {
        ElMessage.error(error?.message || '操作失败，请稍后再试')
    }
}

async function clear() {
    try {
        await ElMessageBox.confirm('清空当前账号在本机的播放记录？', '清空记录')
        if (!clearRecent()) ElMessage.error('清空失败')
    } catch {}
}
</script>
<style scoped>
.heart svg {
    width: 24px;
    height: 24px;
    flex-shrink: 0;
}
.heart:hover,
.heart:active {
    transform: none;
}

.my-music {
    position: relative;
    z-index: 0;
    overflow: hidden;
    min-height: 100%;
    box-sizing: border-box;
    padding: 45px 55px 130px;
    background: transparent;
}
.library-heading {
    display: flex;
    align-items: center;
    gap: 28px;
    margin-bottom: 30px;
}
.library-cover {
    width: 140px;
    height: 140px;
    display: grid;
    place-items: center;
    flex-shrink: 0;
    border-radius: 18px;
    overflow: hidden;
    background: linear-gradient(135deg, #ff8594, #f12e4e);
    color: #fff;
    box-shadow: 0 10px 30px #f12e4e20;
}
.library-cover img {
    display: block;
    width: 100%;
    height: 100%;
    object-fit: cover;
}
.library-cover.recent {
    background: linear-gradient(135deg, #91acc5, #567a9c);
    box-shadow: 0 10px 30px #567a9c20;
}
.eyebrow {
    font-size: 11px;
    letter-spacing: 2px;
    font-weight: 600;
    color: #6f7a86;
}
h1 {
    font-size: 30px;
    font-weight: 700;
    margin: 8px 0 10px;
    color: #1e2a3a;
}
.library-heading p,
.count {
    font-size: 13px;
    color: #5e6975;
}
.library-actions {
    display: flex;
    align-items: center;
    gap: 12px;
    padding: 0 0 25px;
    border-bottom: 1px solid #edf0f4;
}
.library-actions > span {
    margin-left: auto;
    font-size: 11px;
    color: #878f9a;
}
.song-row {
    display: grid;
    grid-template-columns: 45px minmax(180px, 1fr) minmax(100px, 0.5fr) 145px 40px;
    align-items: center;
    gap: 16px;
    padding: 14px 12px;
    border-bottom: 1px solid #f1f3f6;
    font-size: 13px;
    color: #6e7885;
}
.song-row:not(.table-heading):hover {
    background: #f7f9fc;
}
.table-heading {
    font-size: 12px;
    font-weight: 600;
    color: #59636f;
    padding-top: 22px;
}
.song-info {
    display: flex;
    align-items: center;
    gap: 14px;
    min-width: 0;
}
.cover-play {
    position: relative;
    width: 45px;
    height: 45px;
    border: 0;
    border-radius: 7px;
    overflow: hidden;
    padding: 0;
    cursor: pointer;
    flex-shrink: 0;
}
.cover-play img {
    width: 100%;
    height: 100%;
    object-fit: cover;
}
.cover-play span {
    position: absolute;
    inset: 0;
    display: grid;
    place-items: center;
    background: #0004;
    color: #fff;
    opacity: 0;
}
.cover-play:hover span {
    opacity: 1;
}
.song-text {
    min-width: 0;
}
.song-name {
    background: none;
    border: 0;
    font: inherit;
    font-weight: 500;
    color: #2b3a4e;
    padding: 0;
    cursor: pointer;
    max-width: 100%;
    overflow: hidden;
    white-space: nowrap;
    text-overflow: ellipsis;
    text-align: left;
}
.song-text p {
    margin: 6px 0 0;
    font-size: 12px;
    color: #7d8694;
}
.album {
    overflow: hidden;
    white-space: nowrap;
    text-overflow: ellipsis;
}
.heart {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    width: 32px;
    height: 32px;
    padding: 0;
    flex-shrink: 0;
    transform: none;
    border: 0;
    background: none;
    font-size: 24px;
    color: #a9afb8;
    cursor: pointer;
}
.heart.liked {
    color: #f13c55;
}
.empty {
    text-align: center;
    padding: 70px 20px;
    color: #a1a9b4;
}
.empty h3 {
    color: #637085;
    font-size: 17px;
    font-weight: 500;
}
.empty p {
    font-size: 13px;
    margin-bottom: 25px;
}
@media (max-width: 750px) {
    .my-music {
        padding: 28px 20px 120px;
    }
    .library-cover {
        width: 90px;
        height: 90px;
    }
    .library-heading {
        gap: 18px;
    }
    h1 {
        font-size: 23px;
    }
    .album {
        display: none;
    }
    .song-row {
        grid-template-columns: 25px minmax(100px, 1fr) 95px 25px;
        gap: 9px;
    }
    .library-actions > span {
        display: none;
    }
    .time {
        font-size: 11px;
    }
}
</style>
