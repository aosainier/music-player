import axios from 'axios'
import request from './request'
import { flushBeforeAccountChange } from '../utils/playReport'
import { cacheUserProfile, clearUserProfile, restoreUserProfile } from '../utils/userProfile'
import {
    currentSession,
    refreshSession,
    sameAuthContext,
    sameSession,
    sessionIdentity,
    tokenClaims,
    validRotation,
    withSessionLock
} from './sessionRefresh'

export { tokenClaims }
export function cachedAccounts() {
    try {
        const list = JSON.parse(localStorage.getItem('loginAccounts') || '[]')
        return Array.isArray(list) ? list : []
    } catch {
        return []
    }
}
function syncCachedAuth(data, userId) {
    const id = userId ?? data.userId ?? tokenClaims(data.accessToken).userId
    const list = cachedAccounts()
    const account = list.find((item) => String(item.userId) === String(id))
    if (account) {
        account.token = data.accessToken
        account.refreshToken = data.refreshToken || ''
        account.tokenExpireAt = Number(tokenClaims(data.accessToken).exp || 0) * 1000
        localStorage.setItem('loginAccounts', JSON.stringify(list))
    }
}
export function saveAuth(data) {
    if (!data?.accessToken) return
    const previousUserId = localStorage.getItem('current_user_id')
    const claims = tokenClaims(data.accessToken)
    localStorage.setItem('token', data.accessToken)
    localStorage.setItem('token_expire_at', String(Number(claims.exp || 0) * 1000))
    if (data.refreshToken) localStorage.setItem('refresh_token', data.refreshToken)
    else localStorage.removeItem('refresh_token')
    const id = data.userId ?? claims.userId
    if (id != null) localStorage.setItem('current_user_id', String(id))
    else localStorage.removeItem('current_user_id')
    if (String(id) !== String(previousUserId)) restoreUserProfile()
    if (data.role) {
        cacheUserProfile({
            id,
            username: data.username,
            nickname: data.nickname,
            avatar: data.avatar,
            role: data.role
        })
    }
    syncCachedAuth(data, id)
}
export function clearAuth() {
    for (const key of ['token', 'refresh_token', 'token_expire_at', 'current_user_id'])
        localStorage.removeItem(key)
    clearUserProfile()
}

function clearCachedSession(session) {
    const accounts = cachedAccounts()
    if (!accounts.some((account) => sameSession(session, sessionIdentity(account.token)))) return
    localStorage.setItem(
        'loginAccounts',
        JSON.stringify(
            accounts.map((account) =>
                sameSession(session, sessionIdentity(account.token))
                    ? { ...account, token: '', refreshToken: '', tokenExpireAt: 0 }
                    : account
            )
        )
    )
}

export function invalidateSession(session) {
    const current = currentSession()
    if (!sameSession(session, current) || session.refreshToken !== current.refreshToken) return false
    clearCachedSession(session)
    clearAuth()
    return true
}

/** 使用原生 axios，避免刷新请求再次进入认证拦截器。调用方持有会话锁。 */
function refreshAccessToken(refreshToken) {
    return axios.post('/api/auth/refresh', { refreshToken }, { timeout: 10000 }).then((res) => {
        if (!res.data?.success) throw new Error(res.data?.message || 'refresh failed')
        return res.data.data
    })
}

export function refreshCurrentSession(expected, rejectedAccess) {
    return refreshSession({
        expected,
        rejectedAccess,
        read: currentSession,
        send: refreshAccessToken,
        save: saveAuth,
        invalidate: invalidateSession
    })
}

export async function switchAccountSession(userId) {
    const expected = currentSession()
    await flushBeforeAccountChange()
    const targetAccount = () => cachedAccounts().find((account) => String(account.userId) === String(userId))
    return withSessionLock(async () => {
        if (!sameAuthContext(expected, currentSession())) throw new Error('登录状态已变化，请重新选择账号')
        const target = targetAccount()
        const identity = sessionIdentity(target?.token)
        if (!target?.refreshToken || identity?.userId !== String(userId))
            throw new Error('该账号缺少刷新凭证，请重新登录')

        let credentials
        try {
            credentials = await refreshAccessToken(target.refreshToken)
        } catch (error) {
            if (error.response?.status === 401 && targetAccount()?.refreshToken === target.refreshToken)
                clearCachedSession(identity)
            throw error
        }
        if (!validRotation(identity, credentials))
            throw new Error('账号身份校验失败，请重新登录')
        if (targetAccount()?.refreshToken !== target.refreshToken)
            throw new Error('目标账号登录状态已变化，请重新选择账号')

        // 服务器已经推进目标代际，先将新凭据写入对应账号，再验证是否可以激活。
        syncCachedAuth(credentials, userId)
        const response = await axios.get('/api/user/info', {
            headers: { Authorization: `Bearer ${credentials.accessToken}` },
            timeout: 10000
        })
        if (!response.data?.success || String(response.data.data?.id) !== String(userId))
            throw new Error('账号身份校验失败，请重新登录')
        if (!sameAuthContext(expected, currentSession()) ||
            targetAccount()?.refreshToken !== credentials.refreshToken)
            throw new Error('登录状态已变化，请重新选择账号')
        saveAuth({ ...credentials, userId })
    })
}

export function login(data) {
    return request.post('/user/login', data).then((res) => res.data)
}

/** 获取图形验证码（发短信码前置人机校验） */
export function getCaptcha(previousCaptchaId) {
    return request.get('/captcha', { params: { previousCaptchaId } }).then((res) => res.data)
}

export function sendCode(phone, captchaId, captchaCode) {
    return request
        .post('/user/send-code', { phone, captchaId, captchaCode })
        .then((res) => res.data)
}

export function phoneLogin(data) {
    return request.post('/user/phone-login', data).then((res) => res.data)
}

export function register(data) {
    return request.post('/user/register', data).then((res) => res.data)
}

export function getUserInfo() {
    return request.get('/user/info').then((res) => {
        if (res.data?.success) cacheUserProfile(res.data.data)
        return res.data
    })
}

export function updateProfile(data) {
    return request.put('/user/profile', data).then((res) => res.data)
}

export function uploadAvatar(file) {
    const formData = new FormData()
    formData.append('file', file)

    return request.post('/user/avatar', formData).then((res) => {
        if (res.data?.success) cacheUserProfile({ avatar: res.data.data })
        return res.data
    })
}

export async function logout() {
    const expected = currentSession()
    await flushBeforeAccountChange()
    return withSessionLock(async () => {
        const current = currentSession()
        if (!sameSession(expected, current)) return
        try {
            const identity = { userId: current.userId, family: current.family }
            return (await request.post('/user/logout', undefined, { _authSession: identity })).data
        } finally {
            invalidateSession(current)
        }
    })
}
export function requestEmailBind(data) {
    return request.post('/user/email-bind/request', data).then((res) => res.data)
}

export function confirmEmailBind(data) {
    return request.post('/user/email-bind/confirm', data).then((res) => res.data)
}
/** 登录成功后更新账号列表，保留最近使用的三个账号。 */
export function saveLoginAccount(data) {
    if (!data?.accessToken || data.userId == null) return
    const account = {
        userId: data.userId,
        username: data.username,
        nickname: data.nickname,
        avatar: data.avatar || '',
        token: data.accessToken,
        refreshToken: data.refreshToken || '',
        tokenExpireAt: Number(tokenClaims(data.accessToken).exp || 0) * 1000
    }
    const accounts = cachedAccounts().filter((item) => String(item.userId) !== String(data.userId))
    accounts.push(account)
    localStorage.setItem('loginAccounts', JSON.stringify(accounts.slice(-3)))
}

export function changePassword(data) {
    return request.post('/user/change-password', data).then((res) => res.data)
}

export async function sendPhoneBindCode(data) {
    return (await request.post('/user/phone-bind/send-code', data)).data
}

export async function confirmPhoneBind(data) {
    return (await request.post('/user/phone-bind/confirm', data)).data
}
