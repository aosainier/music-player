<template>
    <el-card shadow="never">
        <div class="toolbar">
            <span>失败任务 {{ total }} 项</span>
            <el-button plain size="small" :loading="loading" @click="load(page)">刷新</el-button>
        </div>
        <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon />
        <el-table v-loading="loading" :data="jobs" empty-text="暂无失败任务">
            <el-table-column prop="songName" label="歌曲" min-width="140">
                <template #default="{ row }">{{ row.songName || `歌曲 #${row.songId}` }}</template>
            </el-table-column>
            <el-table-column prop="artist" label="歌手" min-width="110" />
            <el-table-column prop="attempts" label="尝试次数" width="98" />
            <el-table-column prop="failureReason" label="失败原因" min-width="240">
                <template #default="{ row }">{{ row.failureReason || '暂无原因' }}</template>
            </el-table-column>
            <el-table-column label="操作" min-width="155">
                <template #default="{ row }">
                    <el-button link type="primary" :disabled="busy.has(row.jobId)" @click="act(row, false)">重试</el-button>
                    <el-button link type="warning" :disabled="busy.has(row.jobId)" @click="act(row, true)">转人工复核</el-button>
                </template>
            </el-table-column>
        </el-table>
        <el-pagination v-if="total > pageSize" :current-page="page" :page-size="pageSize"
            :total="total" layout="total, prev, pager, next" @current-change="load" />
    </el-card>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { listFailedLyricJobs, restartFailedLyricJob } from '../api/admin'

const emit = defineEmits(['manual'])
const pageSize = 10
const page = ref(1)
const total = ref(0)
const loading = ref(false)
const jobs = ref([])
const error = ref('')
const busy = reactive(new Set())
let requestId = 0

async function load(nextPage = 1) {
    const id = ++requestId
    loading.value = true
    error.value = ''
    try {
        const data = await listFailedLyricJobs({ page: nextPage, pageSize })
        if (id !== requestId) return
        if (nextPage > 1 && (data?.items || []).length === 0) return await load(nextPage - 1)
        page.value = nextPage
        jobs.value = data?.items || []
        total.value = data?.total || 0
    } catch (failure) {
        if (id === requestId) error.value = failure?.response?.data?.message || failure?.message || '加载失败任务出错'
    } finally {
        if (id === requestId) loading.value = false
    }
}

async function act(row, manual) {
    if (busy.has(row.jobId)) return
    const label = manual ? '转人工复核' : '重试任务'
    busy.add(row.jobId)
    try {
        await ElMessageBox.confirm(`确认将「${row.songName || row.songId}」${manual ? '转入人工复核队列' : '重新排队'}？`,
            label, { type: 'warning' })
    } catch {
        busy.delete(row.jobId)
        return
    }
    try {
        await restartFailedLyricJob(row.jobId, manual)
        ElMessage.success(manual ? '已转入人工复核队列' : '任务已重新排队')
        if (manual) emit('manual', row.songId)
        await load(page.value)
    } catch (failure) {
        ElMessage.error(failure?.response?.data?.message || failure?.message || '操作失败')
    } finally {
        busy.delete(row.jobId)
    }
}

onMounted(load)
</script>

<style scoped>
.toolbar { display: flex; justify-content: space-between; align-items: center; margin-bottom: 12px; }
.el-pagination { margin-top: 16px; }
</style>
