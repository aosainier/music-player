<template>
    <el-dialog v-model="visible" :title="editor?.songName || '歌词校对'" width="min(880px, 94vw)"
        append-to-body destroy-on-close :close-on-click-modal="false" :close-on-press-escape="!saving"
        :show-close="!saving" @closed="clearAudio">
        <div v-if="loading || error" v-loading="loading" class="editor-state">
            <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon />
        </div>
        <template v-else-if="editor">
            <div v-if="editor.previewUrl" class="audio-row">
                <audio v-if="audioUrl" ref="audio" :src="audioUrl" controls preload="metadata"
                    @timeupdate="stopAtPreviewEnd" />
                <el-button v-else :loading="audioLoading" @click="previewAt()">加载试听</el-button>
            </div>
            <el-tabs v-model="tab" @tab-change="loadRecords">
                <el-tab-pane label="校对歌词" name="lyrics">
                    <div class="editor-actions">
                        <el-form-item label="整体偏移（秒）">
                            <el-input-number v-model="offset" :min="-300" :max="300" :step="0.1"
                                :precision="3" controls-position="right" :disabled="saving" />
                        </el-form-item>
                        <el-button :disabled="saving" @click="addLine">添加一行</el-button>
                    </div>
                    <el-table :data="timedLines" max-height="370" empty-text="暂无定时歌词，可添加一行">
                        <el-table-column label="时间（毫秒）" width="170">
                            <template #default="{ row }">
                                <el-input-number v-model="row.timestampMs" :min="0" :max="MAX_TIMESTAMP_MS" :step="100"
                                    controls-position="right" :disabled="saving" />
                            </template>
                        </el-table-column>
                        <el-table-column label="歌词" min-width="190">
                            <template #default="{ row }">
                                <el-input v-model="row.text" maxlength="1000" :disabled="saving" />
                            </template>
                        </el-table-column>
                        <el-table-column label="操作" width="122">
                            <template #default="{ row }">
                                <el-button link type="primary" :disabled="!editor.previewUrl || audioLoading"
                                    @click="previewLine(row)">试听</el-button>
                                <el-button link type="danger" :disabled="saving" @click="deleteLine(row.key)">删除</el-button>
                            </template>
                        </el-table-column>
                    </el-table>
                </el-tab-pane>
                <el-tab-pane label="用户纠错" name="corrections">
                    <el-table v-loading="recordLoading" :data="records" empty-text="暂无用户纠错" max-height="370">
                        <el-table-column prop="timestampMs" label="时间（毫秒）" width="116" />
                        <el-table-column prop="originalText" label="原歌词" min-width="140" show-overflow-tooltip />
                        <el-table-column prop="suggestedText" label="建议歌词" min-width="140" show-overflow-tooltip />
                        <el-table-column label="状态" width="89">
                            <template #default="{ row }">{{ correctionStatus[row.status] || row.status }}</template>
                        </el-table-column>
                        <el-table-column label="操作" width="152">
                            <template #default="{ row }">
                                <template v-if="row.status === 'PENDING'">
                                    <el-button link type="primary" :disabled="saving" @click="review(row, true)">采纳</el-button>
                                    <el-button link type="info" :disabled="saving" @click="review(row, false)">驳回</el-button>
                                </template>
                            </template>
                        </el-table-column>
                    </el-table>
                </el-tab-pane>
                <el-tab-pane label="版本历史" name="versions">
                    <el-table v-loading="recordLoading" :data="records" empty-text="暂无歌词历史" max-height="365">
                        <el-table-column type="expand">
                            <template #default="{ row }"><pre class="version-content">{{ row.lrcContent }}</pre></template>
                        </el-table-column>
                        <el-table-column label="保存时间" min-width="155">
                            <template #default="{ row }">{{ formatDate(row.createdAt) }}</template>
                        </el-table-column>
                        <el-table-column label="来源" min-width="120">
                            <template #default="{ row }">{{ versionAction[row.action] || row.action }}</template>
                        </el-table-column>
                        <el-table-column label="操作" width="118">
                            <template #default="{ row }">
                                <el-button link type="warning" :disabled="saving" @click="restore(row)">回滚至此版</el-button>
                            </template>
                        </el-table-column>
                    </el-table>
                </el-tab-pane>
            </el-tabs>
            <el-pagination v-if="tab !== 'lyrics' && total > 20" :current-page="page" :page-size="20"
                :total="total" layout="total, prev, pager, next" @current-change="(value) => loadRecords(tab, value)" />
        </template>
        <template #footer>
            <el-button :disabled="saving" @click="visible = false">关闭</el-button>
            <el-button v-if="editor && tab === 'lyrics'" type="primary" :loading="saving"
                :disabled="!canSave" @click="publish">发布新版本</el-button>
        </template>
    </el-dialog>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
    fetchLyricEditorAudio, getLyricEditor, listLyricEditorRecords, reviewLyricCorrection,
    rollbackLyricVersion, saveLyricEditor
} from '../api/lyricEditor'
import {
    MAX_TIMESTAMP_MS, lyricPreviewRange, parseEditableLyrics, renderEditableLyrics, validLyricLine
} from '../utils/lyricEditorFormat'

const emit = defineEmits(['updated'])
const visible = ref(false)
const loading = ref(false)
const saving = ref(false)
const error = ref('')
const editor = ref(null)
const lines = ref([])
const offset = ref(0)
const tab = ref('lyrics')
const records = ref([])
const total = ref(0)
const page = ref(1)
const recordLoading = ref(false)
const audio = ref(null)
const audioUrl = ref('')
const audioLoading = ref(false)
let nextKey = 0
let activeOpen = 0
let recordRequest = 0
let audioRequest = null
let previewEnd = null
const correctionStatus = { PENDING: '待处理', APPLIED: '已采纳', DISMISSED: '已驳回' }
const versionAction = {
    BASELINE: '初始版本', EDIT: '人工校对', CORRECTION: '采纳纠错', ROLLBACK: '回滚', REVIEW: '人工复核'
}
const timedLines = computed(() => lines.value.filter((line) => !('raw' in line)))
const canSave = computed(() =>
    Boolean(editor.value) && Number.isFinite(offset.value) && Math.abs(offset.value) <= 300 && timedLines.value.length > 0 &&
    timedLines.value.every(validLyricLine))
const formatDate = (value) => value ? String(value).replace('T', ' ').slice(0, 19) : '—'
const errorMessage = (value, fallback) => value?.response?.data?.message || value?.message || fallback

function useEditor(data) {
    editor.value = data
    lines.value = parseEditableLyrics(data.lrcContent)
    nextKey = lines.value.length
    offset.value = Number(data.lyricOffset || 0)
}

async function open(songId) {
    clearAudio()
    const version = ++activeOpen
    visible.value = true
    editor.value = null
    error.value = ''
    loading.value = true
    tab.value = 'lyrics'
    records.value = []
    total.value = 0
    try {
        const data = await getLyricEditor(songId)
        if (version === activeOpen && visible.value) useEditor(data)
    } catch (failure) {
        if (version === activeOpen && visible.value) error.value = errorMessage(failure, '加载歌词失败')
    } finally {
        if (version === activeOpen) loading.value = false
    }
}

function addLine() {
    const previous = timedLines.value.at(-1)
    const timestampMs = Math.min(MAX_TIMESTAMP_MS, Math.max(0, (previous?.timestampMs ?? -1000) + 1000))
    lines.value.push({ key: nextKey++, timestampMs, text: '' })
}

function deleteLine(key) {
    lines.value = lines.value.filter((item) => item.key !== key)
}

function clearAudio() {
    audioRequest?.abort()
    audioRequest = null
    previewEnd = null
    audio.value?.pause()
    if (audioUrl.value.startsWith('blob:')) URL.revokeObjectURL(audioUrl.value)
    audioUrl.value = ''
    audioLoading.value = false
}

function stopAtPreviewEnd() {
    if (previewEnd !== null && audio.value?.currentTime >= previewEnd) {
        audio.value.pause()
        previewEnd = null
    }
}

function previewLine(row) {
    if (!Number.isInteger(row.timestampMs)) return
    return previewAt(row.timestampMs)
}

function playPreview(range) {
    previewEnd = range.end
    audio.value.currentTime = range.start
    return audio.value.play()
}

async function previewAt(timestampMs) {
    if (!editor.value?.previewUrl || audioLoading.value) return
    const range = timestampMs === undefined
        ? { start: 0, end: null }
        : lyricPreviewRange(timestampMs, timedLines.value, Number(offset.value) || 0)
    if (!range) {
        ElMessage.warning('这一行在音频开始前，无法试听')
        return
    }
    const version = activeOpen
    const controller = new AbortController()
    audioRequest = controller
    audioLoading.value = true
    try {
        if (!audioUrl.value) {
            const url = editor.value.previewUrl
            if (/^\/creator\/songs\/\d+\/lyric-editor\/audio$/.test(url)) {
                const response = await fetchLyricEditorAudio(editor.value.songId, controller.signal)
                if (controller.signal.aborted) return
                audioUrl.value = URL.createObjectURL(response.data)
            } else {
                audioUrl.value = url
            }
            await nextTick()
        }
        if (version !== activeOpen || controller.signal.aborted || !audio.value) return
        try {
            await playPreview(range)
        } catch (failure) {
            if (controller.signal.aborted || audioUrl.value.startsWith('blob:') ||
                (!audio.value?.error && failure?.name !== 'NotSupportedError')) throw failure

            const fresh = await getLyricEditor(editor.value.songId)
            if (version !== activeOpen || controller.signal.aborted || !fresh.previewUrl) return
            audioUrl.value = fresh.previewUrl
            await nextTick()
            if (controller.signal.aborted || !audio.value) return
            await playPreview(range)
        }
    } catch (failure) {
        if (!controller.signal.aborted) ElMessage.error(errorMessage(failure, '试听失败'))
    } finally {
        if (audioRequest === controller) {
            audioRequest = null
            audioLoading.value = false
        }
    }
}

async function loadRecords(kind, nextPage = 1) {
    const requestId = ++recordRequest
    records.value = []
    total.value = 0
    page.value = nextPage
    recordLoading.value = false
    if (kind === 'lyrics' || !editor.value) return
    const songId = editor.value.songId
    recordLoading.value = true
    try {
        const data = await listLyricEditorRecords(songId, kind, nextPage)
        if (requestId !== recordRequest || editor.value?.songId !== songId || tab.value !== kind) return
        records.value = data?.items || []
        total.value = data?.total || 0
    } catch (failure) {
        if (requestId === recordRequest) ElMessage.error(errorMessage(failure, '加载歌词记录失败'))
    } finally {
        if (requestId === recordRequest) recordLoading.value = false
    }
}

async function edit(action, message, preserveDraft = false) {
    if (saving.value || !editor.value) return
    saving.value = true
    try {
        const data = await action(editor.value)
        if (preserveDraft && data.revision === editor.value.revision) editor.value = data
        else useEditor(data)
        emit('updated', editor.value.songId)
        ElMessage.success(message)
        if (tab.value !== 'lyrics') await loadRecords(tab.value, page.value)
    } catch (failure) {
        ElMessage.error(errorMessage(failure, '更新歌词失败'))
    } finally {
        saving.value = false
    }
}

function publish() {
    if (!canSave.value) return
    return edit(({ revision, songId }) => saveLyricEditor(songId, {
        revision, lrcContent: renderEditableLyrics(lines.value), lyricOffset: offset.value
    }), '歌词新版本已发布')
}

async function review(row, approve) {
    try {
        await ElMessageBox.confirm(approve ? '采纳后将发布歌词新版本，当前未保存的校对内容将被替换。' : '驳回该条纠错建议？',
            approve ? '采纳纠错' : '驳回纠错', { type: 'warning' })
    } catch { return }
    return edit(({ revision, songId }) =>
        reviewLyricCorrection(songId, row.id, { revision, approve }), approve ? '纠错已发布' : '纠错已驳回', !approve)
}

async function restore(row) {
    try {
        await ElMessageBox.confirm('恢复此版本的歌词与整体偏移，替换当前未保存的校对内容，并保存回滚记录。', '回滚歌词', { type: 'warning' })
    } catch { return }
    return edit(({ revision, songId }) => rollbackLyricVersion(songId, row.id, revision), '歌词已回滚')
}

onBeforeUnmount(clearAudio)
defineExpose({ open })
</script>

<style scoped>
.editor-state { display: grid; min-height: 96px; align-items: center; }
.audio-row { margin-bottom: 12px; }
.audio-row audio { width: 100%; }
.editor-actions { display: flex; flex-wrap: wrap; gap: 12px; align-items: flex-start; }
.version-content { max-height: 220px; margin: 8px 16px; overflow: auto; white-space: pre-wrap; }
</style>
