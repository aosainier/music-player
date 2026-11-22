import { reactive, computed, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { getSongLike, setSongLike } from '../api/song'

const states = reactive({})
const requests = new Map()
const keyOf = (id) => `${localStorage.getItem('current_user_id') || 'guest'}:${id}`
function state(id) {
    const key = keyOf(id)
    if (!states[key]) {
        let saved = null
        try {
            saved = JSON.parse(localStorage.getItem(`song-like:${key}`) || 'null')
        } catch {}
        states[key] = {
            liked: Boolean(saved?.liked),
            likeCount: Number(saved?.likeCount) || 0,
            ready: Boolean(saved),
            busy: false,
            version: 0
        }
    }
    return states[key]
}
function apply(id, data) {
    const entry = state(id)
    entry.liked = Boolean(data?.liked)
    entry.likeCount = Number(data?.likeCount) || 0
    entry.ready = true
    try {
        localStorage.setItem(
            `song-like:${keyOf(id)}`,
            JSON.stringify({ liked: entry.liked, likeCount: entry.likeCount })
        )
    } catch {}
}
window.addEventListener('song-like-changed', (event) => {
    if (event.detail?.id != null) {
        state(event.detail.id).version++
        apply(event.detail.id, event.detail)
    }
})
async function load(id) {
    if (!id) return
    const key = keyOf(id),
        entry = state(id),
        version = entry.version
    if (requests.has(key)) return requests.get(key)
    const job = getSongLike(id)
        .then((data) => {
            if (entry.version === version && keyOf(id) === key) apply(id, data)
        })
        .catch(() => {})
        .finally(() => requests.delete(key))
    requests.set(key, job)
    return job
}
export function useSongLike(getSong) {
    const entry = computed(() => state(getSong()?.id))
    watch(() => getSong()?.id, load, { immediate: true })
    async function toggle() {
        const id = getSong()?.id,
            account = keyOf(id),
            current = entry.value
        if (!id || current.busy) return
        if (!localStorage.getItem('token')) {
            ElMessage.warning('请先登录后喜欢歌曲')
            return
        }
        current.busy = true
        try {
            if (!current.ready) {
                await load(id)
                if (!current.ready) throw new Error('喜欢状态加载失败，请稍后重试')
            }
            const data = await setSongLike(id, !current.liked)
            if (keyOf(id) !== account) return
            current.version++
            apply(id, data)
            window.dispatchEvent(
                new CustomEvent('song-like-changed', {
                    detail: { id, ...data, song: { ...getSong() } }
                })
            )
        } catch (error) {
            ElMessage.error(
                error.response?.data?.message || error.message || '操作失败，请稍后再试'
            )
        } finally {
            current.busy = false
        }
    }
    return {
        liked: computed(() => entry.value.liked),
        likeCount: computed(() => entry.value.likeCount),
        ready: computed(() => entry.value.ready),
        busy: computed(() => entry.value.busy),
        toggle
    }
}
