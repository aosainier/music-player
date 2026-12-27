import { watch } from 'vue'
import { createRouter, createWebHistory } from 'vue-router'
import { ElMessage } from 'element-plus'

import Login from '../views/Login.vue'
import Main from '../views/Main.vue'
import Register from '../views/Register.vue'
import PhoneLogin from '../views/PhoneLogin.vue'
import Home from '../views/Home.vue'
import { currentProfile } from '../utils/userProfile'
import { getUserInfo } from '../api/user'
import {
    ROLE_ROUTE_DEFS,
    findRoleRouteByPath,
    getAllowedRoleRoutes,
    hasRequiredRole
} from '../utils/roleAccess'

const ROLE_ROUTE_COMPONENTS = {
    CreatorApply: () => import('../views/CreatorApply.vue'),
    CreatorStudio: () => import('../views/CreatorStudio.vue'),
    AdminDashboard: () => import('../views/AdminDashboard.vue')
}

const routes = [
    { path: '/forgot-password', component: () => import('../views/ForgotPassword.vue') },
    {
        path: '/',
        redirect: '/login'
    },

    // 登录
    {
        path: '/login',
        component: Login
    },

    // 手机登录
    {
        path: '/phone-login',
        component: PhoneLogin
    },

    // 注册
    {
        path: '/register',
        component: Register
    },

    // 主页面
    {
        path: '/main',
        name: 'Main',
        component: Main,

        children: [
            { path: 'search', component: () => import('../views/SearchResults.vue') },
            { path: 'theme-playlists', component: () => import('../views/ThemePlaylists.vue') },
            { path: 'favorites', component: () => import('../views/MyMusic.vue') },
            { path: 'recent', component: () => import('../views/MyMusic.vue') },
            // /main
            {
                path: '',
                redirect: '/main/home'
            },

            // 首页
            {
                path: 'home',
                component: Home
            },

            // 全部歌曲
            {
                path: 'songs',
                component: () => import('../views/SongList.vue')
            },

            // 歌单墙
            {
                path: 'playlists',
                component: () => import('../views/PlaylistWall.vue')
            },

            // 榜单中心
            {
                path: 'ranking',
                component: () => import('../views/RankCenter.vue')
            },
            {
                path: 'listening-room',
                name: 'ListeningRoom',
                component: () => import('../views/ListeningRoom.vue')
            },

            {
                path: 'listening-report',
                component: () => import('../views/ListeningReport.vue')
            },
            {
                path: 'annual-report',
                component: () => import('../views/AnnualStory.vue')
            },
            {
                path: 'my-reports',
                component: () => import('../views/MyReports.vue')
            },

            // 设置
            {
                path: 'settings',
                component: () => import('../views/Settings.vue')
            },

            // 歌曲详情
            {
                path: 'song/:id',
                component: () => import('../views/SongDetail.vue')
            },

            // 歌单详情
            {
                path: 'playlist/:id',
                component: () => import('../views/PlaylistDetail.vue')
            },

            // 切换账号
            {
                path: 'switch-account',
                component: () => import('../views/SwitchAccount.vue')
            },

            // 个人资料
            {
                path: 'profile',
                component: () => import('../views/Profile.vue')
            }
        ]
    },

    // 404
    {
        path: '/:pathMatch(.*)*',
        name: 'NotFound',
        redirect: '/login'
    }
]

const router = createRouter({
    history: createWebHistory(),

    routes
})

export function syncDynamicRoutes(role) {
    const allowedDefs = getAllowedRoleRoutes(role)
    const allowedNames = new Set(allowedDefs.map((def) => def.name))

    for (const def of ROLE_ROUTE_DEFS) {
        if (!allowedNames.has(def.name) && router.hasRoute(def.name)) {
            router.removeRoute(def.name)
        }
    }

    for (const def of allowedDefs) {
        if (!router.hasRoute(def.name)) {
            router.addRoute('Main', {
                path: def.path,
                name: def.name,
                component: ROLE_ROUTE_COMPONENTS[def.name],
                meta: { roles: def.roles, title: def.title }
            })
        }
    }
}

if (localStorage.getItem('token')) {
    syncDynamicRoutes(currentProfile.value?.role)
}

watch(
    () => currentProfile.value?.role,
    (newRole) => {
        if (localStorage.getItem('token')) {
            syncDynamicRoutes(newRole)
        } else {
            for (const def of ROLE_ROUTE_DEFS) {
                if (router.hasRoute(def.name)) router.removeRoute(def.name)
            }
        }
    }
)

// 登录与角色权限拦截
router.beforeEach(async (to) => {
    const token = localStorage.getItem('token')

    if (to.path.startsWith('/main')) {
        if (!token) {
            return to.name === 'ListeningRoom' && typeof to.query.code === 'string'
                ? { path: '/login', query: { room: to.query.code } }
                : '/login'
        }

        if (!currentProfile.value?.role) {
            try {
                await getUserInfo()
            } catch {
                /* 资料拉取失败时按默认 USER 权限处理 */
            }
        }

        const role = currentProfile.value?.role
        syncDynamicRoutes(role)

        const roleDef = findRoleRouteByPath(to.path)
        if (roleDef) {
            if (!hasRequiredRole(role, roleDef.roles)) {
                ElMessage.warning('无权访问该页面')
                return '/main/home'
            }
            if (to.name === 'NotFound') {
                return { path: to.fullPath, replace: true }
            }
        }

        if (to.meta?.roles && !hasRequiredRole(role, to.meta.roles)) {
            ElMessage.warning('无权访问该页面')
            return '/main/home'
        }
    }

    return true
})

export default router
