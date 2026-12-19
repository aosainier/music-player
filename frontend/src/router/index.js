import { createRouter, createWebHistory } from 'vue-router'

import Login from '../views/Login.vue'
import Main from '../views/Main.vue'
import Register from '../views/Register.vue'
import PhoneLogin from '../views/PhoneLogin.vue'
import Home from '../views/Home.vue'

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
        component: Main,

        children: [
            { path: 'search', component: () => import('../views/SearchResults.vue') },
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
                path: 'listening-report',
                component: () => import('../views/ListeningReport.vue')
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
        redirect: '/login'
    }
]

const router = createRouter({
    history: createWebHistory(),

    routes
})

// 登录拦截
router.beforeEach((to) => {
    const token = localStorage.getItem('token')

    if (to.path.startsWith('/main') && !token) {
        return '/login'
    }

    return true
})

export default router
