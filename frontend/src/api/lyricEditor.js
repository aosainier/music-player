import request from './request'
import { unwrapResponse } from './response'

const editorPath = (songId) => `/creator/songs/${encodeURIComponent(songId)}/lyric-editor`

export function submitLyricCorrection(payload, session) {
    return request.post('/lyric-corrections', payload, { _authSession: session }).then(unwrapResponse)
}

export function getLyricEditor(songId) {
    return request.get(editorPath(songId)).then(unwrapResponse)
}

export function saveLyricEditor(songId, payload) {
    return request.put(editorPath(songId), payload).then(unwrapResponse)
}

export function listLyricEditorRecords(songId, kind, page) {
    return request
        .get(`${editorPath(songId)}/${kind}`, { params: { page, pageSize: 20 } })
        .then(unwrapResponse)
}

export function reviewLyricCorrection(songId, id, payload) {
    return request.post(`${editorPath(songId)}/corrections/${id}/review`, payload).then(unwrapResponse)
}

export function rollbackLyricVersion(songId, id, revision) {
    return request.post(`${editorPath(songId)}/versions/${id}/rollback`, { revision }).then(unwrapResponse)
}

export function fetchLyricEditorAudio(songId, signal) {
    return request.get(`${editorPath(songId)}/audio`, { responseType: 'blob', signal })
}
