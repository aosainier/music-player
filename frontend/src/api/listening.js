import request from './request'
import { unwrapResponse } from './response'

export function getAnnualReport(year, { signal } = {}) {
    return request.get('/user/annual-report', { params: { year }, signal }).then(unwrapResponse)
}

export function rebuildAnnualReport(year, { signal } = {}) {
    return request.post('/user/annual-report/rebuild', null, { params: { year }, signal }).then(unwrapResponse)
}

export function getListeningReport({ signal } = {}) {
    return request.get('/user/listening-report', { signal }).then(unwrapResponse)
}

export function getPlayHistory({ page = 1, pageSize = 20, deduplicate = false, signal } = {}) {
    return request
        .get('/user/play-history', { params: { page, pageSize, deduplicate }, signal })
        .then(unwrapResponse)
}
