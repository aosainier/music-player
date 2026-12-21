<template>
    <section class="my-reports" aria-labelledby="reports-title">
        <header class="report-heading">
            <h1 id="reports-title">我的举报</h1>
            <el-button :disabled="loading" @click="loadReports(page)">刷新进度</el-button>
        </header>

        <el-skeleton v-if="loading" :rows="4" animated />
        <el-alert v-else-if="error" :title="error" type="error" :closable="false" show-icon />
        <el-empty v-else-if="!items.length" description="暂无举报记录" :image-size="85" />
        <ul v-else class="report-list">
            <li v-for="item in items" :key="item.id" class="report-row">
                <div class="report-row-heading">
                    <h2>{{ targetLabels[item.targetType] || '内容' }} · {{ item.targetSummary || `#${item.targetId}` }}</h2>
                    <el-tag :type="statusLabels[item.status]?.type">
                        {{ statusLabels[item.status]?.label || item.status }}
                    </el-tag>
                </div>
                <p class="report-reason">{{ item.reason }}</p>
                <p v-if="item.status !== 'PENDING'" class="report-response">
                    <strong>处理说明</strong> {{ item.handleRemark || '暂无补充说明' }}
                </p>
                <div class="report-times">
                    <span>提交于 {{ formatTime(item.createdAt) }}</span>
                    <span v-if="item.status !== 'PENDING' && item.updatedAt">处理于 {{ formatTime(item.updatedAt) }}</span>
                </div>
            </li>
        </ul>
        <el-pagination v-if="total > pageSize" class="report-pagination"
            layout="prev, pager, next" :current-page="page" :page-size="pageSize"
            :disabled="loading" :total="total" @current-change="loadReports" />
    </section>
</template>

<script setup>
import { onBeforeUnmount, onMounted, ref } from 'vue'
import request from '../api/request'
import { unwrapResponse } from '../api/response'
import { currentSession, sameSession } from '../api/sessionRefresh'

const targetLabels = { SONG: '歌曲', COMMENT: '评论', LYRIC: '歌词' }
const statusLabels = {
    PENDING: { label: '待处理', type: 'warning' },
    RESOLVED: { label: '已处理', type: 'success' },
    DISMISSED: { label: '已驳回', type: 'info' }
}
const pageSize = 20
const page = ref(1)
const total = ref(0)
const items = ref([])
const loading = ref(false)
const error = ref('')
let activeRequest
let reportSession

function formatTime(value) {
    return value ? String(value).replace('T', ' ').slice(0, 16) : '—'
}

async function loadReports(nextPage) {
    activeRequest?.abort()
    const controller = new AbortController()
    activeRequest = controller
    const session = currentSession()
    reportSession = session
    items.value = []
    error.value = ''
    if (!session) {
        total.value = 0
        error.value = '请登录后查看举报进度'
        loading.value = false
        return
    }
    loading.value = true
    try {
        const data = unwrapResponse(await request.get('/report/mine', {
            params: { page: nextPage, pageSize },
            _authSession: session,
            signal: controller.signal
        }))
        if (controller.signal.aborted || !sameSession(session, currentSession())) return
        page.value = data.page
        total.value = data.total
        items.value = data.items
    } catch (failure) {
        if (!controller.signal.aborted) {
            error.value = failure?.response?.data?.message || failure?.message || '举报进度加载失败'
        }
    } finally {
        if (activeRequest === controller) loading.value = false
    }
}

function refreshOnSessionChange(event) {
    if (event.storageArea === localStorage && !sameSession(reportSession, currentSession())) {
        loadReports(1)
    }
}

onMounted(() => {
    window.addEventListener('storage', refreshOnSessionChange)
    loadReports(1)
})
onBeforeUnmount(() => {
    activeRequest?.abort()
    window.removeEventListener('storage', refreshOnSessionChange)
})
</script>

<style scoped>
.my-reports {
    max-width: 1040px;
    margin: 0 auto;
    padding: clamp(20px, 4vw, 42px);
}
.report-heading, .report-row-heading, .report-times {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 12px;
}
.report-heading { margin-bottom: 24px; }
.report-heading h1 { font-size: 28px; margin: 0; color: #27364a; }
.report-list { margin: 0; padding: 0; list-style: none; display: grid; gap: 12px; }
.report-row {
    background: var(--el-bg-color);
    border: 1px solid var(--el-border-color-lighter);
    border-radius: 12px;
    padding: 16px 18px;
}
.report-row-heading h2 {
    margin: 0;
    font-size: 16px;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
}
.report-row-heading .el-tag { flex-shrink: 0; }
.report-reason, .report-response { white-space: pre-wrap; overflow-wrap: anywhere; color: var(--el-text-color-regular); }
.report-response { padding: 10px; border-radius: 6px; background: var(--el-fill-color-light); }
.report-times { justify-content: flex-start; flex-wrap: wrap; font-size: 13px; color: var(--el-text-color-secondary); }
.report-pagination { margin-top: 20px; justify-content: center; }
</style>
