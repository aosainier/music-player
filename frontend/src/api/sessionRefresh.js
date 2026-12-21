const refreshLock = 'music-player-session'
let pending = Promise.resolve()

export function tokenClaims(token) {
    try {
        const payload = token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')
        return JSON.parse(atob(payload))
    } catch {
        return {}
    }
}

export function sessionIdentity(accessToken) {
    const { userId, family } = tokenClaims(accessToken)
    return userId != null && family ? { userId: String(userId), family } : null
}

export function sameSession(first, second) {
    return Boolean(first && second && first.userId === second.userId && first.family === second.family)
}

export function sameAuthContext(first, second) {
    return (first === null && second === null) || sameSession(first, second)
}

export function validRotation(session, credentials) {
    return (
        sameSession(session, sessionIdentity(credentials?.accessToken)) &&
        sameSession(session, sessionIdentity(credentials?.refreshToken))
    )
}

export function currentSession() {
    const accessToken = localStorage.getItem('token')
    const identity = sessionIdentity(accessToken)
    if (!identity || identity.userId !== localStorage.getItem('current_user_id')) return null
    return {
        ...identity,
        accessToken,
        refreshToken: localStorage.getItem('refresh_token'),
        expiresAt: Number(localStorage.getItem('token_expire_at') || 0)
    }
}

export function withSessionLock(operation) {
    const locks = globalThis.navigator?.locks
    if (locks) return locks.request(refreshLock, operation)

    // 无 Web Locks 时维持单个页面的顺序，跨标签仍由服务端宽限处理。
    const result = pending.then(operation)
    pending = result.catch(() => {})
    return result
}

export function refreshDue(session, now = Date.now()) {
    return Boolean(session?.refreshToken && session.expiresAt - now < 5 * 60 * 1000)
}

/**
 * 为发起请求的会话获取可用凭据。等待锁期间若其他标签页已刷新，可直接复用新凭据。
 * 返回 true 表示同一会话可以继续发请求，false 表示无法为原请求取得可用凭据。
 * 刷新请求失败且无可复用凭据时，Promise 会拒绝。
 */
export function refreshSession({ expected, rejectedAccess, read, send, save, invalidate }) {
    return withSessionLock(async () => {
        // 等待期间，另一个标签可能已轮换或切换账号。只发送此刻读取的凭据。
        const source = read()
        if (!sameSession(expected, source)) return false
        const usable = source.expiresAt > Date.now()
        const mustRefresh = rejectedAccess
            ? source.accessToken === rejectedAccess
            : source.accessToken === expected.accessToken && refreshDue(source)
        if (usable && !mustRefresh) return true
        if (!source.refreshToken) return false

        let credentials
        try {
            credentials = await send(source.refreshToken)
        } catch (error) {
            const current = read()
            if (sameSession(source, current) && current.refreshToken === source.refreshToken) {
                if (error.response?.status === 401) {
                    invalidate(current)
                    error.sessionInvalid = true
                }
            } else if (sameSession(source, current) && current.expiresAt > Date.now()) {
                return true
            }
            throw error
        }
        const current = read()
        if (!sameSession(source, current)) return false
        if (current.refreshToken !== source.refreshToken) {
            return current.expiresAt > Date.now() && current.accessToken !== rejectedAccess
        }
        if (!validRotation(source, credentials)) {
            throw new Error('刷新响应的会话与请求不一致')
        }
        save(credentials)
        return true
    })
}
