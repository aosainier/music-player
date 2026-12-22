<template>
    <section class="admin-dashboard" aria-labelledby="admin-dashboard-title">
        <div class="dashboard-inner">
            <header class="page-header">
                <div>
                    <h1 id="admin-dashboard-title">管理后台</h1>
                    <p class="page-subtitle">集中处理新歌审核、创作者入驻审批、用户举报与异常歌词人工复核</p>
                </div>
                <el-button plain size="small" :loading="refreshingAll" @click="refreshActiveAndCounts">
                    刷新数据
                </el-button>
            </header>

            <div v-if="auditionTrack" class="audition-bar">
                <div class="audition-info">
                    <el-icon class="audition-icon"><Headset /></el-icon>
                    <span class="audition-title">{{ auditionTrack.title }}</span>
                    <span class="audition-artist">{{ auditionTrack.artist || '未知歌手' }}</span>
                </div>
                <audio ref="auditionAudioRef" :src="auditionTrack.previewUrl" controls class="audition-player" />
                <el-button link type="info" @click="stopAudition">关闭试听</el-button>
            </div>

            <el-tabs v-model="activeTab" class="dashboard-tabs">
                <!-- 1. 新歌审核 -->
                <el-tab-pane name="songs">
                    <template #label>
                        <span class="tab-label">
                            新歌审核
                            <el-badge v-if="pendingCounts.songs > 0" :value="pendingCounts.songs" class="tab-badge" />
                        </span>
                    </template>

                    <el-card shadow="never" class="panel-card">
                        <div class="toolbar">
                            <span class="toolbar-summary">待审核歌曲：{{ pendingTotal }} 首</span>
                            <el-button plain size="small" :loading="pendingLoading" @click="loadPendingSongs(pendingPage)">
                                刷新
                            </el-button>
                        </div>

                        <el-table :data="pendingSongs" v-loading="pendingLoading" empty-text="暂无待审核歌曲">
                            <el-table-column label="作品" min-width="240">
                                <template #default="{ row }">
                                    <div class="media-cell">
                                        <img
                                            class="song-thumb"
                                            :src="row.cover || `/api/songs/${row.id}/cover`"
                                            alt=""
                                            @error="handleCoverError"
                                        />
                                        <div class="cell-meta">
                                            <div class="cell-title">{{ row.name }}</div>
                                            <div class="cell-sub">
                                                {{ row.artist || '未知歌手' }} · {{ row.album || '未知专辑' }}
                                                <template v-if="row.genre"> · {{ row.genre }}</template>
                                            </div>
                                        </div>
                                    </div>
                                </template>
                            </el-table-column>

                            <el-table-column label="创作者" min-width="150">
                                <template #default="{ row }">
                                    <div class="media-cell">
                                        <el-avatar :size="28" :src="row.creatorAvatar || undefined">
                                            {{ (row.creatorNickname || row.creatorUsername || '?').slice(0, 1) }}
                                        </el-avatar>
                                        <div class="cell-meta">
                                            <div class="cell-text">{{ row.creatorNickname || row.creatorUsername || '未知创作者' }}</div>
                                            <div v-if="row.creatorUsername" class="cell-sub">@{{ row.creatorUsername }}</div>
                                        </div>
                                    </div>
                                </template>
                            </el-table-column>

                            <el-table-column label="时长" width="85" align="center">
                                <template #default="{ row }">{{ formatDuration(row.duration) }}</template>
                            </el-table-column>

                            <el-table-column label="试听" width="120" align="center">
                                <template #default="{ row }">
                                    <el-button
                                        v-if="row.previewUrl"
                                        size="small"
                                        :type="isAuditioning('songs', row.id) ? 'primary' : 'default'"
                                        plain
                                        @click="toggleAudition('songs', row.id, row.name, row.artist, row.previewUrl)"
                                    >
                                        <el-icon class="el-icon--left">
                                            <VideoPause v-if="isAuditioning('songs', row.id)" />
                                            <VideoPlay v-else />
                                        </el-icon>
                                        {{ isAuditioning('songs', row.id) ? '停止' : '试听' }}
                                    </el-button>
                                    <span v-else class="muted">无音频</span>
                                </template>
                            </el-table-column>

                            <el-table-column label="提交时间" width="165">
                                <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
                            </el-table-column>

                            <el-table-column label="操作" width="190" align="center" fixed="right">
                                <template #default="{ row }">
                                    <el-button
                                        type="success"
                                        link
                                        :loading="Boolean(songActionLoading[row.id])"
                                        @click="handleApproveSong(row)"
                                    >
                                        通过并上架
                                    </el-button>
                                    <el-button
                                        type="danger"
                                        link
                                        :disabled="Boolean(songActionLoading[row.id])"
                                        @click="openRejectModal('song', row)"
                                    >
                                        驳回
                                    </el-button>
                                </template>
                            </el-table-column>
                        </el-table>

                        <div v-if="pendingTotal > pageSize" class="pagination-wrap">
                            <el-pagination
                                :current-page="pendingPage"
                                :page-size="pageSize"
                                :total="pendingTotal"
                                layout="total, prev, pager, next"
                                @current-change="loadPendingSongs"
                            />
                        </div>
                    </el-card>
                </el-tab-pane>

                <!-- 2. 创作者审批 -->
                <el-tab-pane name="creators">
                    <template #label>
                        <span class="tab-label">
                            创作者审批
                            <el-badge v-if="pendingCounts.creators > 0" :value="pendingCounts.creators" class="tab-badge" />
                        </span>
                    </template>

                    <el-card shadow="never" class="panel-card">
                        <div class="toolbar">
                            <div class="filter-group">
                                <el-select
                                    v-model="creatorStatusFilter"
                                    placeholder="全部状态"
                                    clearable
                                    style="width: 140px"
                                    @change="loadCreatorApplications(1)"
                                >
                                    <el-option label="待审核" value="PENDING" />
                                    <el-option label="已通过" value="APPROVED" />
                                    <el-option label="已驳回" value="REJECTED" />
                                </el-select>
                                <span class="toolbar-summary">共 {{ creatorTotal }} 条申请</span>
                            </div>
                            <el-button plain size="small" :loading="creatorLoading" @click="loadCreatorApplications(creatorPage)">
                                刷新
                            </el-button>
                        </div>

                        <el-table :data="creatorApps" v-loading="creatorLoading" empty-text="暂无创作者入驻申请">
                            <el-table-column label="申请人" min-width="160">
                                <template #default="{ row }">
                                    <div class="media-cell">
                                        <el-avatar :size="28" :src="row.avatar || undefined">
                                            {{ (row.nickname || row.username || '?').slice(0, 1) }}
                                        </el-avatar>
                                        <div class="cell-meta">
                                            <div class="cell-text">{{ row.nickname || row.username || `用户 #${row.userId}` }}</div>
                                            <div v-if="row.username" class="cell-sub">@{{ row.username }}</div>
                                        </div>
                                    </div>
                                </template>
                            </el-table-column>

                            <el-table-column prop="artistName" label="申请艺名" min-width="130" />

                            <el-table-column label="简介" min-width="200" show-overflow-tooltip>
                                <template #default="{ row }">{{ row.bio || '未填写' }}</template>
                            </el-table-column>

                            <el-table-column label="作品集" min-width="150">
                                <template #default="{ row }">
                                    <a
                                        v-if="isSafeHttpUrl(row.portfolioUrl)"
                                        :href="row.portfolioUrl"
                                        target="_blank"
                                        rel="noopener noreferrer"
                                        class="ext-link"
                                    >
                                        查看作品集
                                    </a>
                                    <span v-else class="muted">{{ row.portfolioUrl || '未填写' }}</span>
                                </template>
                            </el-table-column>

                            <el-table-column label="状态" width="100" align="center">
                                <template #default="{ row }">
                                    <el-tag :type="creatorStatusMeta(row.status).type" effect="light">
                                        {{ creatorStatusMeta(row.status).label }}
                                    </el-tag>
                                </template>
                            </el-table-column>

                            <el-table-column label="提交时间" width="165">
                                <template #default="{ row }">{{ formatDateTime(row.createdAt) }}</template>
                            </el-table-column>

                            <el-table-column label="操作" width="160" align="center" fixed="right">
                                <template #default="{ row }">
                                    <template v-if="row.status === 'PENDING'">
                                        <el-button
                                            type="success"
                                            link
                                            :loading="Boolean(creatorActionLoading[row.id])"
                                            @click="handleApproveCreator(row)"
                                        >
                                            一键通过
                                        </el-button>
                                        <el-button
                                            type="danger"
                                            link
                                            :disabled="Boolean(creatorActionLoading[row.id])"
                                            @click="openRejectModal('creator', row)"
                                        >
                                            驳回
                                        </el-button>
                                    </template>
                                    <el-tooltip v-else-if="row.reviewRemark" :content="row.reviewRemark" placement="top">
                                        <span class="muted remark-ellipsis">{{ row.reviewRemark }}</span>
                                    </el-tooltip>
                                    <span v-else class="muted">已审批</span>
                                </template>
                            </el-table-column>
                        </el-table>

                        <div v-if="creatorTotal > pageSize" class="pagination-wrap">
                            <el-pagination
                                :current-page="creatorPage"
                                :page-size="pageSize"
                                :total="creatorTotal"
                                layout="total, prev, pager, next"
                                @current-change="loadCreatorApplications"
                            />
                        </div>
                    </el-card>
                </el-tab-pane>

                <!-- 3. 举报处理 -->
                <el-tab-pane name="reports">
                    <template #label>
                        <span class="tab-label">
                            举报处理
                            <el-badge v-if="pendingCounts.reports > 0" :value="pendingCounts.reports" class="tab-badge" />
                        </span>
                    </template>

                    <el-card shadow="never" class="panel-card">
                        <div class="toolbar">
                            <div class="filter-group">
                                <el-select
                                    v-model="reportStatusFilter"
                                    placeholder="全部状态"
                                    clearable
                                    style="width: 130px"
                                    @change="loadReports(1)"
                                >
                                    <el-option label="待处理" value="PENDING" />
                                    <el-option label="已处理" value="RESOLVED" />
                                    <el-option label="已忽略" value="DISMISSED" />
                                </el-select>
                                <el-select
                                    v-model="reportTypeFilter"
                                    placeholder="全部类型"
                                    clearable
                                    style="width: 130px"
                                    @change="loadReports(1)"
                                >
                                    <el-option label="歌曲" value="SONG" />
                                    <el-option label="评论" value="COMMENT" />
                                    <el-option label="歌词" value="LYRIC" />
                                </el-select>
                                <span class="toolbar-summary">共 {{ reportsTotal }} 条举报</span>
                            </div>
                            <el-button plain size="small" :loading="reportsLoading" @click="loadReports(reportsPage)">
                                刷新
                            </el-button>
                        </div>

                        <el-table :data="reports" v-loading="reportsLoading" empty-text="暂无举报记录">
                            <el-table-column label="举报对象" min-width="230">
                                <template #default="{ row }">
                                    <div class="target-cell">
                                        <el-tag size="small" effect="plain">{{ targetTypeLabel(row.targetType) }}</el-tag>
                                        <span class="target-summary" :title="row.targetSummary || `#${row.targetId}`">
                                            {{ row.targetSummary || `#${row.targetId}` }}
                                        </span>
                                        <el-tag
                                            v-if="row.targetType === 'SONG' && row.targetSongModerationStatus === 'BANNED'"
                                            size="small"
                                            type="danger"
                                            effect="dark"
                                        >
                                            已封禁
                                        </el-tag>
                                        <el-tag
                                            v-else-if="row.targetType === 'SONG' && row.targetSongPublishStatus"
                                            size="small"
                                            :type="row.targetSongPublishStatus === 'ONLINE' ? 'success' : 'info'"
                                            effect="light"
                                        >
                                            {{ row.targetSongPublishStatus === 'ONLINE' ? '上架中' : '已下架' }}
                                        </el-tag>
                                    </div>
                                </template>
                            </el-table-column>

                            <el-table-column label="举报原因" min-width="200">
                                <template #default="{ row }">
                                    <div class="reason-cell">
                                        <span class="reason-text" :title="row.reason">{{ row.reason }}</span>
                                        <el-button link type="primary" size="small" @click="openReportDetail(row)">
                                            查看详情
                                        </el-button>
                                    </div>
                                </template>
                            </el-table-column>

                            <el-table-column label="举报人" width="130">
                                <template #default="{ row }">
                                    {{ row.reporterNickname || row.reporterUsername || `用户 #${row.reporterId}` }}
                                </template>
                            </el-table-column>

                            <el-table-column label="状态" width="95" align="center">
                                <template #default="{ row }">
                                    <el-tag :type="reportStatusMeta(row.status).type" effect="light">
                                        {{ reportStatusMeta(row.status).label }}
                                    </el-tag>
                                </template>
                            </el-table-column>

                            <el-table-column label="举报时间" width="165">
                                <template #default="{ row }">{{ formatDateTime(row.createdAt) }}</template>
                            </el-table-column>

                            <el-table-column label="操作" width="210" align="center" fixed="right">
                                <template #default="{ row }">
                                    <template v-if="row.status === 'PENDING'">
                                        <el-button
                                            type="info"
                                            link
                                            :disabled="Boolean(reportActionLoading[row.id])"
                                            @click="handleDismissReport(row)"
                                        >
                                            忽略
                                        </el-button>
                                        <el-button
                                            v-if="row.targetType === 'SONG'"
                                            type="danger"
                                            link
                                            :loading="Boolean(reportActionLoading[row.id])"
                                            @click="handleOfflineSongReport(row)"
                                        >
                                            封禁并下架
                                        </el-button>
                                        <el-button
                                            v-else
                                            type="primary"
                                            link
                                            :loading="Boolean(reportActionLoading[row.id])"
                                            @click="handleResolveNonSongReport(row)"
                                        >
                                            标记已处理
                                        </el-button>
                                    </template>
                                    <el-button
                                        v-else-if="row.targetType === 'SONG' && row.targetSongModerationStatus === 'BANNED'"
                                        type="warning"
                                        link
                                        :loading="Boolean(reportActionLoading[row.id])"
                                        @click="handleUnbanSongFromReport(row)"
                                    >
                                        解除封禁
                                    </el-button>
                                    <el-tooltip v-else-if="row.handleRemark" :content="row.handleRemark" placement="top">
                                        <span class="muted remark-ellipsis">{{ row.handleRemark }}</span>
                                    </el-tooltip>
                                    <span v-else class="muted">已办结</span>
                                </template>
                            </el-table-column>
                        </el-table>

                        <div v-if="reportsTotal > pageSize" class="pagination-wrap">
                            <el-pagination
                                :current-page="reportsPage"
                                :page-size="pageSize"
                                :total="reportsTotal"
                                layout="total, prev, pager, next"
                                @current-change="loadReports"
                            />
                        </div>
                    </el-card>
                </el-tab-pane>

                <!-- 4. 异常歌词复核 -->
                <el-tab-pane name="lyrics">
                    <template #label>
                        <span class="tab-label">
                            异常歌词复核
                            <el-badge v-if="pendingCounts.lyrics > 0" :value="pendingCounts.lyrics" class="tab-badge" />
                        </span>
                    </template>

                    <el-card shadow="never" class="panel-card">
                        <div class="toolbar">
                            <span class="toolbar-summary">待人工复核：{{ lyricTotal }} 首</span>
                            <el-button plain size="small" :loading="lyricLoading" @click="loadLyricQueue(lyricPage)">
                                刷新
                            </el-button>
                        </div>

                        <el-table
                            :data="lyricQueue"
                            v-loading="lyricLoading"
                            row-key="songId"
                            :expand-row-keys="expandedLyricKeys"
                            empty-text="暂无待人工复核的歌词任务"
                            @expand-change="handleLyricExpandChange"
                        >
                            <el-table-column type="expand">
                                <template #default="{ row }">
                                    <div class="lyric-expand-panel">
                                        <div v-if="row.previewUrl" class="lyric-audio-row">
                                            <span class="expand-label">音频试听</span>
                                            <el-button
                                                link type="primary"
                                                @click="toggleAudition('lyrics', row.songId, row.songName, row.artist, row.previewUrl)"
                                            >
                                                {{ isAuditioning('lyrics', row.songId) ? '停止' : '试听' }}
                                            </el-button>
                                        </div>

                                        <div class="lyric-editor-grid" :class="{ 'has-ref': Boolean(row.referenceText) }">
                                            <div v-if="row.referenceText" class="lyric-ref-box">
                                                <div class="expand-label">参考歌词原文</div>
                                                <el-input
                                                    :model-value="row.referenceText"
                                                    type="textarea"
                                                    :rows="10"
                                                    readonly
                                                />
                                            </div>
                                            <div class="lyric-edit-box">
                                                <div class="expand-label">
                                                    LRC 歌词编辑（每行需包含 [mm:ss.xx] 时间戳）
                                                </div>
                                                <el-input
                                                    v-model="ensureLyricDraft(row).lrcContent"
                                                    type="textarea"
                                                    :rows="10"
                                                    placeholder="例如：[00:01.00]清晨的光落在窗台"
                                                />
                                            </div>
                                        </div>

                                        <div class="lyric-expand-footer">
                                            <div class="offset-control">
                                                <span class="expand-label">整体偏移（秒）</span>
                                                <el-input-number
                                                    v-model="ensureLyricDraft(row).lyricOffset"
                                                    :min="-300"
                                                    :max="300"
                                                    :step="0.1"
                                                    :precision="1"
                                                    size="small"
                                                />
                                            </div>
                                            <div class="expand-actions">
                                                <el-button size="small" @click="resetLyricDraft(row)">重置草稿</el-button>
                                                <el-button
                                                    type="primary"
                                                    size="small"
                                                    class="brand-btn"
                                                    :loading="Boolean(lyricActionLoading[row.songId])"
                                                    @click="handleApproveLyric(row)"
                                                >
                                                    审核发布
                                                </el-button>
                                            </div>
                                        </div>
                                    </div>
                                </template>
                            </el-table-column>

                            <el-table-column label="歌曲" min-width="220">
                                <template #default="{ row }">
                                    <div class="media-cell">
                                        <img
                                            class="song-thumb"
                                            :src="row.cover || `/api/songs/${row.songId}/cover`"
                                            alt=""
                                            @error="handleCoverError"
                                        />
                                        <div class="cell-meta">
                                            <div class="cell-title">{{ row.songName || `歌曲 #${row.songId}` }}</div>
                                            <div class="cell-sub">{{ row.artist || '未知歌手' }}</div>
                                        </div>
                                    </div>
                                </template>
                            </el-table-column>

                            <el-table-column label="状态 / 重试" width="140" align="center">
                                <template #default="{ row }">
                                    <el-tag type="warning" effect="light">待复核</el-tag>
                                    <span class="attempts-text">×{{ row.attempts }}</span>
                                </template>
                            </el-table-column>

                            <el-table-column label="当前歌词预览" min-width="240">
                                <template #default="{ row }">
                                    <div class="lyric-snippet">{{ lyricPreview(row.lrcContent) }}</div>
                                </template>
                            </el-table-column>

                            <el-table-column label="操作" width="200" align="center" fixed="right">
                                <template #default="{ row }">
                                    <el-button type="primary" link @click="toggleLyricExpand(row)">
                                        {{ isLyricExpanded(row.songId) ? '收起编辑' : '展开编辑' }}
                                    </el-button>
                                    <el-button
                                        type="success"
                                        link
                                        :loading="Boolean(lyricActionLoading[row.songId])"
                                        @click="handleApproveLyric(row)"
                                    >
                                        审核发布
                                    </el-button>
                                </template>
                            </el-table-column>
                        </el-table>

                        <div v-if="lyricTotal > pageSize" class="pagination-wrap">
                            <el-pagination
                                :current-page="lyricPage"
                                :page-size="pageSize"
                                :total="lyricTotal"
                                layout="total, prev, pager, next"
                                @current-change="loadLyricQueue"
                            />
                        </div>
                    </el-card>
                </el-tab-pane>
                <el-tab-pane label="失败歌词任务" name="failed" lazy>
                    <AdminFailedLyricJobs @manual="openReviewQueue" />
                </el-tab-pane>
                <el-tab-pane label="作品管理" name="moderation" lazy>
                    <AdminSongModeration ref="moderationPanel" />
                </el-tab-pane>
                <el-tab-pane label="榜单维护" name="rank" lazy>
                    <AdminRankMaintenance />
                </el-tab-pane>
            </el-tabs>
        </div>

        <!-- 通用驳回原因弹窗（新歌审核 & 创作者审批共用） -->
        <el-dialog
            v-model="rejectDialog.visible"
            :title="rejectDialog.type === 'song' ? '驳回新歌' : '驳回创作者申请'"
            width="480px"
            destroy-on-close
        >
            <p class="dialog-hint">
                <template v-if="rejectDialog.type === 'song'">
                    请填写驳回《{{ rejectDialog.targetName }}》的原因，该原因将展示给创作者。
                </template>
                <template v-else>
                    请填写驳回「{{ rejectDialog.targetName }}」入驻申请的原因，申请人可修改后重新提交。
                </template>
            </p>
            <el-form label-position="top">
                <el-form-item label="驳回原因（必填）" required>
                    <el-input
                        v-model="rejectDialog.reason"
                        type="textarea"
                        :rows="4"
                        maxlength="1000"
                        show-word-limit
                        placeholder="请输入具体驳回原因，例如音质不达标、版权存疑或资料不完整"
                    />
                </el-form-item>
            </el-form>
            <template #footer>
                <el-button @click="rejectDialog.visible = false">取消</el-button>
                <el-button type="danger" :loading="rejectDialog.submitting" @click="submitReject">
                    确认驳回
                </el-button>
            </template>
        </el-dialog>

        <!-- 举报详情弹窗 -->
        <el-dialog v-model="reportDetailVisible" title="举报详情" width="520px">
            <el-descriptions v-if="selectedReport" :column="1" border>
                <el-descriptions-item label="举报对象类型">
                    {{ targetTypeLabel(selectedReport.targetType) }}
                </el-descriptions-item>
                <el-descriptions-item label="对象摘要">
                    {{ selectedReport.targetSummary || `#${selectedReport.targetId}` }}
                </el-descriptions-item>
                <el-descriptions-item label="举报人">
                    {{ selectedReport.reporterNickname || selectedReport.reporterUsername || `用户 #${selectedReport.reporterId}` }}
                </el-descriptions-item>
                <el-descriptions-item label="举报原因">
                    <div class="multiline-text">{{ selectedReport.reason }}</div>
                </el-descriptions-item>
                <el-descriptions-item v-if="selectedReport.evidence" label="提交时的内容">
                    <div class="multiline-text">{{ selectedReport.evidence }}</div>
                </el-descriptions-item>
                <el-descriptions-item label="当前状态">
                    <el-tag :type="reportStatusMeta(selectedReport.status).type" size="small">
                        {{ reportStatusMeta(selectedReport.status).label }}
                    </el-tag>
                </el-descriptions-item>
                <el-descriptions-item label="举报时间">
                    {{ formatDateTime(selectedReport.createdAt) }}
                </el-descriptions-item>
                <el-descriptions-item v-if="selectedReport.handleRemark" label="处理备注">
                    <div class="multiline-text">{{ selectedReport.handleRemark }}</div>
                </el-descriptions-item>
            </el-descriptions>
            <template #footer>
                <el-button
                    v-if="selectedReport?.targetType === 'SONG' || selectedReport?.targetType === 'LYRIC'"
                    @click="openReportSong"
                >
                    作品操作记录
                </el-button>
                <el-button @click="reportDetailVisible = false">关闭</el-button>
            </template>
        </el-dialog>
    </section>
</template>

<script setup>
import { nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Headset, VideoPause, VideoPlay } from '@element-plus/icons-vue'
import AdminFailedLyricJobs from '../components/AdminFailedLyricJobs.vue'
import AdminRankMaintenance from '../components/AdminRankMaintenance.vue'
import AdminSongModeration from '../components/AdminSongModeration.vue'
import {
    approveLyricReview,
    auditPendingSong,
    handleAdminReport,
    listAdminReports,
    listCreatorApplications,
    listLyricReviewQueue,
    listPendingSongs,
    reviewCreatorApplication,
    unbanSong
} from '../api/admin'
import request from '../api/request'
import { handleCoverError } from '../utils/cover'

const pageSize = 10
const activeTab = ref('songs')
const moderationPanel = ref(null)
const refreshingAll = ref(false)

const pendingCounts = reactive({
    songs: 0,
    creators: 0,
    reports: 0,
    lyrics: 0
})

// ================= 共享单路音频试听 =================
const auditionScope = ref('')
const auditionTrack = ref(null)
const auditionAudioRef = ref(null)
let auditionRequest = null
let auditionObjectUrl = null

const isAuditioning = (scope, id) =>
    auditionScope.value === scope && auditionTrack.value?.id === id

const stopAudition = () => {
    auditionRequest?.abort()
    auditionRequest = null
    if (auditionAudioRef.value) {
        auditionAudioRef.value.pause()
    }
    if (auditionObjectUrl) {
        URL.revokeObjectURL(auditionObjectUrl)
        auditionObjectUrl = null
    }
    auditionTrack.value = null
    auditionScope.value = ''
}

const toggleAudition = async (scope, id, title, artist, previewUrl) => {
    const wasAuditioning = isAuditioning(scope, id)
    stopAudition()
    if (wasAuditioning) return

    const controller = new AbortController()
    auditionRequest = controller
    try {
        if (/^\/admin\/songs\/\d+\/local-audio$/.test(previewUrl)) {
            const response = await request.get(previewUrl, {
                responseType: 'blob',
                signal: controller.signal
            })
            if (controller.signal.aborted) return
            auditionObjectUrl = URL.createObjectURL(response.data)
            previewUrl = auditionObjectUrl
        }
        auditionScope.value = scope
        auditionTrack.value = { id, title, artist, previewUrl }
        await nextTick()
        if (!controller.signal.aborted) auditionAudioRef.value?.play?.().catch(() => {})
    } catch (error) {
        if (!controller.signal.aborted) ElMessage.error(error?.message || '加载试听音频失败')
    } finally {
        if (auditionRequest === controller) auditionRequest = null
    }
}

// ================= 1. 新歌审核 =================
const pendingSongs = ref([])
const pendingTotal = ref(0)
const pendingPage = ref(1)
const pendingLoading = ref(false)
const songActionLoading = reactive({})

const loadPendingSongs = async (page = 1) => {
    pendingLoading.value = true
    pendingPage.value = page
    try {
        const data = await listPendingSongs({ page, pageSize })
        pendingSongs.value = data?.items ?? []
        pendingTotal.value = data?.total ?? 0
        pendingCounts.songs = pendingTotal.value
    } catch (error) {
        ElMessage.error(error?.response?.data?.message || error?.message || '加载待审核歌曲失败')
    } finally {
        pendingLoading.value = false
    }
}

const handleApproveSong = async (row) => {
    songActionLoading[row.id] = true
    try {
        await auditPendingSong(row.id, { approved: true, remark: '审核通过' })
        if (isAuditioning('songs', row.id)) stopAudition()
        ElMessage.success(`《${row.name}》已通过审核并自动上架`)
        await loadPendingSongs(pendingPage.value)
    } catch (error) {
        ElMessage.error(error?.response?.data?.message || error?.message || '审核失败')
    } finally {
        songActionLoading[row.id] = false
    }
}

// ================= 2. 创作者审批 =================
const creatorApps = ref([])
const creatorTotal = ref(0)
const creatorPage = ref(1)
const creatorLoading = ref(false)
const creatorStatusFilter = ref('PENDING')
const creatorActionLoading = reactive({})

const CREATOR_STATUS_META = {
    PENDING: { label: '待审核', type: 'warning' },
    APPROVED: { label: '已通过', type: 'success' },
    REJECTED: { label: '已驳回', type: 'danger' }
}
const creatorStatusMeta = (status) => CREATOR_STATUS_META[status] || { label: status || '未知', type: 'info' }

const loadCreatorApplications = async (page = 1) => {
    creatorLoading.value = true
    creatorPage.value = page
    try {
        const data = await listCreatorApplications({
            status: creatorStatusFilter.value || undefined,
            page,
            pageSize
        })
        creatorApps.value = data?.items ?? []
        creatorTotal.value = data?.total ?? 0
        if (creatorStatusFilter.value === 'PENDING') {
            pendingCounts.creators = creatorTotal.value
        }
    } catch (error) {
        ElMessage.error(error?.response?.data?.message || error?.message || '加载创作者申请失败')
    } finally {
        creatorLoading.value = false
    }
}

const handleApproveCreator = async (row) => {
    creatorActionLoading[row.id] = true
    try {
        await reviewCreatorApplication({
            applicationId: row.id,
            status: 'APPROVED',
            reviewRemark: '审核通过'
        })
        ElMessage.success(`已通过「${row.artistName}」的创作者申请`)
        await loadCreatorApplications(creatorPage.value)
        if (creatorStatusFilter.value !== 'PENDING') refreshPendingBadge('creators')
    } catch (error) {
        ElMessage.error(error?.response?.data?.message || error?.message || '审批失败')
    } finally {
        creatorActionLoading[row.id] = false
    }
}

// ================= 通用驳回弹窗 =================
const rejectDialog = reactive({
    visible: false,
    type: 'song',
    targetId: null,
    targetName: '',
    reason: '',
    submitting: false
})

const openRejectModal = (type, row) => {
    rejectDialog.type = type
    rejectDialog.targetId = row.id
    rejectDialog.targetName = type === 'song' ? row.name : row.artistName
    rejectDialog.reason = ''
    rejectDialog.visible = true
}

const submitReject = async () => {
    const trimmed = rejectDialog.reason.trim()
    if (!trimmed) {
        ElMessage.warning('请填写驳回原因')
        return
    }
    rejectDialog.submitting = true
    try {
        if (rejectDialog.type === 'song') {
            await auditPendingSong(rejectDialog.targetId, { approved: false, remark: trimmed })
            if (isAuditioning('songs', rejectDialog.targetId)) stopAudition()
            ElMessage.success(`已驳回《${rejectDialog.targetName}》`)
            rejectDialog.visible = false
            await loadPendingSongs(pendingPage.value)
        } else {
            await reviewCreatorApplication({
                applicationId: rejectDialog.targetId,
                status: 'REJECTED',
                reviewRemark: trimmed
            })
            ElMessage.success(`已驳回「${rejectDialog.targetName}」的申请`)
            rejectDialog.visible = false
            await loadCreatorApplications(creatorPage.value)
            if (creatorStatusFilter.value !== 'PENDING') refreshPendingBadge('creators')
        }
    } catch (error) {
        ElMessage.error(error?.response?.data?.message || error?.message || '驳回失败')
    } finally {
        rejectDialog.submitting = false
    }
}

// ================= 3. 举报处理 =================
const reports = ref([])
const reportsTotal = ref(0)
const reportsPage = ref(1)
const reportsLoading = ref(false)
const reportStatusFilter = ref('PENDING')
const reportTypeFilter = ref('')
const reportActionLoading = reactive({})
const reportDetailVisible = ref(false)
const selectedReport = ref(null)

const TARGET_LABELS = { SONG: '歌曲', COMMENT: '评论', LYRIC: '歌词' }
const targetTypeLabel = (type) => TARGET_LABELS[type] || type || '未知'

const REPORT_STATUS_META = {
    PENDING: { label: '待处理', type: 'warning' },
    RESOLVED: { label: '已处理', type: 'success' },
    DISMISSED: { label: '已忽略', type: 'info' }
}
const reportStatusMeta = (status) => REPORT_STATUS_META[status] || { label: status || '未知', type: 'info' }

const loadReports = async (page = 1) => {
    reportsLoading.value = true
    reportsPage.value = page
    try {
        const data = await listAdminReports({
            status: reportStatusFilter.value || undefined,
            targetType: reportTypeFilter.value || undefined,
            page,
            pageSize
        })
        reports.value = data?.items ?? []
        reportsTotal.value = data?.total ?? 0
        if (reportStatusFilter.value === 'PENDING' && !reportTypeFilter.value) {
            pendingCounts.reports = reportsTotal.value
        }
    } catch (error) {
        ElMessage.error(error?.response?.data?.message || error?.message || '加载举报列表失败')
    } finally {
        reportsLoading.value = false
    }
}

const openReportDetail = (row) => {
    selectedReport.value = row
    reportDetailVisible.value = true
}

const handleDismissReport = async (row) => {
    reportActionLoading[row.id] = true
    try {
        await handleAdminReport(row.id, {
            status: 'DISMISSED',
            remark: '经核查忽略该举报',
            offlineSong: false
        })
        ElMessage.success('已忽略该举报')
        await loadReports(reportsPage.value)
        if (reportStatusFilter.value !== 'PENDING' || reportTypeFilter.value) refreshPendingBadge('reports')
    } catch (error) {
        ElMessage.error(error?.response?.data?.message || error?.message || '操作失败')
    } finally {
        reportActionLoading[row.id] = false
    }
}

const handleOfflineSongReport = async (row) => {
    try {
        await ElMessageBox.confirm(
            `确认封禁并下架违规歌曲「${row.targetSummary || `#${row.targetId}`}」？封禁后作者无法自行重新上架，须管理员解封并复审通过。`,
            '封禁并下架违规内容',
            { confirmButtonText: '确认封禁并下架', cancelButtonText: '取消', type: 'warning' }
        )
    } catch {
        return
    }
    reportActionLoading[row.id] = true
    try {
        await handleAdminReport(row.id, {
            status: 'RESOLVED',
            remark: '核实违规，已封禁并下架歌曲',
            offlineSong: true
        })
        ElMessage.success('已封禁并下架违规歌曲，完成举报处理')
        await loadReports(reportsPage.value)
        if (reportStatusFilter.value !== 'PENDING' || reportTypeFilter.value) refreshPendingBadge('reports')
    } catch (error) {
        ElMessage.error(error?.response?.data?.message || error?.message || '封禁下架失败')
    } finally {
        reportActionLoading[row.id] = false
    }
}

const handleUnbanSongFromReport = async (row) => {
    try {
        await ElMessageBox.confirm(
            `确认解除歌曲「${row.targetSummary || `#${row.targetId}`}」的封禁状态？解封后歌曲将回到“待审核、离线”，复审通过后才可公开。`,
            '解除违规封禁',
            { confirmButtonText: '确认解封', cancelButtonText: '取消', type: 'warning' }
        )
    } catch {
        return
    }
    reportActionLoading[row.id] = true
    try {
        await unbanSong(row.targetId, { remark: '管理员复核解封，退回待审核' })
        ElMessage.success('已解除封禁，歌曲已回到待审核队列')
        await Promise.all([loadReports(reportsPage.value), loadPendingSongs(1)])
    } catch (error) {
        ElMessage.error(error?.response?.data?.message || error?.message || '解封失败')
    } finally {
        reportActionLoading[row.id] = false
    }
}

const handleResolveNonSongReport = async (row) => {
    reportActionLoading[row.id] = true
    try {
        await handleAdminReport(row.id, {
            status: 'RESOLVED',
            remark: '已核查处理该举报',
            offlineSong: false
        })
        ElMessage.success('已标记为已处理')
        await loadReports(reportsPage.value)
        if (reportStatusFilter.value !== 'PENDING' || reportTypeFilter.value) refreshPendingBadge('reports')
    } catch (error) {
        ElMessage.error(error?.response?.data?.message || error?.message || '操作失败')
    } finally {
        reportActionLoading[row.id] = false
    }
}

// ================= 4. 异常歌词复核 =================
const lyricQueue = ref([])
const lyricTotal = ref(0)
const lyricPage = ref(1)
const lyricLoading = ref(false)
const expandedLyricKeys = ref([])
const lyricDrafts = reactive({})
const lyricActionLoading = reactive({})

const ensureLyricDraft = (row) => {
    if (!lyricDrafts[row.songId]) {
        lyricDrafts[row.songId] = {
            jobId: row.jobId,
            baseRevision: row.baseRevision,
            lrcContent: row.lrcContent || '',
            lyricOffset: Number(row.lyricOffset ?? 0)
        }
    }
    return lyricDrafts[row.songId]
}

const resetLyricDraft = (row) => {
    lyricDrafts[row.songId] = {
        jobId: row.jobId,
        baseRevision: row.baseRevision,
        lrcContent: row.lrcContent || '',
        lyricOffset: Number(row.lyricOffset ?? 0)
    }
}

const isLyricExpanded = (songId) => expandedLyricKeys.value.includes(songId)

const handleLyricExpandChange = (row, expandedRows) => {
    ensureLyricDraft(row)
    expandedLyricKeys.value = expandedRows.map((item) => item.songId)
}

const toggleLyricExpand = (row) => {
    ensureLyricDraft(row)
    if (isLyricExpanded(row.songId)) {
        expandedLyricKeys.value = expandedLyricKeys.value.filter((k) => k !== row.songId)
    } else {
        expandedLyricKeys.value = [...expandedLyricKeys.value, row.songId]
    }
}

const lyricPreview = (lrc) => {
    if (!lrc || !lrc.trim()) return '暂无生成的歌词草稿'
    return lrc
        .split(/\r?\n/)
        .map((line) => line.trim())
        .filter(Boolean)
        .slice(0, 2)
        .join(' / ')
}

const loadLyricQueue = async (page = 1) => {
    lyricLoading.value = true
    lyricPage.value = page
    try {
        const data = await listLyricReviewQueue({ page, pageSize })
        const items = data?.items ?? []
        lyricQueue.value = items
        lyricTotal.value = data?.total ?? 0
        pendingCounts.lyrics = lyricTotal.value
        for (const item of items) {
            if (!lyricDrafts[item.songId]) {
                lyricDrafts[item.songId] = {
                    jobId: item.jobId,
                    baseRevision: item.baseRevision,
                    lrcContent: item.lrcContent || '',
                    lyricOffset: Number(item.lyricOffset ?? 0)
                }
            }
        }
    } catch (error) {
        ElMessage.error(error?.response?.data?.message || error?.message || '加载歌词复核队列失败')
    } finally {
        lyricLoading.value = false
    }
}

const handleApproveLyric = async (row) => {
    const draft = ensureLyricDraft(row)
    const content = (draft.lrcContent || '').trim()
    if (!content) {
        if (!isLyricExpanded(row.songId)) toggleLyricExpand(row)
        ElMessage.warning('请先填写有效的 LRC 歌词内容')
        return
    }
    lyricActionLoading[row.songId] = true
    try {
        await approveLyricReview(row.songId, {
            jobId: draft.jobId,
            baseRevision: draft.baseRevision,
            lrcContent: content,
            lyricOffset: Number(draft.lyricOffset ?? 0)
        })
        ElMessage.success(`《${row.songName || `#${row.songId}`}》歌词已审核发布`)
        expandedLyricKeys.value = expandedLyricKeys.value.filter((k) => k !== row.songId)
        delete lyricDrafts[row.songId]
        await loadLyricQueue(lyricPage.value)
    } catch (error) {
        if (!isLyricExpanded(row.songId)) toggleLyricExpand(row)
        ElMessage.error(error?.response?.data?.message || error?.message || '发布失败')
    } finally {
        lyricActionLoading[row.songId] = false
    }
}

// ================= 角标与通用工具 =================
const refreshPendingBadge = async (kind) => {
    try {
        if (kind === 'songs') {
            const d = await listPendingSongs({ page: 1, pageSize: 1 })
            pendingCounts.songs = d?.total ?? 0
        } else if (kind === 'creators') {
            const d = await listCreatorApplications({ status: 'PENDING', page: 1, pageSize: 1 })
            pendingCounts.creators = d?.total ?? 0
        } else if (kind === 'reports') {
            const d = await listAdminReports({ status: 'PENDING', page: 1, pageSize: 1 })
            pendingCounts.reports = d?.total ?? 0
        } else if (kind === 'lyrics') {
            const d = await listLyricReviewQueue({ page: 1, pageSize: 1 })
            pendingCounts.lyrics = d?.total ?? 0
        }
    } catch {
        /* 角标统计失败不影响主列表 */
    }
}

const refreshActiveAndCounts = async () => {
    refreshingAll.value = true
    try {
        const loaders = [
            activeTab.value === 'songs' ? loadPendingSongs(pendingPage.value) : refreshPendingBadge('songs'),
            activeTab.value === 'creators'
                ? loadCreatorApplications(creatorPage.value)
                : refreshPendingBadge('creators'),
            activeTab.value === 'reports' ? loadReports(reportsPage.value) : refreshPendingBadge('reports'),
            activeTab.value === 'lyrics' ? loadLyricQueue(lyricPage.value) : refreshPendingBadge('lyrics')
        ]
        await Promise.allSettled(loaders)
    } finally {
        refreshingAll.value = false
    }
}

watch(activeTab, (tab) => {
    stopAudition()
    if (tab === 'creators' && creatorApps.value.length === 0) loadCreatorApplications(1)
    if (tab === 'reports' && reports.value.length === 0) loadReports(1)
    if (tab === 'lyrics' && lyricQueue.value.length === 0) loadLyricQueue(1)
})

async function openReviewQueue() {
    activeTab.value = 'lyrics'
    await loadLyricQueue(1)
}

async function openReportSong() {
    const songId = selectedReport.value?.targetId
    if (!songId) return
    reportDetailVisible.value = false
    activeTab.value = 'moderation'
    await nextTick()
    moderationPanel.value?.open(songId)
}

const isSafeHttpUrl = (url) => typeof url === 'string' && /^https?:\/\//i.test(url.trim())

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
    refreshActiveAndCounts()
})

onBeforeUnmount(() => {
    stopAudition()
})
</script>

<style scoped>
.admin-dashboard {
    padding: 28px 32px 48px;
    box-sizing: border-box;
}
.dashboard-inner {
    max-width: 1180px;
    margin: 0 auto;
    display: flex;
    flex-direction: column;
    gap: 18px;
}
.page-header {
    display: flex;
    align-items: flex-start;
    justify-content: space-between;
    gap: 16px;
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
.dashboard-tabs :deep(.el-tabs__item.is-active) {
    color: #e94860;
}
.dashboard-tabs :deep(.el-tabs__active-bar) {
    background-color: #e94860;
}
.dashboard-tabs :deep(.el-tabs__item:hover) {
    color: #e94860;
}
.tab-label {
    display: inline-flex;
    align-items: center;
    gap: 6px;
}
.tab-badge :deep(.el-badge__content) {
    background-color: #e94860;
    transform: translateY(-1px);
}
.panel-card {
    border-radius: 14px;
    border: 1px solid #ebeff4;
    background: #fff;
}
.audition-bar {
    display: flex;
    align-items: center;
    gap: 16px;
    padding: 12px 16px;
    margin-bottom: 14px;
    border-radius: 10px;
    background: #fdf2f4;
    border: 1px solid #f7d5dc;
    flex-wrap: wrap;
}
.audition-info {
    display: flex;
    align-items: center;
    gap: 8px;
    min-width: 180px;
}
.audition-icon {
    color: #e94860;
    font-size: 18px;
}
.audition-title {
    font-weight: 600;
    color: #263344;
    font-size: 14px;
}
.audition-artist {
    font-size: 12px;
    color: #707f93;
}
.audition-player {
    flex: 1;
    min-width: 220px;
    height: 36px;
}
.toolbar {
    display: flex;
    align-items: center;
    justify-content: space-between;
    flex-wrap: wrap;
    gap: 12px;
    margin-bottom: 14px;
}
.filter-group {
    display: flex;
    align-items: center;
    flex-wrap: wrap;
    gap: 10px;
}
.toolbar-summary {
    font-size: 13px;
    color: #6b798c;
}
.media-cell {
    display: flex;
    align-items: center;
    gap: 10px;
    min-width: 0;
}
.song-thumb {
    width: 42px;
    height: 42px;
    border-radius: 8px;
    object-fit: cover;
    background: #f0f2f5;
    flex-shrink: 0;
}
.cell-meta {
    min-width: 0;
}
.cell-title {
    font-size: 14px;
    font-weight: 600;
    color: #2b384a;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
}
.cell-text {
    font-size: 13px;
    color: #2b384a;
}
.cell-sub {
    margin-top: 2px;
    font-size: 12px;
    color: #8492a6;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
}
.ext-link {
    color: #e94860;
    text-decoration: none;
    font-size: 13px;
}
.ext-link:hover {
    text-decoration: underline;
}
.target-cell {
    display: flex;
    align-items: center;
    gap: 6px;
    flex-wrap: wrap;
}
.target-summary {
    color: #2b384a;
    font-size: 13px;
    max-width: 180px;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
}
.reason-cell {
    display: flex;
    align-items: center;
    gap: 8px;
}
.reason-text {
    font-size: 13px;
    color: #465568;
    max-width: 150px;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
}
.attempts-text {
    margin-left: 6px;
    font-size: 12px;
    color: #8492a6;
}
.lyric-snippet {
    font-size: 12px;
    color: #5c6b7e;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
}
.lyric-expand-panel {
    padding: 16px 20px;
    background: #f8fafc;
    border-radius: 10px;
    display: flex;
    flex-direction: column;
    gap: 14px;
}
.lyric-audio-row {
    display: flex;
    align-items: center;
    gap: 12px;
    flex-wrap: wrap;
}
.expand-label {
    font-size: 12px;
    font-weight: 600;
    color: #526174;
    margin-bottom: 6px;
}
.lyric-audio-row .expand-label,
.offset-control .expand-label {
    margin-bottom: 0;
}
.lyric-editor-grid {
    display: grid;
    grid-template-columns: 1fr;
    gap: 16px;
}
.lyric-editor-grid.has-ref {
    grid-template-columns: 1fr 1.3fr;
}
.lyric-expand-footer {
    display: flex;
    align-items: center;
    justify-content: space-between;
    flex-wrap: wrap;
    gap: 12px;
}
.offset-control {
    display: flex;
    align-items: center;
    gap: 10px;
}
.expand-actions {
    display: flex;
    align-items: center;
    gap: 10px;
}
.brand-btn {
    --el-button-bg-color: #e94860;
    --el-button-border-color: #e94860;
    --el-button-hover-bg-color: #f06075;
    --el-button-hover-border-color: #f06075;
}
.remark-ellipsis {
    display: inline-block;
    max-width: 140px;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
}
.muted {
    font-size: 12px;
    color: #909cb0;
}
.dialog-hint {
    margin: 0 0 14px;
    font-size: 13px;
    color: #5c6b7e;
    line-height: 1.5;
}
.multiline-text {
    white-space: pre-wrap;
    line-height: 1.6;
}
.pagination-wrap {
    display: flex;
    justify-content: flex-end;
    margin-top: 16px;
}
@media (max-width: 900px) {
    .admin-dashboard {
        padding: 18px 14px 36px;
    }
    .lyric-editor-grid.has-ref {
        grid-template-columns: 1fr;
    }
}
</style>
