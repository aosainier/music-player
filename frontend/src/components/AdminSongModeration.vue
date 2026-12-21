<template>
    <el-card shadow="never">
        <el-form inline @submit.prevent="search">
            <el-form-item label="歌曲 ID">
                <el-input v-model.trim="input" inputmode="numeric" placeholder="输入歌曲 ID" :disabled="acting" />
            </el-form-item>
            <el-form-item>
                <el-button native-type="submit" :loading="loading" :disabled="!validId || acting">查询作品</el-button>
            </el-form-item>
        </el-form>
        <template v-if="song">
            <div class="song-actions">
                <strong>{{ song.name }}</strong>
                <el-tag v-if="song.moderationStatus === 'BANNED'" type="danger">已封禁</el-tag>
                <el-button v-if="song.moderationStatus === 'BANNED'" type="warning" plain :loading="acting" @click="moderate(false)">复核解封</el-button>
                <el-button v-else type="danger" plain :loading="acting" @click="moderate(true)">封禁</el-button>
                <el-button plain @click="editor?.open(song.id)">歌词校对</el-button>
            </div>
            <p v-if="song.banReason">封禁原因：{{ song.banReason }}</p>
        </template>
        <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon />
        <el-table v-if="song" v-loading="loading" :data="logs" empty-text="该作品暂无操作记录">
            <el-table-column label="操作时间" min-width="155">
                <template #default="{ row }">{{ String(row.createdAt || '').replace('T', ' ').slice(0, 19) }}</template>
            </el-table-column>
            <el-table-column label="操作人" width="120">
                <template #default="{ row }">{{ row.operatorRole }} #{{ row.operatorId }}</template>
            </el-table-column>
            <el-table-column label="操作" min-width="125">
                <template #default="{ row }">{{ actionLabels[row.action] || row.action }}</template>
            </el-table-column>
            <el-table-column prop="beforeState" label="变更前" min-width="180" />
            <el-table-column prop="afterState" label="变更后" min-width="180" />
            <el-table-column prop="reason" label="原因" min-width="150" />
        </el-table>
        <LyricEditorDialog ref="editor" @updated="search" />
    </el-card>
</template>

<script setup>
import { computed, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { banSong, getSongModeration, listSongAuditLogs, unbanSong } from '../api/admin'
import LyricEditorDialog from './LyricEditorDialog.vue'

const input = ref('')
const song = ref(null)
const logs = ref([])
const error = ref('')
const loading = ref(false)
const acting = ref(false)
const editor = ref(null)
let sequence = 0
const validId = computed(() => /^[1-9]\d{0,18}$/.test(input.value))
const actionLabels = {
    SONG_AUDIT_APPROVE: '审批通过', SONG_AUDIT_REJECT: '审批驳回', SONG_BAN: '封禁下架', SONG_UNBAN: '解封',
    SONG_RESUBMIT: '提交复审', SONG_PUBLISH_CHANGE: '上下架状态变更'
}

async function search() {
    if (!validId.value) return
    const id = input.value
    const current = ++sequence
    loading.value = true
    error.value = ''
    song.value = null
    logs.value = []
    try {
        const [detail, auditLogs] = await Promise.all([getSongModeration(id), listSongAuditLogs(id)])
        if (current !== sequence) return
        song.value = detail
        logs.value = auditLogs || []
    } catch (failure) {
        if (current === sequence) error.value = failure?.response?.data?.message || failure?.message || '查询作品失败'
    } finally {
        if (current === sequence) loading.value = false
    }
}

async function moderate(ban) {
    if (!song.value || acting.value) return
    const id = song.value.id
    acting.value = true
    let remark
    try {
        const dialog = await ElMessageBox.prompt(
            ban ? '封禁后该作品会下架。请填写原因。' : '解封后该作品会回到待审核状态。请填写复核说明。',
            ban ? '封禁作品' : '复核解封', {
                inputValidator: (value) => Boolean(value?.trim() && value.trim().length <= 1000) ||
                    '请填写 1 至 1000 字的说明',
                type: 'warning'
            }
        )
        remark = dialog.value.trim()
    } catch {
        acting.value = false
        return
    }
    try {
        if (ban) await banSong(id, { reason: remark })
        else await unbanSong(id, { remark })
        ElMessage.success(ban ? '作品已封禁下架' : '作品已解封，等待复审')
        input.value = String(id)
        await search()
    } catch (failure) {
        ElMessage.error(failure?.response?.data?.message || failure?.message || '操作失败')
    } finally {
        acting.value = false
    }
}

function open(songId) {
    input.value = String(songId)
    return search()
}

defineExpose({ open })
</script>

<style scoped>
.song-actions { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; margin-bottom: 12px; }
</style>
