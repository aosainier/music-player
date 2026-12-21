export const ROLES = {
    USER: 'USER',
    CREATOR: 'CREATOR',
    ADMIN: 'ADMIN'
}

export function normalizeRole(role) {
    if (typeof role !== 'string') return ROLES.USER
    const upper = role.trim().toUpperCase()
    if (upper === ROLES.ADMIN || upper === ROLES.CREATOR || upper === ROLES.USER) {
        return upper
    }
    return ROLES.USER
}

export function hasRequiredRole(role, allowedRoles) {
    if (!Array.isArray(allowedRoles) || allowedRoles.length === 0) return true
    return allowedRoles.includes(normalizeRole(role))
}

export function getRoleMenuItems(role) {
    const normalized = normalizeRole(role)
    if (normalized === ROLES.ADMIN) {
        return [
            { path: '/main/creator-studio', label: '创作者工作台', icon: 'Microphone' },
            { path: '/main/admin', label: '管理后台', icon: 'Management' }
        ]
    }
    if (normalized === ROLES.CREATOR) {
        return [{ path: '/main/creator-studio', label: '创作者工作台', icon: 'Microphone' }]
    }
    return [{ path: '/main/creator-apply', label: '成为创作者', icon: 'EditPen' }]
}

export const ROLE_ROUTE_DEFS = [
    {
        name: 'CreatorApply',
        path: 'creator-apply',
        fullPath: '/main/creator-apply',
        roles: [ROLES.USER],
        title: '成为创作者'
    },
    {
        name: 'CreatorStudio',
        path: 'creator-studio',
        fullPath: '/main/creator-studio',
        roles: [ROLES.CREATOR, ROLES.ADMIN],
        title: '创作者工作台'
    },
    {
        name: 'AdminDashboard',
        path: 'admin',
        fullPath: '/main/admin',
        roles: [ROLES.ADMIN],
        title: '管理后台'
    }
]

export function getAllowedRoleRoutes(role) {
    return ROLE_ROUTE_DEFS.filter((def) => hasRequiredRole(role, def.roles))
}

export function findRoleRouteByPath(path) {
    if (typeof path !== 'string') return null
    const clean = path.split('?')[0].split('#')[0].replace(/\/+$/, '') || '/'
    return ROLE_ROUTE_DEFS.find((def) => def.fullPath === clean) || null
}
