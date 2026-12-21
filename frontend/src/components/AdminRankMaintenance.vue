<template>
    <el-card shadow="never">
        <el-form class="rank-controls" inline @submit.prevent>
            <el-form-item label="日榜日期">
                <el-date-picker v-model="date" type="date" value-format="YYYY-MM-DD"
                    :disabled-date="disableOpenDays" :disabled="rebuilding" :clearable="false"
                    placeholder="选择已结束的日期" @change="load" />
            </el-form-item>
            <el-form-item>
                <el-button :loading="loading" :disabled="rebuilding" @click="load()">查询结果</el-button>
                <el-button type="primary" :loading="rebuilding" :disabled="!date || loading" @click="run">
                    重建日榜
                </el-button>
            </el-form-item>
        </el-form>
        <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon />
        <el-descriptions v-if="result" :column="1" border>
            <el-descriptions-item label="榜单日期">{{ result.date }}</el-descriptions-item>
            <el-descriptions-item label="最近操作时间">{{ prettyDate(result.attemptedAt) }}</el-descriptions-item>
            <el-descriptions-item label="榜单更新时间">
                {{ prettyDate(result.updatedAt) }}
            </el-descriptions-item>
            <el-descriptions-item label="重建状态">
                <el-tag :type="result.status === 'FAILED' ? 'danger' : 'info'">
                    {{ labels[result.status] || result.status }}
                </el-tag>
            </el-descriptions-item>
            <el-descriptions-item v-if="result.message" label="操作结果">{{ result.message }}</el-descriptions-item>
        </el-descriptions>
    </el-card>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { getRankRebuildStatus, rebuildRank } from '../api/admin'

const date = ref('')
const latestClosedDate = ref('')
const result = ref(null)
const error = ref('')
const loading = ref(false)
const rebuilding = ref(false)
let query = 0
const labels = {
    NEVER_RUN: '暂无重建记录', SUCCESS: '重建成功', EMPTY: '暂无有效播放',
    FAILED: '重建失败', ALREADY_PRESENT: '榜单已存在'
}
const prettyDate = (value) => value ? String(value).replace('T', ' ').slice(0, 19) : '—'
const asDate = (value) => `${value.getFullYear()}-${String(value.getMonth() + 1).padStart(2, '0')}-${String(value.getDate()).padStart(2, '0')}`
const disableOpenDays = (value) => latestClosedDate.value
    ? asDate(value) > latestClosedDate.value
    : asDate(value) >= asDate(new Date())

async function load() {
    const current = ++query
    const selected = date.value
    loading.value = true
    error.value = ''
    try {
        const data = await getRankRebuildStatus(selected)
        if (current !== query) return
        if (!selected && data?.date) {
            date.value = data.date
            latestClosedDate.value = data.date
        }
        result.value = data
    } catch (failure) {
        if (current !== query) return
        result.value = null
        error.value = failure?.response?.data?.message || failure?.message || '查询日榜失败'
    } finally {
        if (current === query) loading.value = false
    }
}

async function run() {
    if (!date.value || rebuilding.value || loading.value) return
    const selected = date.value
    rebuilding.value = true
    try {
        await ElMessageBox.confirm(`确认从每日播放汇总重建 ${selected} 的日榜？`, '重建日榜', { type: 'warning' })
    } catch {
        rebuilding.value = false
        return
    }
    error.value = ''
    try {
        result.value = await rebuildRank(selected)
        if (result.value?.status === 'SUCCESS') ElMessage.success('日榜重建成功')
    } catch (failure) {
        await load()
        error.value = failure?.response?.data?.message || failure?.message || '重建日榜失败'
    } finally {
        rebuilding.value = false
    }
}

onMounted(load)
</script>
