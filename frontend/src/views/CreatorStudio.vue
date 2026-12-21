<template>
    <section class="creator-studio" aria-labelledby="creator-studio-title">
        <div class="studio-inner">
            <header class="page-header">
                <div>
                    <h1 id="creator-studio-title">创作者工作台</h1>
                    <p class="page-subtitle">上传原创作品、管理审核与上下架状态，并追踪单曲播放趋势</p>
                </div>
            </header>

            <el-tabs v-model="activeTab" class="studio-tabs">
                <!-- Tab 1: 上传新歌 -->
                <el-tab-pane name="upload" label="上传新歌">
                    <el-card shadow="never" class="panel-card">
                        <el-form
                            ref="uploadFormRef"
                            :model="uploadForm"
                            :rules="uploadRules"
                            label-position="top"
                            class="upload-form"
                            @submit.prevent
                        >
                            <div class="media-grid">
                                <!-- 封面上传 -->
                                <el-form-item label="作品封面（jpg / png / webp，不超过 5MB）" prop="coverUrl">
                                    <div class="cover-uploader-row">
                                        <el-upload
                                            class="cover-upload"
                                            :show-file-list="false"
                                            accept=".jpg,.jpeg,.png,.webp,image/jpeg,image/png,image/webp"
                                            :before-upload="beforeCoverUpload"
                                            :http-request="handleCoverUpload"
                                        >
                                            <div v-if="uploadForm.coverUrl" class="cover-preview-box">
                                                <img :src="uploadForm.coverUrl" alt="作品封面预览" class="cover-preview" />
                                                <div class="cover-overlay">更换封面</div>
                                            </div>
                                            <div v-else class="cover-placeholder" v-loading="coverUploading">
                                                <el-icon class="placeholder-icon"><Plus /></el-icon>
                                                <span>点击上传封面</span>
                                            </div>
                                        </el-upload>
                                        <div class="cover-hints">
                                            <p>建议尺寸 800×800 正方形图片</p>
                                            <el-button
                                                v-if="uploadForm.coverUrl"
                                                link
                                                type="danger"
                                                size="small"
                                                @click="uploadForm.coverUrl = ''"
                                            >
                                                移除封面
                                            </el-button>
                                        </div>
                                    </div>
                                </el-form-item>

                                <!-- 音频直传 MinIO -->
                                <el-form-item label="音频文件（mp3 / flac / wav，不超过 50MB）" prop="audioObjectKey">
                                    <div class="audio-upload-box">
                                        <el-upload
                                            class="audio-upload"
                                            :show-file-list="false"
                                            accept=".mp3,.flac,.wav,audio/mpeg,audio/flac,audio/wav"
                                            :before-upload="beforeAudioUpload"
                                            :http-request="handleAudioUpload"
                                            :disabled="audioUploading"
                                        >
                                            <el-button type="primary" plain :loading="audioUploading">
                                                <el-icon class="el-icon--left"><UploadFilled /></el-icon>
                                                {{ uploadForm.audioObjectKey ? '重新选择音频' : '选择音频并直传' }}
                                            </el-button>
                                        </el-upload>

                                        <div v-if="audioFileName" class="audio-status">
                                            <div class="audio-meta">
                                                <span class="audio-name" :title="audioFileName">{{ audioFileName }}</span>
                                                <span class="audio-size">{{ formatFileSize(audioFileSize) }}</span>
                                                <el-tag
                                                    v-if="audioProgressStatus === 'success'"
                                                    type="success"
                                                    size="small"
                                                >
                                                    已上传
                                                </el-tag>
                                                <el-tag
                                                    v-else-if="audioProgressStatus === 'exception'"
                                                    type="danger"
                                                    size="small"
                                                >
                                                    上传失败
                                                </el-tag>
                                            </div>
                                            <el-progress
                                                :percentage="audioProgress"
                                                :status="audioProgressStatus || undefined"
                                                :stroke-width="8"
                                            />
                                        </div>
                                        <p v-else class="upload-tip">
                                            音频将先请求预签名地址，再通过 PUT 直传至 MinIO 对象存储，支持实时进度显示。
                                        </p>
                                    </div>
                                </el-form-item>
                            </div>

                            <div class="form-grid">
                                <el-form-item label="歌名" prop="name">
                                    <el-input
                                        v-model="uploadForm.name"
                                        maxlength="200"
                                        placeholder="请输入歌名"
                                        clearable
                                    />
                                </el-form-item>

                                <el-form-item label="歌手 / 艺名" prop="artist">
                                    <el-input
                                        v-model="uploadForm.artist"
                                        maxlength="100"
                                        placeholder="选填，留空默认使用您的艺名"
                                        clearable
                                    />
                                </el-form-item>

                                <el-form-item label="专辑" prop="album">
                                    <el-input
                                        v-model="uploadForm.album"
                                        maxlength="200"
                                        placeholder="选填，默认“未知专辑”"
                                        clearable
                                    />
                                </el-form-item>

                                <el-form-item label="曲风" prop="genre">
                                    <el-select
                                        v-model="uploadForm.genre"
                                        filterable
                                        allow-create
                                        default-first-option
                                        clearable
                                        placeholder="选择或输入曲风"
                                        style="width: 100%"
                                    >
                                        <el-option v-for="g in genreOptions" :key="g" :label="g" :value="g" />
                                    </el-select>
                                </el-form-item>

                                <el-form-item label="时长（秒）" prop="duration">
                                    <el-input-number
                                        v-model="uploadForm.duration"
                                        :min="1"
                                        :max="86400"
                                        :step="1"
                                        controls-position="right"
                                        style="width: 100%"
                                    />
                                </el-form-item>
                            </div>

                            <el-form-item label="参考歌词（纯文本，每行一句，选填）" prop="rawLyrics">
                                <el-input
                                    v-model="uploadForm.rawLyrics"
                                    type="textarea"
                                    :rows="5"
                                    maxlength="50000"
                                    show-word-limit
                                    placeholder="填写准确歌词纯文本可显著提升 AI 自动打轴质量；提交后会自动入队识别任务"
                                />
                            </el-form-item>

                            <div class="form-actions">
                                <el-button @click="resetUploadForm" :disabled="submittingSong">重置</el-button>
                                <el-button
                                    type="primary"
                                    class="brand-btn"
                                    :loading="submittingSong"
                                    :disabled="audioUploading || coverUploading"
                                    @click="handleSubmitSong"
                                >
                                    提交新歌审核
                                </el-button>
                            </div>
                        </el-form>
                    </el-card>
                </el-tab-pane>

                <!-- Tab 2: 作品管理 -->
                <el-tab-pane name="songs" label="作品管理">
                    <el-card shadow="never" class="panel-card">
                        <div class="toolbar">
                            <span class="toolbar-summary">共 {{ songsTotal }} 首作品</span>
                            <el-button plain size="small" :loading="songsLoading" @click="loadSongs(songsPage)">
                                刷新列表
                            </el-button>
                        </div>

                        <el-table :data="songs" v-loading="songsLoading" empty-text="暂无上传作品，快去发布第一首歌吧">
                            <el-table-column label="作品" min-width="240">
                                <template #default="{ row }">
                                    <div class="song-cell">
                                        <img
                                            class="song-thumb"
                                            :src="row.cover || `/api/songs/${row.id}/cover`"
                                            alt=""
                                            @error="handleCoverError"
                                        />
                                        <div class="song-cell-meta">
                                            <div class="song-title">{{ row.name }}</div>
                                            <div class="song-sub">
                                                {{ row.artist || '未知歌手' }} · {{ row.album || '未知专辑' }}
                                                <template v-if="row.genre"> · {{ row.genre }}</template>
                                            </div>
                                        </div>
                                    </div>
                                </template>
                            </el-table-column>

                            <el-table-column label="时长" width="90" align="center">
                                <template #default="{ row }">{{ formatDuration(row.duration) }}</template>
                            </el-table-column>

                            <el-table-column label="审核状态" width="130" align="center">
                                <template #default="{ row }">
                                    <el-tooltip
                                        v-if="row.moderationStatus === 'BANNED'"
                                        :content="row.banReason || '因违规已被管理员封禁'"
                                        placement="top"
                                    >
                                        <el-tag type="danger" effect="dark">已封禁</el-tag>
                                    </el-tooltip>
                                    <el-tooltip
                                        v-else-if="row.auditRemark"
                                        :content="row.auditRemark"
                                        placement="top"
                                    >
                                        <el-tag :type="auditMeta(row.auditStatus).type" effect="light">
                                            {{ auditMeta(row.auditStatus).label }}
                                        </el-tag>
                                    </el-tooltip>
                                    <el-tag v-else :type="auditMeta(row.auditStatus).type" effect="light">
                                        {{ auditMeta(row.auditStatus).label }}
                                    </el-tag>
                                </template>
                            </el-table-column>

                            <el-table-column label="歌词状态" width="120" align="center">
                                <template #default="{ row }">
                                    <el-tag :type="lyricMeta(row.lyricJobStatus).type" effect="plain">
                                        {{ lyricMeta(row.lyricJobStatus).label }}
                                    </el-tag>
                                </template>
                            </el-table-column>

                            <el-table-column label="播放 / 喜欢" width="120" align="center">
                                <template #default="{ row }">
                                    {{ numberFormat.format(row.playCount ?? 0) }} /
                                    {{ numberFormat.format(row.likeCount ?? 0) }}
                                </template>
                            </el-table-column>

                            <el-table-column label="上架 / 下架" width="150" align="center">
                                <template #default="{ row }">
                                    <el-tooltip
                                        :disabled="row.auditStatus === 'APPROVED' && row.moderationStatus !== 'BANNED'"
                                        :content="row.moderationStatus === 'BANNED' ? '该作品已被违规封禁，无法自行上架，请联系管理员复核' : '仅审核通过的作品支持切换上下架'"
                                        placement="top"
                                    >
                                        <span>
                                            <el-switch
                                                :model-value="row.publishStatus === 'ONLINE'"
                                                :disabled="row.auditStatus !== 'APPROVED' || row.moderationStatus === 'BANNED'"
                                                :loading="Boolean(togglingMap[row.id])"
                                                active-text="上架"
                                                inactive-text="下架"
                                                @change="(val) => handleTogglePublish(row, val)"
                                            />
                                        </span>
                                    </el-tooltip>
                                </template>
                            </el-table-column>

                            <el-table-column label="作品操作" width="162" align="center">
                                <template #default="{ row }">
                                    <el-button
                                        v-if="row.auditStatus === 'REJECTED' && row.moderationStatus !== 'BANNED'"
                                        type="primary"
                                        link
                                        @click="openResubmit(row)"
                                    >
                                        修改重提
                                    </el-button>
                                    <el-button link type="primary" @click="lyricEditor?.open(row.id)">
                                        歌词校对
                                    </el-button>
                                </template>
                            </el-table-column>

                            <el-table-column label="创建时间" width="170">
                                <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
                            </el-table-column>
                        </el-table>

                        <div v-if="songsTotal > songsPageSize" class="pagination-wrap">
                            <el-pagination
                                :current-page="songsPage"
                                :page-size="songsPageSize"
                                :total="songsTotal"
                                layout="total, prev, pager, next"
                                @current-change="loadSongs"
                            />
                        </div>
                    </el-card>
                </el-tab-pane>

                <!-- Tab 3: 数据看板 -->
                <el-tab-pane name="stats" label="数据看板">
                    <div v-if="overviewLoading" class="stats-grid">
                        <el-card v-for="i in 4" :key="i" shadow="never" class="stat-card">
                            <el-skeleton :rows="1" animated />
                        </el-card>
                    </div>
                    <div v-else class="stats-grid">
                        <el-card shadow="never" class="stat-card">
                            <div class="stat-label">
                                <el-icon><Headset /></el-icon>作品总数
                            </div>
                            <div class="stat-value">
                                {{ numberFormat.format(overview.songCount) }}<small>首</small>
                            </div>
                        </el-card>
                        <el-card shadow="never" class="stat-card">
                            <div class="stat-label">
                                <el-icon><VideoPlay /></el-icon>累计有效播放
                            </div>
                            <div class="stat-value">
                                {{ numberFormat.format(overview.totalPlayCount) }}<small>次</small>
                            </div>
                        </el-card>
                        <el-card shadow="never" class="stat-card">
                            <div class="stat-label">
                                <el-icon><Star /></el-icon>累计喜欢数
                            </div>
                            <div class="stat-value">
                                {{ numberFormat.format(overview.totalLikeCount) }}<small>赞</small>
                            </div>
                        </el-card>
                        <el-card shadow="never" class="stat-card">
                            <div class="stat-label">
                                <el-icon><TrendCharts /></el-icon>昨日新增播放
                            </div>
                            <div class="stat-value">
                                {{ numberFormat.format(overview.yesterdayPlayCount) }}<small>次</small>
                            </div>
                        </el-card>
                    </div>

                    <el-card shadow="never" class="panel-card chart-card">
                        <div class="chart-toolbar">
                            <div class="chart-controls">
                                <span class="control-label">选择单曲</span>
                                <el-select
                                    v-model="selectedSongId"
                                    placeholder="请选择作品"
                                    filterable
                                    :disabled="!trendSongOptions.length"
                                    style="width: 260px"
                                    @change="loadTrend"
                                >
                                    <el-option
                                        v-for="item in trendSongOptions"
                                        :key="item.id"
                                        :label="`${item.name}（${item.artist || '未知歌手'}）`"
                                        :value="item.id"
                                    />
                                </el-select>

                                <el-radio-group v-model="trendDays" @change="loadTrend">
                                    <el-radio-button :value="7">近 7 天</el-radio-button>
                                    <el-radio-button :value="30">近 30 天</el-radio-button>
                                </el-radio-group>
                            </div>
                            <el-tag v-if="trendData" type="info" effect="plain">
                                当前喜欢：{{ numberFormat.format(trendData.likeCount ?? 0) }}
                            </el-tag>
                        </div>

                        <div v-if="!trendSongOptions.length && !trendSongsLoading" class="chart-empty">
                            <el-empty description="发布作品后即可查看单曲播放趋势" />
                        </div>
                        <div v-else-if="trendError" class="chart-error" role="alert">
                            <span>{{ trendError }}</span>
                            <el-button plain size="small" @click="loadTrend">重试</el-button>
                        </div>
                        <div v-else v-loading="trendLoading" class="chart-wrap">
                            <div ref="chartRef" class="trend-chart" aria-label="单曲播放趋势折线图"></div>
                        </div>
                    </el-card>
                </el-tab-pane>
            </el-tabs>
        </div>
        <el-dialog
            v-model="resubmitOpen"
            title="修改作品并重提"
            width="min(560px, calc(100vw - 32px))"
            :close-on-click-modal="false"
            :close-on-press-escape="!resubmitting && !resubmitCoverUploading"
            :show-close="!resubmitting && !resubmitCoverUploading"
        >
            <el-alert
                v-if="resubmitSong?.auditRemark"
                title="驳回原因"
                :description="resubmitSong.auditRemark"
                type="warning"
                :closable="false"
                class="resubmit-remark"
            />
            <el-form
                :model="resubmitForm"
                label-position="top"
                :disabled="resubmitting"
                @submit.prevent="handleResubmit"
            >
                <el-form-item label="歌曲名称" required>
                    <el-input v-model="resubmitForm.name" :maxlength="200" />
                </el-form-item>
                <el-form-item label="歌手">
                    <el-input v-model="resubmitForm.artist" :maxlength="100" />
                </el-form-item>
                <el-form-item label="专辑">
                    <el-input v-model="resubmitForm.album" :maxlength="200" />
                </el-form-item>
                <el-form-item label="曲风">
                    <el-input v-model="resubmitForm.genre" :maxlength="64" />
                </el-form-item>
                <el-form-item label="时长（秒）">
                    <el-input-number v-model="resubmitForm.duration" :min="1" :max="86400" step-strictly />
                </el-form-item>
                <el-form-item label="封面">
                    <div class="resubmit-cover">
                        <img
                            v-if="resubmitForm.coverUrl || resubmitSong?.cover"
                            :src="resubmitForm.coverUrl || resubmitSong?.cover"
                            alt="作品封面"
                            @error="handleCoverError"
                        />
                        <el-upload
                            accept=".jpg,.jpeg,.png,.webp"
                            :show-file-list="false"
                            :before-upload="beforeCoverUpload"
                            :http-request="handleResubmitCoverUpload"
                            :disabled="resubmitCoverUploading || resubmitting"
                        >
                            <el-button :loading="resubmitCoverUploading">更换封面</el-button>
                        </el-upload>
                    </div>
                </el-form-item>
                <el-form-item label="更新参考歌词（选填）">
                    <el-input
                        v-model="resubmitForm.rawLyrics"
                        type="textarea"
                        :rows="4"
                        :maxlength="50000"
                        placeholder="留空时沿用当前参考歌词"
                    />
                </el-form-item>
            </el-form>
            <template #footer>
                <el-button :disabled="resubmitting || resubmitCoverUploading" @click="resubmitOpen = false">
                    取消
                </el-button>
                <el-button
                    type="primary"
                    :loading="resubmitting"
                    :disabled="!resubmitForm.name.trim() || resubmitCoverUploading"
                    @click="handleResubmit"
                >
                    重新提交审核
                </el-button>
            </template>
        </el-dialog>
        <LyricEditorDialog ref="lyricEditor" @updated="loadSongs(songsPage)" />
    </section>
</template>

<script setup>
import { nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { Headset, Plus, Star, TrendCharts, UploadFilled, VideoPlay } from '@element-plus/icons-vue'
import LyricEditorDialog from '../components/LyricEditorDialog.vue'
import * as echarts from 'echarts/core'
import { LineChart } from 'echarts/charts'
import { GridComponent, TooltipComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'
import {
    createCreatorSong,
    getCreatorSongTrend,
    getCreatorStatsOverview,
    listCreatorSongs,
    presignAudioUpload,
    putAudioToPresignedUrl,
    resubmitCreatorSong,
    updateCreatorSongStatus,
    uploadCoverImage,
    verifyAudioUpload
} from '../api/creator'
import { handleCoverError } from '../utils/cover'

echarts.use([LineChart, GridComponent, TooltipComponent, CanvasRenderer])

const numberFormat = new Intl.NumberFormat('zh-CN')
const MAX_COVER_BYTES = 5 * 1024 * 1024
const MAX_AUDIO_BYTES = 50 * 1024 * 1024
const ALLOWED_COVER_TYPES = ['image/jpeg', 'image/png', 'image/webp']
const ALLOWED_AUDIO_EXTS = ['mp3', 'flac', 'wav']
const genreOptions = ['流行', '民谣', '摇滚', '电子', '说唱', 'R&B', '爵士', '古典', '轻音乐']

const activeTab = ref('upload')

// ================= Tab 1: 上传新歌 =================
const uploadFormRef = ref(null)
const coverUploading = ref(false)
const audioUploading = ref(false)
const submittingSong = ref(false)
const audioFileName = ref('')
const audioFileSize = ref(0)
const audioProgress = ref(0)
const audioProgressStatus = ref('')

const uploadForm = reactive({
    name: '',
    artist: '',
    album: '',
    genre: '',
    duration: null,
    audioObjectKey: '',
    coverUrl: '',
    rawLyrics: ''
})

const uploadRules = {
    name: [
        { required: true, message: '请输入歌名', trigger: 'blur' },
        { max: 200, message: '歌名不能超过200个字符', trigger: 'blur' }
    ],
    duration: [
        { required: true, message: '请填写音频时长（秒）', trigger: 'change' },
        { type: 'number', min: 1, max: 86400, message: '时长须在 1 至 86400 秒之间', trigger: 'change' }
    ],
    audioObjectKey: [{ required: true, message: '请先上传音频文件', trigger: 'change' }]
}

const getFileExt = (name = '') => {
    const idx = name.lastIndexOf('.')
    return idx >= 0 ? name.slice(idx + 1).toLowerCase() : ''
}

const beforeCoverUpload = (file) => {
    const ext = getFileExt(file.name)
    const validType = ALLOWED_COVER_TYPES.includes(file.type) || ['jpg', 'jpeg', 'png', 'webp'].includes(ext)
    if (!validType) {
        ElMessage.error('封面仅支持 jpg、png 或 webp 格式')
        return false
    }
    if (file.size > MAX_COVER_BYTES) {
        ElMessage.error('封面大小不能超过 5MB')
        return false
    }
    return true
}

const handleCoverUpload = async ({ file }) => {
    coverUploading.value = true
    try {
        const res = await uploadCoverImage(file)
        uploadForm.coverUrl = res.url
        ElMessage.success('封面上传成功')
    } catch (error) {
        ElMessage.error(error?.response?.data?.message || error?.message || '封面上传失败')
    } finally {
        coverUploading.value = false
    }
}

const detectAudioDuration = (file) =>
    new Promise((resolve) => {
        const objectUrl = URL.createObjectURL(file)
        const audio = new Audio()
        audio.preload = 'metadata'
        const cleanup = () => {
            audio.onloadedmetadata = null
            audio.onerror = null
            URL.revokeObjectURL(objectUrl)
        }
        audio.onloadedmetadata = () => {
            const seconds = Number.isFinite(audio.duration) && audio.duration > 0 ? Math.round(audio.duration) : null
            cleanup()
            resolve(seconds)
        }
        audio.onerror = () => {
            cleanup()
            resolve(null)
        }
        audio.src = objectUrl
    })

const inferAudioContentType = (file) => {
    if (file.type) return file.type
    const ext = getFileExt(file.name)
    if (ext === 'mp3') return 'audio/mpeg'
    if (ext === 'flac') return 'audio/flac'
    if (ext === 'wav') return 'audio/wav'
    return 'application/octet-stream'
}

const beforeAudioUpload = (file) => {
    const ext = getFileExt(file.name)
    if (!ALLOWED_AUDIO_EXTS.includes(ext)) {
        ElMessage.error('音频仅支持 mp3、flac 或 wav 格式')
        return false
    }
    if (file.size <= 0 || file.size > MAX_AUDIO_BYTES) {
        ElMessage.error('音频文件大小须在 1 字节至 50MB 之间')
        return false
    }
    return true
}

const handleAudioUpload = async ({ file }) => {
    audioUploading.value = true
    audioFileName.value = file.name
    audioFileSize.value = file.size
    audioProgress.value = 0
    audioProgressStatus.value = ''
    uploadForm.audioObjectKey = ''

    const durationPromise = detectAudioDuration(file)
    try {
        const contentType = inferAudioContentType(file)
        const presign = await presignAudioUpload({
            fileName: file.name,
            fileSize: file.size,
            contentType
        })

        await putAudioToPresignedUrl(
            presign.uploadUrl,
            file,
            presign.contentType || contentType,
            (percent) => {
                audioProgress.value = percent
            }
        )

        audioProgress.value = 100
        await verifyAudioUpload(presign.objectKey)
        audioProgressStatus.value = 'success'
        uploadForm.audioObjectKey = presign.objectKey
        if (!uploadForm.name.trim()) {
            const baseName = file.name.replace(/\.[^.]+$/, '').trim()
            if (baseName) uploadForm.name = baseName.slice(0, 200)
        }
        const detectedDuration = await durationPromise
        if (detectedDuration && !uploadForm.duration) {
            uploadForm.duration = detectedDuration
        }
        uploadFormRef.value?.clearValidate?.(['audioObjectKey'])
        ElMessage.success('音频直传并校验通过')
    } catch (error) {
        audioProgressStatus.value = 'exception'
        ElMessage.error(error?.response?.data?.message || error?.message || '音频上传失败，请重试')
    } finally {
        audioUploading.value = false
    }
}

const resetUploadForm = () => {
    uploadForm.name = ''
    uploadForm.artist = ''
    uploadForm.album = ''
    uploadForm.genre = ''
    uploadForm.duration = null
    uploadForm.audioObjectKey = ''
    uploadForm.coverUrl = ''
    uploadForm.rawLyrics = ''
    audioFileName.value = ''
    audioFileSize.value = 0
    audioProgress.value = 0
    audioProgressStatus.value = ''
    uploadFormRef.value?.clearValidate?.()
}

const handleSubmitSong = async () => {
    if (!uploadFormRef.value) return
    try {
        await uploadFormRef.value.validate()
    } catch {
        return
    }
    submittingSong.value = true
    try {
        await createCreatorSong({
            name: uploadForm.name.trim(),
            artist: uploadForm.artist.trim() || null,
            album: uploadForm.album.trim() || null,
            genre: uploadForm.genre ? uploadForm.genre.trim() : null,
            duration: uploadForm.duration,
            audioObjectKey: uploadForm.audioObjectKey,
            coverUrl: uploadForm.coverUrl || null,
            rawLyrics: uploadForm.rawLyrics.trim() || null
        })
        ElMessage.success('新歌已提交审核，AI 歌词识别任务已入队')
        resetUploadForm()
        activeTab.value = 'songs'
        await loadSongs(1)
        loadStatsOverview()
        loadTrendSongs()
    } catch (error) {
        ElMessage.error(error?.response?.data?.message || error?.message || '提交新歌失败，请稍后重试')
    } finally {
        submittingSong.value = false
    }
}

// ================= Tab 2: 作品管理 =================
const songs = ref([])
const lyricEditor = ref(null)
const songsLoading = ref(false)
const songsPage = ref(1)
const songsPageSize = 10
const songsTotal = ref(0)
const togglingMap = reactive({})

const resubmitOpen = ref(false)
const resubmitSong = ref(null)
const resubmitting = ref(false)
const resubmitCoverUploading = ref(false)
const resubmitForm = reactive({
    name: '',
    artist: '',
    album: '',
    genre: '',
    duration: null,
    coverUrl: '',
    rawLyrics: ''
})

function openResubmit(song) {
    resubmitSong.value = song
    Object.assign(resubmitForm, {
        name: song.name || '',
        artist: song.artist || '',
        album: song.album || '',
        genre: song.genre || '',
        duration: song.duration ?? null,
        coverUrl: '',
        rawLyrics: ''
    })
    resubmitOpen.value = true
}

async function handleResubmitCoverUpload({ file }) {
    resubmitCoverUploading.value = true
    try {
        const result = await uploadCoverImage(file)
        resubmitForm.coverUrl = result.url
    } catch (error) {
        ElMessage.error(error?.response?.data?.message || error?.message || '封面上传失败')
    } finally {
        resubmitCoverUploading.value = false
    }
}

async function handleResubmit() {
    if (!resubmitSong.value || !resubmitForm.name.trim() || resubmitting.value || resubmitCoverUploading.value) {
        return
    }
    resubmitting.value = true
    try {
        await resubmitCreatorSong(resubmitSong.value.id, {
            name: resubmitForm.name.trim(),
            artist: resubmitForm.artist.trim() || null,
            album: resubmitForm.album.trim() || null,
            genre: resubmitForm.genre.trim() || null,
            duration: resubmitForm.duration ?? null,
            coverUrl: resubmitForm.coverUrl || null,
            rawLyrics: resubmitForm.rawLyrics.trim() || null
        })
        resubmitOpen.value = false
        ElMessage.success('作品已重新提交审核')
        await loadSongs(songsPage.value)
    } catch (error) {
        ElMessage.error(error?.response?.data?.message || error?.message || '重新提交失败，请稍后重试')
    } finally {
        resubmitting.value = false
    }
}


const AUDIT_META = {
    PENDING: { label: '待审核', type: 'warning' },
    APPROVED: { label: '已通过', type: 'success' },
    REJECTED: { label: '已驳回', type: 'danger' }
}
const auditMeta = (status) => AUDIT_META[status] || { label: status || '未知', type: 'info' }

const LYRIC_META = {
    pending: { label: '排队中', type: 'info' },
    running: { label: '识别中', type: 'primary' },
    ready: { label: '已就绪', type: 'success' },
    review: { label: '待人工复核', type: 'warning' },
    failed: { label: '生成失败', type: 'danger' }
}
const lyricMeta = (status) => LYRIC_META[status] || { label: '未入队', type: 'info' }

const loadSongs = async (page = 1) => {
    songsLoading.value = true
    songsPage.value = page
    try {
        const data = await listCreatorSongs({ page, pageSize: songsPageSize })
        songs.value = data?.items ?? []
        songsTotal.value = data?.total ?? 0
    } catch (error) {
        ElMessage.error(error?.response?.data?.message || error?.message || '加载作品列表失败')
    } finally {
        songsLoading.value = false
    }
}

const handleTogglePublish = async (row, nextOnline) => {
    const nextStatus = nextOnline ? 'ONLINE' : 'OFFLINE'
    togglingMap[row.id] = true
    try {
        const updated = await updateCreatorSongStatus(row.id, nextStatus)
        row.publishStatus = updated?.publishStatus || nextStatus
        ElMessage.success(nextOnline ? '作品已上架' : '作品已下架')
    } catch (error) {
        ElMessage.error(error?.response?.data?.message || error?.message || '切换状态失败')
    } finally {
        togglingMap[row.id] = false
    }
}

// ================= Tab 3: 数据看板 =================
const overviewLoading = ref(false)
const overview = reactive({
    songCount: 0,
    totalPlayCount: 0,
    totalLikeCount: 0,
    yesterdayPlayCount: 0
})

const trendSongsLoading = ref(false)
const trendSongOptions = ref([])
const selectedSongId = ref(null)
const trendDays = ref(7)
const trendLoading = ref(false)
const trendError = ref('')
const trendData = ref(null)

const chartRef = ref(null)
let chartInstance = null
let resizeObserver = null

const loadStatsOverview = async () => {
    overviewLoading.value = true
    try {
        const data = await getCreatorStatsOverview()
        overview.songCount = data?.songCount ?? 0
        overview.totalPlayCount = data?.totalPlayCount ?? 0
        overview.totalLikeCount = data?.totalLikeCount ?? 0
        overview.yesterdayPlayCount = data?.yesterdayPlayCount ?? 0
    } catch (error) {
        ElMessage.error(error?.response?.data?.message || error?.message || '加载数据概览失败')
    } finally {
        overviewLoading.value = false
    }
}

const loadTrendSongs = async () => {
    trendSongsLoading.value = true
    try {
        const data = await listCreatorSongs({ page: 1, pageSize: 100 })
        trendSongOptions.value = data?.items ?? []
        if (!selectedSongId.value && trendSongOptions.value.length > 0) {
            selectedSongId.value = trendSongOptions.value[0].id
        } else if (
            selectedSongId.value &&
            !trendSongOptions.value.some((item) => item.id === selectedSongId.value)
        ) {
            selectedSongId.value = trendSongOptions.value[0]?.id ?? null
        }
    } catch {
        /* 列表失败时保持原状态 */
    } finally {
        trendSongsLoading.value = false
    }
}

const ensureChart = () => {
    if (!chartRef.value) return null
    if (!chartInstance) {
        chartInstance = echarts.init(chartRef.value)
        if (typeof ResizeObserver !== 'undefined') {
            resizeObserver = new ResizeObserver(() => {
                chartInstance?.resize()
            })
            resizeObserver.observe(chartRef.value)
        }
    }
    return chartInstance
}

const renderChart = async () => {
    if (activeTab.value !== 'stats') return
    await nextTick()
    const chart = ensureChart()
    if (!chart) return

    const points = trendData.value?.trend ?? []
    const dates = points.map((p) => String(p.date || '').slice(5))
    const counts = points.map((p) => Number(p.playCount ?? 0))

    chart.setOption({
        color: ['#e94860'],
        tooltip: {
            trigger: 'axis',
            formatter: (params) => {
                const first = Array.isArray(params) ? params[0] : params
                if (!first) return ''
                const fullDate = points[first.dataIndex]?.date || first.axisValue
                return `${fullDate}<br/>有效播放：<b>${numberFormat.format(first.data ?? 0)}</b> 次`
            }
        },
        grid: {
            left: 44,
            right: 24,
            top: 24,
            bottom: 36
        },
        xAxis: {
            type: 'category',
            boundaryGap: false,
            data: dates,
            axisLine: { lineStyle: { color: '#dde3ea' } },
            axisLabel: { color: '#6b798c' }
        },
        yAxis: {
            type: 'value',
            minInterval: 1,
            splitLine: { lineStyle: { color: '#f0f3f7' } },
            axisLabel: { color: '#6b798c' }
        },
        series: [
            {
                name: '有效播放',
                type: 'line',
                smooth: true,
                symbolSize: 6,
                lineStyle: { width: 2.5, color: '#e94860' },
                areaStyle: {
                    color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [
                        { offset: 0, color: 'rgba(233, 72, 96, 0.25)' },
                        { offset: 1, color: 'rgba(233, 72, 96, 0.02)' }
                    ])
                },
                data: counts
            }
        ]
    })
    chart.resize()
}

const loadTrend = async () => {
    if (!selectedSongId.value) {
        trendData.value = null
        return
    }
    trendLoading.value = true
    trendError.value = ''
    try {
        trendData.value = await getCreatorSongTrend(selectedSongId.value, trendDays.value)
        await renderChart()
    } catch (error) {
        trendError.value = error?.response?.data?.message || error?.message || '加载播放趋势失败'
    } finally {
        trendLoading.value = false
    }
}

watch(activeTab, async (tab) => {
    if (tab === 'songs' && songs.value.length === 0) {
        loadSongs(1)
    } else if (tab === 'stats') {
        await loadStatsOverview()
        await loadTrendSongs()
        if (selectedSongId.value) {
            await loadTrend()
        } else {
            await renderChart()
        }
    }
})

// ================= 工具函数 =================
const formatFileSize = (bytes) => {
    if (!bytes) return '0 B'
    if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
    return `${(bytes / (1024 * 1024)).toFixed(2)} MB`
}

const formatDuration = (seconds) => {
    if (!seconds || seconds <= 0) return '--'
    const m = Math.floor(seconds / 60)
    const s = Math.floor(seconds % 60)
    return `${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`
}

const formatDateTime = (value) => {
    if (!value) return '—'
    const text = String(value).replace('T', ' ')
    return text.length > 19 ? text.slice(0, 19) : text
}

onMounted(() => {
    loadSongs(1)
    loadStatsOverview()
    loadTrendSongs()
})

onBeforeUnmount(() => {
    resizeObserver?.disconnect()
    resizeObserver = null
    chartInstance?.dispose()
    chartInstance = null
})
</script>

<style scoped>
.resubmit-remark {
    margin-bottom: 16px;
}

.resubmit-cover {
    display: flex;
    align-items: center;
    gap: 12px;
}

.resubmit-cover img {
    width: 48px;
    height: 48px;
    border-radius: 6px;
    object-fit: cover;
}


.creator-studio {
    padding: 28px 32px 48px;
    box-sizing: border-box;
}
.studio-inner {
    max-width: 1120px;
    margin: 0 auto;
    display: flex;
    flex-direction: column;
    gap: 18px;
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
.studio-tabs :deep(.el-tabs__item.is-active) {
    color: #e94860;
}
.studio-tabs :deep(.el-tabs__active-bar) {
    background-color: #e94860;
}
.studio-tabs :deep(.el-tabs__item:hover) {
    color: #e94860;
}
.panel-card {
    border-radius: 14px;
    border: 1px solid #ebeff4;
    background: #fff;
}
.media-grid {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 24px;
    margin-bottom: 8px;
}
.cover-uploader-row {
    display: flex;
    align-items: center;
    gap: 16px;
}
.cover-placeholder,
.cover-preview-box {
    width: 120px;
    height: 120px;
    border-radius: 12px;
    overflow: hidden;
    position: relative;
}
.cover-placeholder {
    border: 1px dashed #cfd7e2;
    background: #f8fafc;
    color: #758498;
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    gap: 6px;
    font-size: 12px;
    cursor: pointer;
    transition: border-color 0.2s, color 0.2s;
}
.cover-placeholder:hover {
    border-color: #e94860;
    color: #e94860;
}
.placeholder-icon {
    font-size: 24px;
}
.cover-preview {
    width: 100%;
    height: 100%;
    object-fit: cover;
    display: block;
}
.cover-overlay {
    position: absolute;
    inset: 0;
    background: rgba(20, 28, 38, 0.48);
    color: #fff;
    font-size: 12px;
    display: flex;
    align-items: center;
    justify-content: center;
    opacity: 0;
    transition: opacity 0.2s;
}
.cover-preview-box:hover .cover-overlay {
    opacity: 1;
}
.cover-hints {
    font-size: 12px;
    color: #8492a6;
}
.cover-hints p {
    margin: 0 0 6px;
}
.audio-upload-box {
    width: 100%;
    padding: 16px;
    border-radius: 12px;
    border: 1px dashed #d3dce6;
    background: #f8fafc;
    box-sizing: border-box;
    display: flex;
    flex-direction: column;
    gap: 12px;
}
.audio-status {
    display: flex;
    flex-direction: column;
    gap: 8px;
}
.audio-meta {
    display: flex;
    align-items: center;
    gap: 8px;
    font-size: 13px;
}
.audio-name {
    color: #2f3d4f;
    font-weight: 500;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
    max-width: 240px;
}
.audio-size {
    color: #8492a6;
    font-size: 12px;
}
.upload-tip {
    margin: 0;
    font-size: 12px;
    color: #8492a6;
    line-height: 1.5;
}
.form-grid {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 0 24px;
}
.form-actions {
    display: flex;
    justify-content: flex-end;
    gap: 12px;
    margin-top: 8px;
}
.brand-btn {
    --el-button-bg-color: #e94860;
    --el-button-border-color: #e94860;
    --el-button-hover-bg-color: #f06075;
    --el-button-hover-border-color: #f06075;
}
.toolbar {
    display: flex;
    align-items: center;
    justify-content: space-between;
    margin-bottom: 14px;
}
.toolbar-summary {
    font-size: 13px;
    color: #6b798c;
}
.song-cell {
    display: flex;
    align-items: center;
    gap: 12px;
}
.song-thumb {
    width: 44px;
    height: 44px;
    border-radius: 8px;
    object-fit: cover;
    background: #f0f2f5;
    flex-shrink: 0;
}
.song-cell-meta {
    min-width: 0;
}
.song-title {
    font-size: 14px;
    font-weight: 600;
    color: #2b384a;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
}
.song-sub {
    margin-top: 3px;
    font-size: 12px;
    color: #8492a6;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
}
.pagination-wrap {
    display: flex;
    justify-content: flex-end;
    margin-top: 16px;
}
.stats-grid {
    display: grid;
    grid-template-columns: repeat(4, minmax(0, 1fr));
    gap: 16px;
    margin-bottom: 18px;
}
.stat-card {
    border-radius: 14px;
    border: 1px solid #ebeff4;
    background: #fff;
}
.stat-label {
    display: flex;
    align-items: center;
    gap: 6px;
    font-size: 13px;
    color: #707f93;
}
.stat-value {
    margin-top: 10px;
    font-size: 28px;
    font-weight: 700;
    color: #263344;
    font-variant-numeric: tabular-nums;
}
.stat-value small {
    margin-left: 4px;
    font-size: 13px;
    font-weight: 500;
    color: #8492a6;
}
.chart-toolbar {
    display: flex;
    align-items: center;
    justify-content: space-between;
    flex-wrap: wrap;
    gap: 12px;
    margin-bottom: 14px;
}
.chart-controls {
    display: flex;
    align-items: center;
    flex-wrap: wrap;
    gap: 12px;
}
.control-label {
    font-size: 13px;
    color: #6b798c;
}
.chart-wrap {
    width: 100%;
    min-height: 340px;
}
.trend-chart {
    width: 100%;
    height: 340px;
}
.chart-empty {
    padding: 24px 0;
}
.chart-error {
    padding: 28px 16px;
    display: flex;
    align-items: center;
    justify-content: center;
    gap: 12px;
    color: #c45656;
}
@media (max-width: 960px) {
    .media-grid,
    .form-grid {
        grid-template-columns: 1fr;
    }
    .stats-grid {
        grid-template-columns: repeat(2, minmax(0, 1fr));
    }
}
@media (max-width: 600px) {
    .creator-studio {
        padding: 18px 14px 36px;
    }
    .stats-grid {
        grid-template-columns: 1fr;
    }
}
</style>
