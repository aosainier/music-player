<template>
    <el-dialog
        v-model="visible"
        title="提交单行歌词纠错"
        width="min(480px, calc(100vw - 32px))"
        append-to-body
        :z-index="11000"
        :close-on-press-escape="!sending"
        :close-on-click-modal="false"
        :show-close="!sending"
    >
        <el-form v-if="target" label-position="top" @submit.prevent="submit">
            <el-form-item label="原歌词">
                <blockquote class="original-lyric">{{ target.originalText }}</blockquote>
            </el-form-item>
            <el-form-item label="建议歌词">
                <el-input v-model="suggestion" maxlength="1000" show-word-limit :disabled="sending" />
            </el-form-item>
        </el-form>
        <template #footer>
            <el-button :disabled="sending" @click="visible = false">取消</el-button>
            <el-button type="primary" :disabled="!canSubmit" :loading="sending" @click="submit">
                提交建议
            </el-button>
        </template>
    </el-dialog>
</template>

<script setup>
import { computed, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { submitLyricCorrection } from '../api/lyricEditor'
import { currentSession } from '../api/sessionRefresh'

const visible = ref(false)
const sending = ref(false)
const target = ref(null)
const suggestion = ref('')
const canSubmit = computed(() => {
    const text = suggestion.value.trim()
    return Boolean(target.value && text && text !== target.value.originalText)
})
let session = null

function open(songId, line) {
    if (sending.value || !songId || !Number.isFinite(line?.start) || !line.text) return
    session = currentSession()
    if (!session) {
        ElMessage.warning('请登录后提交纠错')
        return
    }
    target.value = { songId, timestampMs: Math.round(line.start * 1000), originalText: line.text }
    suggestion.value = line.text
    visible.value = true
}

async function submit() {
    if (!canSubmit.value || sending.value) return
    sending.value = true
    try {
        await submitLyricCorrection({ ...target.value, suggestedText: suggestion.value.trim() }, session)
        visible.value = false
        ElMessage.success('纠错建议已提交')
    } catch (error) {
        ElMessage.error(error?.response?.data?.message || error?.message || '提交纠错失败')
    } finally {
        sending.value = false
    }
}

defineExpose({ open })
</script>

<style scoped>
.original-lyric {
    margin: 0;
    color: var(--el-text-color-secondary);
    overflow-wrap: anywhere;
}
</style>
