<template>
    <section class="theme-page" aria-labelledby="theme-title">
        <header class="theme-heading">
            <div class="heading-mark" aria-hidden="true"><el-icon><MagicStick /></el-icon></div>
            <div>
                <h1 id="theme-title">AI 主题歌单</h1>
                <p>描述此刻想听的音乐，生成适合你的歌单。</p>
            </div>
        </header>

        <div class="theme-layout">
            <div class="generator">
                <form class="prompt-panel" @submit.prevent="generate">
                    <label for="theme-query">想听什么样的歌？</label>
                    <el-input
                        id="theme-query"
                        v-model="query"
                        type="textarea"
                        :rows="3"
                        maxlength="200"
                        show-word-limit
                        resize="vertical"
                        placeholder="适合晚上一个人散步听的舒缓中文歌"
                        :disabled="generating || saving"
                    />
                    <div class="examples" aria-label="示例主题">
                        <el-button
                            v-for="example in examples"
                            :key="example"
                            round
                            :disabled="generating || saving"
                            @click="query = example"
                        >{{ example }}</el-button>
                    </div>
                    <el-button
                        class="generate-button"
                        type="danger"
                        native-type="submit"
                        :loading="generating"
                        :disabled="!query.trim() || saving"
                        round
                    ><el-icon><MagicStick /></el-icon>生成歌单</el-button>
                </form>

                <el-alert v-if="generationError" :title="generationError" type="error" :closable="false" show-icon />
                <div v-if="generating" class="result-panel" aria-live="polite">
                    <p>正在曲库中匹配歌曲…</p>
                    <el-skeleton :rows="4" animated />
                </div>

                <section v-else-if="result" class="result-panel" aria-labelledby="result-title">
                    <div class="section-head">
                        <h2 id="result-title">生成结果</h2>
                        <span>{{ matches.length }} 首歌曲</span>
                    </div>
                    <p class="result-prompt">{{ generatedQuery }}</p>
                    <dl v-if="intentTags.length" class="intent-tags" aria-label="解析结果">
                        <div v-for="tag in intentTags" :key="tag.label">
                            <dt>{{ tag.label }}</dt>
                            <dd>{{ tag.value }}</dd>
                        </div>
                    </dl>
                    <template v-if="matches.length">
                        <div class="result-actions">
                            <label class="title-field" for="theme-name">
                                歌单名称
                                <el-input id="theme-name" v-model="title" maxlength="80" :disabled="saving || savedId != null" />
                            </label>
                            <div class="action-buttons">
                                <el-button round @click="playAll(matches)">
                                    <el-icon><VideoPlay /></el-icon>播放全部
                                </el-button>
                                <el-button
                                    type="danger"
                                    round
                                    :loading="saving"
                                    :disabled="!title.trim() || savedId != null"
                                    @click="save"
                                ><el-icon><Check v-if="savedId != null" /><Plus v-else /></el-icon>{{ savedId != null ? '已保存' : '保存歌单' }}</el-button>
                            </div>
                        </div>
                        <el-alert v-if="saveError" :title="saveError" type="error" :closable="false" show-icon />
                        <ThemeTrackList :items="matches" @play="play($event, matches)" />
                    </template>
                    <el-empty v-else description="暂无匹配歌曲，试试调整主题" :image-size="80" />
                </section>
            </div>

            <aside class="saved-panel" aria-labelledby="saved-title">
                <div class="section-head">
                    <h2 id="saved-title">我的主题歌单</h2>
                    <el-button text :loading="listLoading" aria-label="刷新歌单列表" @click="loadSaved">
                        <el-icon><Refresh /></el-icon>
                    </el-button>
                </div>
                <el-skeleton v-if="listLoading" :rows="3" animated />
                <div v-else-if="listError" class="playlist-error">
                    <el-alert :title="listError" type="error" :closable="false" show-icon />
                    <el-button text @click="loadSaved">重试</el-button>
                </div>
                <el-empty v-else-if="!savedLists.length" description="暂未保存主题歌单" :image-size="64" />
                <ul v-else class="saved-list">
                    <li v-for="item in savedLists" :key="item.id">
                        <button
                            class="saved-songlist"
                            :class="{ selected: selectedId === item.id }"
                            :aria-pressed="selectedId === item.id"
                            type="button"
                            @click="openSaved(item.id)"
                        >
                            <span class="saved-mark" aria-hidden="true"><el-icon><Collection /></el-icon></span>
                            <span class="saved-info">
                                <strong>{{ item.title }}</strong>
                                <small>{{ item.songCount }} 首歌曲</small>
                            </span>
                        </button>
                    </li>
                </ul>

                <section v-if="selectedId != null" class="saved-detail" aria-label="已保存歌单详情">
                    <el-skeleton v-if="detailLoading" :rows="3" animated />
                    <el-alert v-else-if="detailError" :title="detailError" type="error" :closable="false" show-icon />
                    <template v-else-if="selected">
                        <h3>{{ selected.title }}</h3>
                        <p v-if="selected.query" class="result-prompt">{{ selected.query }}</p>
                        <div v-if="savedTracks.length">
                            <el-button type="danger" round @click="playAll(savedTracks)"><el-icon><VideoPlay /></el-icon>播放全部</el-button>
                            <ThemeTrackList :items="savedTracks" @play="play($event, savedTracks)" />
                        </div>
                        <el-empty v-else description="暂无可播放歌曲" :image-size="56" />
                    </template>
                </section>
            </aside>
        </div>
    </section>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { MagicStick, VideoPlay, Plus, Check, Collection, Refresh } from '@element-plus/icons-vue'
import ThemeTrackList from '../components/ThemeTrackList.vue'
import { generateThemePlaylist, saveThemePlaylist, getThemePlaylists, getThemePlaylist } from '../api/themePlaylist'
import { currentSession, sameSession, sameAuthContext } from '../api/sessionRefresh'
import { currentProfile } from '../utils/userProfile'
import { requestPlaySong } from '../utils/player'

const examples = ['适合散步的舒缓中文歌', '学习时听的轻柔钢琴曲', '运动时听的节奏感强的歌']
const intentLabels = { language: '语种', tempo: '节奏', scene: '场景', mood: '情绪' }
const query = ref('')
const generatedQuery = ref('')
const title = ref('')
const result = ref(null)
const generationError = ref('')
const generating = ref(false)
const saving = ref(false)
const saveError = ref('')
const savedId = ref(null)
const savedLists = ref([])
const listLoading = ref(false)
const listError = ref('')
const selectedId = ref(null)
const selected = ref(null)
const detailLoading = ref(false)
const detailError = ref('')

const matches = computed(() => (result.value?.songs || []).filter((item) => item.song?.id != null))
const savedTracks = computed(() => (selected.value?.songs || []).filter((song) => song?.id != null).map((song) => ({ song })))
const intentTags = computed(() => Object.entries(intentLabels)
    .filter(([key]) => result.value?.intent?.[key])
    .map(([key, label]) => ({ label, value: result.value.intent[key] })))

let session = currentSession()
let generationRequest
let saveRequest
let listRequest
let detailRequest

const isActive = (request, expected) => !request.signal.aborted && sameSession(expected, currentSession())
const errorMessage = (error, fallback) => error?.response?.data?.message || error?.message || fallback

function clearData() {
    generationRequest?.abort()
    saveRequest?.abort()
    listRequest?.abort()
    detailRequest?.abort()
    query.value = ''
    generatedQuery.value = ''
    title.value = ''
    result.value = null
    generating.value = saving.value = listLoading.value = detailLoading.value = false
    generationError.value = saveError.value = listError.value = detailError.value = ''
    savedId.value = selectedId.value = selected.value = null
    savedLists.value = []
}

function syncSession() {
    const actual = currentSession()
    if (!sameAuthContext(session, actual)) {
        session = actual
        clearData()
        loadSaved()
        return false
    }
    return Boolean(actual)
}

async function generate() {
    if (!syncSession() || !query.value.trim() || saving.value || generating.value) return
    const expected = session
    const prompt = query.value.trim()
    generationRequest?.abort()
    const controller = new AbortController()
    generationRequest = controller
    generating.value = true
    generationError.value = saveError.value = ''
    result.value = null
    savedId.value = null
    try {
        const data = await generateThemePlaylist({ query: prompt, limit: 12 }, expected, controller.signal)
        if (!isActive(controller, expected)) return
        generatedQuery.value = prompt
        title.value = (data?.title || prompt).slice(0, 80)
        result.value = data
    } catch (error) {
        if (isActive(controller, expected)) generationError.value = errorMessage(error, '生成歌单失败，请重试')
    } finally {
        if (generationRequest === controller) generating.value = false
    }
}

async function save() {
    if (!syncSession() || saving.value || savedId.value != null || !matches.value.length || !title.value.trim()) return
    const expected = session
    const controller = new AbortController()
    saveRequest = controller
    saving.value = true
    saveError.value = ''
    try {
        const data = await saveThemePlaylist({
            title: title.value.trim(),
            query: generatedQuery.value,
            songIds: matches.value.map((item) => item.song.id)
        }, expected, controller.signal)
        if (!isActive(controller, expected)) return
        savedId.value = data.id
        await loadSaved()
    } catch (error) {
        if (isActive(controller, expected)) saveError.value = errorMessage(error, '保存失败，请重试')
    } finally {
        if (saveRequest === controller) saving.value = false
    }
}

async function loadSaved() {
    listRequest?.abort()
    const controller = new AbortController()
    listRequest = controller
    const expected = session
    listError.value = ''
    if (!sameSession(expected, currentSession())) {
        savedLists.value = []
        listLoading.value = false
        return
    }
    listLoading.value = true
    try {
        const rows = await getThemePlaylists(expected, controller.signal)
        if (isActive(controller, expected)) savedLists.value = Array.isArray(rows) ? rows : []
    } catch (error) {
        if (isActive(controller, expected)) listError.value = errorMessage(error, '主题歌单加载失败')
    } finally {
        if (listRequest === controller) listLoading.value = false
    }
}

async function openSaved(id) {
    if (!syncSession()) return
    const expected = session
    detailRequest?.abort()
    const controller = new AbortController()
    detailRequest = controller
    selectedId.value = id
    selected.value = null
    detailError.value = ''
    detailLoading.value = true
    try {
        const data = await getThemePlaylist(id, expected, controller.signal)
        if (isActive(controller, expected)) selected.value = data
    } catch (error) {
        if (isActive(controller, expected)) detailError.value = errorMessage(error, '歌单详情加载失败')
    } finally {
        if (detailRequest === controller) detailLoading.value = false
    }
}

function play(song, items) {
    if (syncSession()) requestPlaySong(song, items.map((item) => item.song))
}

function playAll(items) {
    if (items.length) play(items[0].song, items)
}

function onStorage(event) {
    if (event.storageArea === localStorage) syncSession()
}

watch(currentProfile, syncSession)
onMounted(() => {
    window.addEventListener('storage', onStorage)
    loadSaved()
})
onBeforeUnmount(() => {
    window.removeEventListener('storage', onStorage)
    clearData()
})
</script>

<style scoped>
.theme-page {
    max-width: 1280px;
    margin: 0 auto;
    padding: clamp(20px, 4vw, 42px);
    color: #2e3b4d;
}
.theme-heading {
    display: flex;
    align-items: center;
    gap: 16px;
    margin-bottom: 28px;
}
.heading-mark {
    width: 52px;
    height: 52px;
    display: grid;
    flex-shrink: 0;
    place-items: center;
    background: #fce6ea;
    color: #e94860;
    border-radius: 15px;
    font-size: 26px;
}
h1 { margin: 0 0 7px; font-size: 28px; }
.theme-heading p { margin: 0; color: #788493; font-size: 14px; }
.theme-layout {
    display: grid;
    grid-template-columns: minmax(0, 1.8fr) minmax(280px, 1fr);
    gap: 24px;
    align-items: start;
}
.generator { display: grid; gap: 20px; min-width: 0; }
.prompt-panel,
.result-panel,
.saved-panel {
    padding: 22px;
    border: 1px solid #e8ecf1;
    border-radius: 15px;
    background: #fff;
    min-width: 0;
}
.prompt-panel { display: grid; gap: 14px; background: #f9f5f6; }
.prompt-panel label { font-size: 16px; font-weight: 600; }
.examples { display: flex; flex-wrap: wrap; gap: 7px; }
.examples .el-button { margin: 0; }
.generate-button { justify-self: start; }
.el-icon { margin-right: 5px; }
.heading-mark .el-icon,
.saved-mark .el-icon { margin: 0; }
.section-head { display: flex; justify-content: space-between; align-items: center; gap: 12px; }
.section-head h2 { margin: 0; font-size: 20px; }
.section-head > span { color: #8793a0; font-size: 13px; }
.result-prompt { color: #748191; overflow-wrap: anywhere; font-size: 13px; }
.intent-tags { display: flex; flex-wrap: wrap; gap: 9px; margin: 16px 0; }
.intent-tags div { display: flex; gap: 7px; background: #f0f3f6; padding: 6px 11px; border-radius: 15px; font-size: 12px; }
.intent-tags dt { color: #788493; }
.intent-tags dd { margin: 0; color: #45576d; font-weight: 500; }
.result-actions { display: flex; align-items: end; justify-content: space-between; flex-wrap: wrap; gap: 10px; margin: 18px 0; }
.title-field { display: grid; gap: 6px; flex: 1; min-width: 170px; font-size: 12px; color: #788493; }
.action-buttons { display: flex; flex-wrap: wrap; gap: 6px; }
.action-buttons .el-button { margin: 0; }
.saved-list { margin: 14px 0 0; padding: 0; list-style: none; }
.saved-songlist { display: flex; align-items: center; gap: 12px; text-align: left; width: 100%; min-width: 0; padding: 10px; border: 0; border-radius: 9px; background: transparent; color: #354559; cursor: pointer; }
.saved-songlist:hover, .saved-songlist.selected { background: #f8eef1; }
.saved-mark { width: 38px; height: 38px; flex-shrink: 0; display: grid; place-items: center; background: #fce6ea; color: #e94860; border-radius: 10px; font-size: 19px; }
.saved-info { display: grid; gap: 5px; min-width: 0; }
.saved-info strong, .saved-info small { white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.saved-info strong { font-size: 14px; font-weight: 600; }
.saved-info small { color: #83909e; font-size: 12px; }
.saved-detail { margin-top: 20px; border-top: 1px solid #eef0f2; padding-top: 18px; }
.saved-detail h3 { margin: 0; font-size: 16px; overflow-wrap: anywhere; }
.saved-detail :deep(.theme-track) { grid-template-columns: 18px 38px minmax(0, 1fr) 20px; gap: 7px; }
.saved-detail :deep(.theme-track img) { width: 38px; height: 38px; }
.saved-detail :deep(.track-reason) { display: none; }
@media (max-width: 1050px) {
    .theme-layout { grid-template-columns: minmax(0, 1fr); }
}
@media (max-width: 600px) {
    .prompt-panel, .result-panel, .saved-panel { padding: 13px; }
}
</style>
