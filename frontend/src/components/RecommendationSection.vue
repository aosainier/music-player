<template>
    <section class="recommendations">
        <h2>{{ title }}</h2>
        <el-skeleton v-if="loading" :rows="2" animated />
        <div v-else-if="loadError" class="load-error">
            <span role="status">{{ loadError }}</span>
            <el-button link type="primary" @click="load">重试</el-button>
        </div>
        <p v-else-if="!items.length" class="empty">暂无{{ title }}</p>
        <ul v-else class="track-list">
            <li v-for="{ song, reason } in items" :key="song.id">
                <button
                    type="button"
                    class="track"
                    :aria-label="`播放${song.name}`"
                    @click="play(song)"
                >
                    <img :src="song.cover || defaultCover" alt="" loading="lazy" @error="handleCoverError" />
                    <span class="track-info">
                        <span class="track-name">{{ song.name }}</span>
                        <span class="track-meta">{{ song.artist }}<template v-if="reason"> · {{ reason }}</template></span>
                    </span>
                    <el-icon class="play-icon" aria-hidden="true"><VideoPlay /></el-icon>
                </button>
            </li>
        </ul>
    </section>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { VideoPlay } from '@element-plus/icons-vue'
import { getDailyRecommendations, getSimilarSongs } from '../api/recommendation'
import { currentSession, sameAuthContext } from '../api/sessionRefresh'
import defaultCover from '../assets/default.jpg'
import { handleCoverError } from '../utils/cover'
import { requestPlaySong } from '../utils/player'

const props = defineProps({
    songId: { type: [Number, String], default: null }
})
const items = ref([])
const loading = ref(false)
const loadError = ref('')
const title = computed(() => props.songId == null ? '每日推荐' : '相似歌曲')
let pendingRequest
let session

async function load() {
    pendingRequest?.abort()
    const controller = new AbortController()
    pendingRequest = controller
    const auth = currentSession()
    session = auth
    const songId = props.songId
    loading.value = true
    loadError.value = ''
    items.value = []

    try {
        const options = { signal: controller.signal }
        const result = songId == null
            ? await getDailyRecommendations(options)
            : await getSimilarSongs(songId, options)
        if (controller.signal.aborted || (songId == null && !sameAuthContext(auth, currentSession()))) return
        items.value = (result ?? []).filter((item) => item.song?.id != null)
    } catch {
        if (!controller.signal.aborted) loadError.value = `${title.value}加载失败`
    } finally {
        if (!controller.signal.aborted) loading.value = false
    }
}

function play(song) {
    if (props.songId == null && !sameAuthContext(session, currentSession())) {
        load()
        return
    }
    requestPlaySong(song, items.value.map((item) => item.song))
}

function refreshOnSessionChange(event) {
    if (props.songId == null && event.storageArea === localStorage &&
        !sameAuthContext(session, currentSession())) load()
}

watch(() => props.songId, load, { immediate: true })
onMounted(() => window.addEventListener('storage', refreshOnSessionChange))
onBeforeUnmount(() => {
    pendingRequest?.abort()
    window.removeEventListener('storage', refreshOnSessionChange)
})
</script>

<style scoped>
.recommendations h2 {
    margin: 0 0 18px;
    font-size: 22px;
}

.track-list {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 8px 20px;
    margin: 0;
    padding: 0;
    list-style: none;
}

.track {
    display: flex;
    align-items: center;
    gap: 12px;
    width: 100%;
    min-width: 0;
    padding: 8px;
    border: 0;
    border-radius: 10px;
    background: transparent;
    color: #30333b;
    text-align: left;
    cursor: pointer;
}

.track:hover,
.track:focus-visible {
    background: #f8f5f6;
}

.track img {
    width: 48px;
    height: 48px;
    border-radius: 8px;
    object-fit: cover;
}

.track-info {
    display: grid;
    flex: 1;
    min-width: 0;
    gap: 4px;
}

.track-name,
.track-meta {
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
}

.track-name {
    font-size: 15px;
    font-weight: 600;
}

.track-meta,
.load-error,
.empty {
    color: #696e78;
    font-size: 13px;
}

.play-icon {
    color: #e94860;
    font-size: 22px;
}

.load-error {
    display: flex;
    align-items: center;
    gap: 12px;
}

@media (max-width: 760px) {
    .track-list {
        grid-template-columns: minmax(0, 1fr);
    }
}
</style>
