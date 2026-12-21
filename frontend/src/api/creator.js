import axios from 'axios'
import request from './request'
import { unwrapResponse } from './response'

export function applyCreator(payload) {
    return request.post('/creator/apply', payload).then(unwrapResponse)
}

export function getCreatorApplicationStatus() {
    return request.get('/creator/apply/status').then(unwrapResponse)
}

export function uploadCoverImage(file) {
    const formData = new FormData()
    formData.append('file', file)
    formData.append('category', 'cover')
    return request.post('/file/upload', formData, { timeout: 60000 }).then(unwrapResponse)
}

export function presignAudioUpload({ fileName, fileSize, contentType }) {
    return request
        .post('/file/presign-audio', { fileName, fileSize, contentType })
        .then(unwrapResponse)
}

/**
 * 使用原生 axios PUT 直传 MinIO 预签名 URL，避免拦截器注入 Authorization 请求头破坏 SigV4 签名。
 */
export function putAudioToPresignedUrl(uploadUrl, file, contentType, onProgress) {
    return axios.put(uploadUrl, file, {
        headers: {
            'Content-Type': contentType || file.type || 'application/octet-stream'
        },
        timeout: 0,
        onUploadProgress(event) {
            if (typeof onProgress === 'function' && event.total > 0) {
                const percent = Math.min(100, Math.max(0, Math.round((event.loaded * 100) / event.total)))
                onProgress(percent)
            }
        }
    })
}

export function createCreatorSong(payload) {
    return request.post('/creator/songs', payload).then(unwrapResponse)
}

export function verifyAudioUpload(objectKey) {
    return request.post('/file/verify-audio', { objectKey }).then(unwrapResponse)
}

export function listCreatorSongs({ page = 1, pageSize = 10 } = {}) {
    return request.get('/creator/songs', { params: { page, pageSize } }).then(unwrapResponse)
}

export function updateCreatorSongStatus(songId, publishStatus) {
    return request
        .put(`/creator/songs/${songId}/status`, { publishStatus })
        .then(unwrapResponse)
}

export function resubmitCreatorSong(songId, payload) {
    return request
        .put(`/creator/songs/${songId}/resubmit`, payload)
        .then(unwrapResponse)
}

export function getCreatorStatsOverview() {
    return request.get('/creator/stats/overview').then(unwrapResponse)
}

export function getCreatorSongTrend(songId, days = 7) {
    return request
        .get(`/creator/stats/song/${songId}/trend`, { params: { days } })
        .then(unwrapResponse)
}
