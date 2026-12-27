import request from './request'
import { unwrapResponse } from './response'
import { currentSession, sameAuthContext } from './sessionRefresh'

/** cover 为空时指向后端封面接口（自动提取 mp3 内嵌图，提取失败 404 由 <img @error> 兜底默认图） */
const withCover = (s) => (s ? { ...s, cover: s.cover || `/api/songs/${s.id}/cover` } : s)

/** 全部歌曲（曲库小，后端不分页） */
export function getSongs() {
    return request.get('/songs').then((res) => (unwrapResponse(res) ?? []).map(withCover))
}

/** 单曲详情 */
export function getSongById(id, { signal } = {}) {
    return request.get(`/songs/${id}`, { signal }).then((res) => withCover(unwrapResponse(res) ?? null))
}

/** 获取歌曲可播放地址（支持私有 MinIO 临时预签名 URL 与本地静态路径） */
export function getSongPlayUrl(id, { signal } = {}) {
    return request.get(`/songs/${id}/play-url`, { signal }).then(unwrapResponse)
}

/** 播放上报（fire-and-forget，失败不打扰用户） */
export function reportPlay(report, expectedSession = currentSession()) {
    if (!sameAuthContext(expectedSession, currentSession())) return
    return request
        .post('/play/report', report, {
            _authSession: expectedSession,
            _anonymous: expectedSession === null,
            adapter: 'fetch',
            fetchOptions: { keepalive: true }
        })
        .catch(() => {})
}

/** 登录用户的累计收听时长独立于榜单计数，沿用同一播放事件 ID。 */
export function reportPlayProgress(report, expectedSession) {
    if (!expectedSession || !sameAuthContext(expectedSession, currentSession())) return
    return request
        .post('/play/progress', report, {
            _authSession: expectedSession,
            adapter: 'fetch',
            fetchOptions: { keepalive: true }
        })
        .catch(() => {})
}

/** 播放次数排行榜前 20 */
export function getRanking() {
    return request.get('/songs/ranking').then((res) => (unwrapResponse(res) ?? []).map(withCover))
}

export function getRankList(type, { limit = 20, signal } = {}) {
    return request
        .get('/rank/list', { params: { type, limit }, signal })
        .then((res) => (unwrapResponse(res) ?? []).map(withCover))
}

/** 歌曲喜欢状态与总数（未登录 liked 恒为 false） */
export function getSongLike(id) {
    return request.get(`/songs/${id}/like`).then(unwrapResponse)
}

/** 喜欢/取消喜欢（需登录），返回最新状态与总数 */
export function setSongLike(id, liked) {
    return request.put(`/songs/${id}/like`, { liked }).then(unwrapResponse)
}

/** 我喜欢的歌曲列表（按喜欢时间倒序，未登录为空） */
export function getLikedSongs() {
    return request.get('/songs/likes').then((res) => (unwrapResponse(res) ?? []).map(withCover))
}

/** 评论总数（迷你条徽标，与歌词页同源） */
export function getCommentCount(id) {
    return request.get(`/songs/${id}/comments`).then((res) => res.data?.data?.total ?? 0)
}

export function searchSongs(keyword) {
    return request
        .get('/songs/search', { params: { keyword } })
        .then((res) => (unwrapResponse(res) ?? []).map(withCover))
}
