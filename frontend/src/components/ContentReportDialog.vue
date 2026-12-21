<template>
    <el-dialog
        v-model="visible"
        :title="target ? `举报${target.label}` : '举报内容'"
        width="min(480px, calc(100vw - 32px))"
        append-to-body
        :z-index="11000"
        :close-on-click-modal="false"
        :close-on-press-escape="!sending"
        :show-close="!sending"
    >
        <el-form label-position="top" @submit.prevent="submit">
            <el-form-item label="举报原因">
                <el-input
                    v-model="reason"
                    type="textarea"
                    :rows="4"
                    :maxlength="1000"
                    show-word-limit
                    placeholder="请描述需要审核的问题"
                    :disabled="sending"
                />
            </el-form-item>
        </el-form>
        <template #footer>
            <el-button :disabled="sending" @click="visible = false">取消</el-button>
            <el-button type="primary" :loading="sending" :disabled="!reason.trim()" @click="submit">
                提交举报
            </el-button>
        </template>
    </el-dialog>
</template>

<script setup>
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import request from '../api/request'
import { unwrapResponse } from '../api/response'
import { currentSession } from '../api/sessionRefresh'

const labels = { SONG: '歌曲', COMMENT: '评论', LYRIC: '歌词' }
const visible = ref(false)
const target = ref(null)
const reason = ref('')
const sending = ref(false)
let reportSession = null

function open(targetType, targetId) {
    if (!targetId || !labels[targetType] || sending.value) return
    const session = currentSession()
    if (!session) {
        ElMessage.warning('请先登录后提交举报')
        return
    }
    reportSession = session
    target.value = { targetType, targetId, label: labels[targetType] }
    reason.value = ''
    visible.value = true
}

async function submit() {
    const text = reason.value.trim()
    if (!target.value || !text || sending.value) return
    const { targetType, targetId } = target.value
    sending.value = true
    try {
        const response = await request.post(
            '/report',
            { targetType, targetId, reason: text },
            { _authSession: reportSession }
        )
        unwrapResponse(response)
        visible.value = false
        ElMessage.success('举报已提交，等待管理员处理')
    } catch (error) {
        ElMessage.error(error?.response?.data?.message || error?.message || '举报提交失败，请稍后重试')
    } finally {
        sending.value = false
    }
}

defineExpose({ open })
</script>
