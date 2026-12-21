import request from './request'
import { unwrapResponse } from './response'

export function listPendingSongs({ page = 1, pageSize = 10 } = {}) {
    return request.get('/admin/songs/pending', { params: { page, pageSize } }).then(unwrapResponse)
}

export function auditPendingSong(id, { approved, remark }) {
    return request.post(`/admin/songs/${id}/audit`, { approved, remark }).then(unwrapResponse)
}

export function banSong(id, { reason }) {
    return request.post(`/admin/songs/${id}/ban`, { reason }).then(unwrapResponse)
}

export function unbanSong(id, { remark } = {}) {
    return request.post(`/admin/songs/${id}/unban`, { remark }).then(unwrapResponse)
}

export function listBannedSongs({ page = 1, pageSize = 10 } = {}) {
    return request.get('/admin/songs/banned', { params: { page, pageSize } }).then(unwrapResponse)
}

export function listSongAuditLogs(id, limit = 50) {
    return request.get(`/admin/songs/${id}/audit-logs`, { params: { limit } }).then(unwrapResponse)
}

export function getSongModeration(id) {
    return request.get(`/admin/songs/${id}/moderation`).then(unwrapResponse)
}

export function listCreatorApplications({ status, page = 1, pageSize = 10 } = {}) {
    const params = { page, pageSize }
    if (status) params.status = status
    return request.get('/admin/creator/applications', { params }).then(unwrapResponse)
}

export function reviewCreatorApplication({ applicationId, status, reviewRemark }) {
    return request
        .post('/admin/creator/review', { applicationId, status, reviewRemark })
        .then(unwrapResponse)
}

export function listAdminReports({ status, targetType, page = 1, pageSize = 10 } = {}) {
    const params = { page, pageSize }
    if (status) params.status = status
    if (targetType) params.targetType = targetType
    return request.get('/admin/reports', { params }).then(unwrapResponse)
}

export function handleAdminReport(id, { status, remark, offlineSong }) {
    return request
        .post(`/admin/reports/${id}/handle`, { status, remark, offlineSong })
        .then(unwrapResponse)
}

export function listLyricReviewQueue({ page = 1, pageSize = 10 } = {}) {
    return request
        .get('/admin/lyrics/review-queue', { params: { page, pageSize } })
        .then(unwrapResponse)
}

export function approveLyricReview(songId, payload) {
    return request.post(`/admin/lyrics/${songId}/approve`, payload || {}).then(unwrapResponse)
}

export function listFailedLyricJobs({ page = 1, pageSize = 10 } = {}) {
    return request.get('/admin/lyrics/failed-queue', { params: { page, pageSize } }).then(unwrapResponse)
}

export function restartFailedLyricJob(jobId, manual = false) {
    return request.post(`/admin/lyrics/failed/${jobId}/${manual ? 'manual' : 'retry'}`).then(unwrapResponse)
}

export function getRankRebuildStatus(date) {
    return request.get('/admin/rank/rebuild', { params: { date: date || undefined } }).then(unwrapResponse)
}

export function rebuildRank(date) {
    return request.post('/admin/rank/rebuild', null, { params: { date } }).then(unwrapResponse)
}
