<template>
    <section class="creator-apply-page" aria-labelledby="creator-apply-title">
        <div class="page-inner">
            <header class="page-header">
                <div>
                    <h1 id="creator-apply-title">成为创作者</h1>
                    <p class="page-subtitle">提交艺名、简介与作品集证明，审核通过后即可发布原创音乐并查看数据看板</p>
                </div>
            </header>

            <el-card v-if="loading" shadow="never" class="section-card">
                <el-skeleton :rows="4" animated />
            </el-card>

            <el-card v-else-if="loadError" shadow="never" class="section-card">
                <div class="error-state" role="alert">
                    <span>{{ loadError }}</span>
                    <el-button type="primary" plain size="small" @click="loadStatus">重新加载</el-button>
                </div>
            </el-card>

            <template v-else>
                <el-card v-if="application" shadow="never" class="section-card status-card">
                    <div class="status-header">
                        <div class="status-title-row">
                            <span class="status-heading">当前入驻审核状态</span>
                            <el-tag :type="statusMeta.type" effect="light" round>{{ statusMeta.label }}</el-tag>
                        </div>
                        <div class="status-actions">
                            <el-button
                                v-if="application.status === 'PENDING'"
                                plain
                                size="small"
                                :loading="refreshing"
                                @click="refreshStatus"
                            >
                                刷新审核状态
                            </el-button>
                            <el-button
                                v-if="application.status === 'APPROVED'"
                                type="primary"
                                size="small"
                                @click="goStudio"
                            >
                                前往创作者工作台
                            </el-button>
                        </div>
                    </div>

                    <el-alert
                        v-if="application.status === 'PENDING'"
                        type="warning"
                        :closable="false"
                        show-icon
                        class="status-alert"
                        title="您的入驻申请已提交，正在等待管理员审核，请耐心等待。"
                    />
                    <el-alert
                        v-else-if="application.status === 'APPROVED'"
                        type="success"
                        :closable="false"
                        show-icon
                        class="status-alert"
                        title="恭喜！您的创作者申请已通过审核，现在可以前往创作者工作台发布作品。"
                    />
                    <el-alert
                        v-else-if="application.status === 'REJECTED'"
                        type="error"
                        :closable="false"
                        show-icon
                        class="status-alert"
                        :title="`驳回原因：${application.reviewRemark || '未提供具体原因'}`"
                    />

                    <el-descriptions :column="1" border class="apply-descriptions">
                        <el-descriptions-item label="申请艺名">
                            {{ application.artistName || '—' }}
                        </el-descriptions-item>
                        <el-descriptions-item label="创作者简介">
                            <span class="multiline-text">{{ application.bio || '未填写' }}</span>
                        </el-descriptions-item>
                        <el-descriptions-item label="作品集链接">
                            <a
                                v-if="isSafeHttpUrl(application.portfolioUrl)"
                                :href="application.portfolioUrl"
                                target="_blank"
                                rel="noopener noreferrer"
                                class="portfolio-link"
                            >
                                {{ application.portfolioUrl }}
                            </a>
                            <span v-else>{{ application.portfolioUrl || '未填写' }}</span>
                        </el-descriptions-item>
                        <el-descriptions-item label="提交时间">
                            {{ formatDateTime(application.createdAt) }}
                        </el-descriptions-item>
                        <el-descriptions-item v-if="application.updatedAt" label="更新时间">
                            {{ formatDateTime(application.updatedAt) }}
                        </el-descriptions-item>
                    </el-descriptions>
                </el-card>

                <el-card v-if="showForm" shadow="never" class="section-card form-card">
                    <h2 class="card-title">
                        {{ application?.status === 'REJECTED' ? '修改并重新提交申请' : '填写创作者入驻资料' }}
                    </h2>

                    <el-form
                        ref="formRef"
                        :model="form"
                        :rules="rules"
                        label-position="top"
                        class="apply-form"
                        @submit.prevent
                    >
                        <el-form-item label="艺名" prop="artistName">
                            <el-input
                                v-model="form.artistName"
                                maxlength="100"
                                show-word-limit
                                placeholder="请输入您对外展示的歌手/音乐人艺名"
                                clearable
                            />
                        </el-form-item>

                        <el-form-item label="简介" prop="bio">
                            <el-input
                                v-model="form.bio"
                                type="textarea"
                                :rows="4"
                                maxlength="10000"
                                show-word-limit
                                placeholder="介绍您的音乐风格、创作经历或代表作品"
                            />
                        </el-form-item>

                        <el-form-item label="作品集链接" prop="portfolioUrl">
                            <el-input
                                v-model="form.portfolioUrl"
                                maxlength="1024"
                                placeholder="选填，例如 https://example.com/portfolio 或云盘作品集地址"
                                clearable
                            />
                        </el-form-item>

                        <div class="form-footer">
                            <el-button
                                type="primary"
                                class="submit-btn"
                                :loading="submitting"
                                @click="handleSubmit"
                            >
                                {{ application?.status === 'REJECTED' ? '重新提交申请' : '提交入驻申请' }}
                            </el-button>
                        </div>
                    </el-form>
                </el-card>
            </template>
        </div>
    </section>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { applyCreator, getCreatorApplicationStatus } from '../api/creator'
import { getUserInfo } from '../api/user'

const router = useRouter()
const formRef = ref(null)
const loading = ref(true)
const refreshing = ref(false)
const submitting = ref(false)
const loadError = ref('')
const application = ref(null)

const form = reactive({
    artistName: '',
    bio: '',
    portfolioUrl: ''
})

const validatePortfolioUrl = (_rule, value, callback) => {
    const trimmed = (value || '').trim()
    if (!trimmed) {
        callback()
        return
    }
    if (!/^https?:\/\/\S+$/i.test(trimmed)) {
        callback(new Error('作品集链接须以 http:// 或 https:// 开头'))
        return
    }
    callback()
}

const rules = {
    artistName: [
        { required: true, message: '请输入艺名', trigger: 'blur' },
        {
            validator: (_rule, value, callback) => {
                if (!value || !value.trim()) callback(new Error('艺名不能为空'))
                else callback()
            },
            trigger: 'blur'
        },
        { max: 100, message: '艺名不能超过100个字符', trigger: 'blur' }
    ],
    bio: [{ max: 10000, message: '简介不能超过10000个字符', trigger: 'blur' }],
    portfolioUrl: [
        { max: 1024, message: '作品集链接不能超过1024个字符', trigger: 'blur' },
        { validator: validatePortfolioUrl, trigger: 'blur' }
    ]
}

const STATUS_MAP = {
    PENDING: { label: '待审核', type: 'warning' },
    APPROVED: { label: '已通过', type: 'success' },
    REJECTED: { label: '被驳回', type: 'danger' }
}

const statusMeta = computed(() => STATUS_MAP[application.value?.status] || { label: '未知', type: 'info' })
const showForm = computed(() => !application.value || application.value.status === 'REJECTED')

const isSafeHttpUrl = (url) => typeof url === 'string' && /^https?:\/\//i.test(url.trim())

const formatDateTime = (value) => {
    if (!value) return '—'
    const text = String(value).replace('T', ' ')
    return text.length > 19 ? text.slice(0, 19) : text
}

const fillFormFromApplication = (data) => {
    if (!data) return
    form.artistName = data.artistName || ''
    form.bio = data.bio || ''
    form.portfolioUrl = data.portfolioUrl || ''
}

const loadStatus = async () => {
    loading.value = true
    loadError.value = ''
    try {
        const data = await getCreatorApplicationStatus()
        application.value = data || null
        if (data?.status === 'REJECTED') {
            fillFormFromApplication(data)
        } else if (data?.status === 'APPROVED') {
            await getUserInfo().catch(() => {})
        }
    } catch (error) {
        loadError.value = error?.response?.data?.message || error?.message || '加载申请状态失败，请稍后重试'
    } finally {
        loading.value = false
    }
}

const refreshStatus = async () => {
    refreshing.value = true
    try {
        const data = await getCreatorApplicationStatus()
        application.value = data || null
        if (data?.status === 'APPROVED') {
            await getUserInfo().catch(() => {})
            ElMessage.success('审核已通过，正在同步创作者权限')
        } else if (data?.status === 'REJECTED') {
            fillFormFromApplication(data)
            ElMessage.warning('申请已被驳回，请查看原因后重新提交')
        } else {
            ElMessage.info('当前仍处于待审核状态')
        }
    } catch (error) {
        ElMessage.error(error?.response?.data?.message || error?.message || '刷新失败，请稍后重试')
    } finally {
        refreshing.value = false
    }
}

const handleSubmit = async () => {
    if (!formRef.value) return
    try {
        await formRef.value.validate()
    } catch {
        return
    }
    submitting.value = true
    try {
        const data = await applyCreator({
            artistName: form.artistName.trim(),
            bio: form.bio.trim() || null,
            portfolioUrl: form.portfolioUrl.trim() || null
        })
        application.value = data
        ElMessage.success('入驻申请已提交，请等待管理员审核')
    } catch (error) {
        ElMessage.error(error?.response?.data?.message || error?.message || '提交申请失败，请稍后重试')
    } finally {
        submitting.value = false
    }
}

const goStudio = () => {
    router.push('/main/creator-studio')
}

onMounted(() => {
    loadStatus()
})
</script>

<style scoped>
.creator-apply-page {
    padding: 28px 32px 48px;
    box-sizing: border-box;
}
.page-inner {
    max-width: 820px;
    margin: 0 auto;
    display: flex;
    flex-direction: column;
    gap: 20px;
}
.page-header h1 {
    margin: 0;
    font-size: 24px;
    font-weight: 700;
    color: #263344;
}
.page-subtitle {
    margin: 8px 0 0;
    font-size: 14px;
    color: #707f93;
}
.section-card {
    border-radius: 14px;
    border: 1px solid #ebeff4;
    background: #fff;
}
.status-header {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 12px;
    margin-bottom: 16px;
}
.status-title-row {
    display: flex;
    align-items: center;
    gap: 10px;
}
.status-heading {
    font-size: 16px;
    font-weight: 600;
    color: #2c3a4c;
}
.status-alert {
    margin-bottom: 16px;
}
.apply-descriptions {
    margin-top: 8px;
}
.multiline-text {
    white-space: pre-wrap;
    line-height: 1.6;
}
.portfolio-link {
    color: #e94860;
    text-decoration: none;
    word-break: break-all;
}
.portfolio-link:hover {
    text-decoration: underline;
}
.card-title {
    margin: 0 0 18px;
    font-size: 16px;
    font-weight: 600;
    color: #2c3a4c;
}
.form-footer {
    margin-top: 8px;
    display: flex;
    justify-content: flex-end;
}
.submit-btn {
    min-width: 140px;
    --el-button-bg-color: #e94860;
    --el-button-border-color: #e94860;
    --el-button-hover-bg-color: #f06075;
    --el-button-hover-border-color: #f06075;
}
.error-state {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 16px;
    color: #c45656;
    font-size: 14px;
}
</style>
