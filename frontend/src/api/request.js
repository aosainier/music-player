import axios from 'axios'
import router from '../router'
import { invalidateSession, refreshCurrentSession, saveAuth, saveLoginAccount } from './user'
import { currentSession, refreshDue, sameSession, withSessionLock } from './sessionRefresh'

const request = axios.create({
    baseURL: '/api',
    timeout: 10000
})

const anonymousAuthPaths = [
    '/user/login',
    '/user/register',
    '/user/phone-login',
    '/user/send-code',
    '/captcha',
    '/auth/refresh'
]

function isAuthApi(url = '') {
    const path = url.split('?')[0]
    return anonymousAuthPaths.includes(path) || path === '/user/logout' || path.startsWith('/password-reset/')
}

// 只有公共读取可降级为匿名请求。
function isPublicRead(config) {
    const path = (config.url || '').split('?')[0]
    return (
        (config.method || 'get').toLowerCase() === 'get' &&
        (path === '/rank/list' ||
            path === '/recommendations/daily' ||
            /^\/recommendations\/similar\/\d+$/.test(path) ||
            /^\/(songs|playlists|captcha)(?:\/|$)/.test(path))
    )
}

function goLogin() {
    if (!currentSession() && router.currentRoute.value.path !== '/login') router.push('/login')
}

async function renew(expected, rejectedAccess) {
    try {
        if (!(await refreshCurrentSession(expected, rejectedAccess)))
            throw new Error('登录状态已变化，请重试')
    } catch (error) {
        if (error.sessionInvalid) goLogin()
        throw error
    }
}

request.interceptors.request.use(async (config) => {
    const start = currentSession()
    const expected = config._authSession ?? start
    config._authSession = expected && {
        userId: expected.userId,
        family: expected.family,
        accessToken: expected.accessToken
    }
    const publicRead = isPublicRead(config)
    const path = (config.url || '').split('?')[0]
    if (anonymousAuthPaths.includes(path) || path.startsWith('/password-reset/'))
        config._anonymous = true

    if (!config._anonymous && !publicRead && !isAuthApi(config.url) &&
        sameSession(expected, start) && refreshDue(start)) {
        await renew(expected)
    }

    const current = currentSession()
    if (!config._anonymous && expected && !sameSession(expected, current))
        throw new Error('登录状态已变化，请重试')
    if (publicRead && (!current || current.expiresAt <= Date.now())) config._anonymous = true

    if (expected && current && !config._anonymous) {
        config.headers.Authorization = `Bearer ${current.accessToken}`
        config._sentAccess = current.accessToken
    } else {
        delete config.headers.Authorization
        delete config._sentAccess
    }
    return config
})

request.interceptors.response.use(
    async (response) => {
        const { config } = response
        const path = (config.url || '').split('?')[0]
        const data = response.data?.data
        if ((path === '/user/login' || path === '/user/phone-login') && response.data?.success && data?.accessToken) {
            await withSessionLock(() => {
                saveAuth(data)
                saveLoginAccount(data)
            })
        }
        if (config._sentAccess && !sameSession(config._authSession, currentSession()))
            throw new Error('登录状态已变化，请重试')
        return response
    },
    async (error) => {
        const original = error.config
        if (error.response?.status !== 401 || !original) throw error

        if (isPublicRead(original) && !original._anonymous) {
            original._anonymous = true
            return request(original)
        }
        if (isPublicRead(original) || isAuthApi(original.url)) throw error

        const current = currentSession()
        if (!sameSession(original._authSession, current)) {
            if (!original._authSession) goLogin()
            throw error
        }

        if (!original._retried && current.refreshToken) {
            original._retried = true
            await renew(original._authSession, original._sentAccess)
            return request(original)
        }

        await withSessionLock(() => {
            const live = currentSession()
            if (sameSession(original._authSession, live) && original._sentAccess === live.accessToken) {
                invalidateSession(live)
                goLogin()
            }
        })
        throw error
    }
)

export default request
