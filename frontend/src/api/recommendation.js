import request from './request'
import { unwrapResponse } from './response'

export function getDailyRecommendations({ limit = 6, signal } = {}) {
    return request.get('/recommendations/daily', { params: { limit }, signal }).then(unwrapResponse)
}

export function getSimilarSongs(songId, { limit = 6, signal } = {}) {
    return request
        .get(`/recommendations/similar/${songId}`, { params: { strategy: 'hybrid', limit }, signal })
        .then(unwrapResponse)
}
