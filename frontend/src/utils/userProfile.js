import { ref } from 'vue'
import { withSessionLock } from '../api/sessionRefresh'
function key() {
    const id = localStorage.getItem('current_user_id')
    return id ? `user-profile:${id}` : null
}
function read() {
    try {
        const k = key()
        return k ? JSON.parse(localStorage.getItem(k) || 'null') : null
    } catch {
        return null
    }
}
export const currentProfile = ref(read())
export function cacheUserProfile(profile) {
    const owner = localStorage.getItem('current_user_id')
    if (!owner || !profile) return
    const next = { ...(read() || {}), ...profile }
    currentProfile.value = next
    try {
        localStorage.setItem(`user-profile:${owner}`, JSON.stringify(next))
    } catch {
        /* 本地存储不可用不影响当前页显示。 */
    }
    withSessionLock(() => {
        const accounts = JSON.parse(localStorage.getItem('loginAccounts') || '[]')
        if (Array.isArray(accounts))
            localStorage.setItem(
                'loginAccounts',
                JSON.stringify(
                    accounts.map((account) =>
                        String(account.userId) === owner
                            ? {
                                  ...account,
                                  avatar: next.avatar || '',
                                  nickname: next.nickname ?? account.nickname
                              }
                            : account
                    )
                )
            )
    }).catch(() => {
        /* 本地存储不可用不影响当前页显示。 */
    })
}

export function restoreUserProfile() {
    currentProfile.value = read()
}

export function clearUserProfile() {
    currentProfile.value = null
}
