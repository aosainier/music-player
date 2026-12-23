<template>
    <aside class="sidebar" aria-label="主导航">
        <router-link class="logo" to="/main/home"
            ><span class="logo-mark"><Headset /></span
            ><span>网络音乐系统<small>MUSIC & LIFE</small></span></router-link
        >
        <div class="navigation-scroll">
            <el-menu class="menu" :default-active="activeMenu" router>
                <el-menu-item-group title="发现">
                    <el-menu-item index="/main/home"
                        ><el-icon><House /></el-icon><span>首页</span></el-menu-item
                    >
                    <el-menu-item index="/main/songs"
                        ><el-icon><Headset /></el-icon><span>全部歌曲</span></el-menu-item
                    >
                    <el-menu-item index="/main/playlists"
                        ><el-icon><Collection /></el-icon><span>歌单</span></el-menu-item
                    >
                    <el-menu-item index="/main/theme-playlists"
                        ><el-icon><MagicStick /></el-icon><span>AI 主题歌单</span></el-menu-item
                    >
                    <el-menu-item index="/main/ranking"
                        ><el-icon><Trophy /></el-icon><span>榜单中心</span></el-menu-item
                    >
                    <el-menu-item index="/main/listening-room"
                        ><el-icon><UserFilled /></el-icon><span>一起听歌</span></el-menu-item
                    >
                </el-menu-item-group>
                <el-menu-item-group title="我的音乐">
                    <el-menu-item index="/main/favorites"
                        ><el-icon
                            ><svg
                                viewBox="0 0 24 24"
                                fill="none"
                                stroke="currentColor"
                                stroke-width="1.7"
                                stroke-linecap="round"
                                stroke-linejoin="round"
                            >
                                <path
                                    d="M20.8 4.6a5.5 5.5 0 0 0-7.8 0L12 5.7l-1.1-1.1a5.5 5.5 0 0 0-7.8 7.8L12 21l8.8-8.6a5.5 5.5 0 0 0 0-7.8Z"
                                /></svg></el-icon
                        ><span>我喜欢的音乐</span></el-menu-item
                    >
                    <el-menu-item index="/main/recent"
                        ><el-icon><Clock /></el-icon><span>最近播放</span></el-menu-item
                    >
                    <el-menu-item index="/main/listening-report"
                        ><el-icon><DataAnalysis /></el-icon><span>听歌报告</span></el-menu-item
                    >
                    <el-menu-item index="/main/my-reports">
                        <el-icon><Warning /></el-icon><span>我的举报</span>
                    </el-menu-item>
                </el-menu-item-group>
                <el-menu-item-group v-if="roleMenuItems.length" title="创作与管理">
                    <el-menu-item v-for="item in roleMenuItems" :key="item.path" :index="item.path"
                        ><el-icon><component :is="iconMap[item.icon]" /></el-icon
                        ><span>{{ item.label }}</span></el-menu-item
                    >
                </el-menu-item-group>
            </el-menu>
        </div>
        <div class="sidebar-bottom">
            <el-menu class="menu" :default-active="activeMenu" router
                ><el-menu-item index="/main/settings"
                    ><el-icon><Setting /></el-icon><span>设置</span></el-menu-item
                ></el-menu
            >
        </div>
    </aside>
</template>
<script setup>
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import {
    House,
    Headset,
    Collection,
    MagicStick,
    Trophy,
    UserFilled,
    Clock,
    DataAnalysis,
    Warning,
    Setting,
    EditPen,
    Microphone,
    Management
} from '@element-plus/icons-vue'
import { currentProfile } from '../utils/userProfile'
import { getRoleMenuItems } from '../utils/roleAccess'

const iconMap = { EditPen, Microphone, Management }
const roleMenuItems = computed(() => getRoleMenuItems(currentProfile.value?.role))
const route = useRoute()
const activeMenu = computed(() => {
    if (route.path === '/main') return '/main/home'
    if (route.path.startsWith('/main/playlist/')) return '/main/playlists'
    if (route.path.startsWith('/main/song/')) return '/main/songs'
    return route.path
})
</script>
<style scoped>
.sidebar {
    width: 230px;
    flex: 0 0 230px;
    height: 100vh;
    height: 100svh;
    display: flex;
    flex-direction: column;
    box-sizing: border-box;
    padding: 0 12px 98px;
    background: linear-gradient(180deg, #f1f4f8, #f6f8fa);
    border-right: 1px solid #e8edf2;
}
.logo {
    display: flex;
    align-items: center;
    gap: 10px;
    min-height: 88px;
    padding: 0 12px;
    text-decoration: none;
    color: #2e3b4d;
    font-size: 16px;
    font-weight: 600;
    letter-spacing: 0.5px;
    flex-shrink: 0;
}
.logo-mark {
    display: grid;
    place-items: center;
    width: 34px;
    height: 34px;
    border-radius: 11px;
    background: #fae6e9;
    color: #ec5264;
}
.logo-mark svg {
    width: 21px;
    height: 21px;
}
.logo small {
    display: block;
    margin-top: 5px;
    font-size: 8px;
    letter-spacing: 2.3px;
    color: #a1aab6;
    font-weight: 500;
}
.navigation-scroll {
    overflow-y: auto;
    min-height: 0;
    flex: 1;
    scrollbar-width: thin;
}
.menu {
    border: 0;
    background: transparent;
    --el-menu-bg-color: transparent;
    --el-menu-text-color: #627082;
    --el-menu-active-color: #e94860;
    --el-menu-hover-bg-color: #e9eef4;
}
:deep(.el-menu-item-group__title) {
    padding: 16px 15px 9px !important;
    color: #a0aab7;
    font-size: 11px;
    letter-spacing: 1px;
    font-weight: 500;
    line-height: 20px;
}
:deep(.el-menu-item-group + .el-menu-item-group) {
    margin-top: 18px;
}
:deep(.el-menu-item-group ul) {
    padding: 0;
}
:deep(.el-menu-item) {
    height: 43px;
    line-height: 43px;
    padding: 0 14px !important;
    margin: 4px 0;
    border-radius: 9px;
    color: #617084;
    font-size: 14px;
    transition:
        background 0.16s,
        color 0.16s;
}
:deep(.el-menu-item .el-icon) {
    width: 20px;
    margin-right: 12px;
    font-size: 20px;
    color: #8190a2;
}
:deep(.el-menu-item:hover) {
    background: #e9eef4;
    color: #35455b;
}
:deep(.el-menu-item.is-active) {
    background: #fce6ea;
    color: #e44860;
    font-weight: 600;
}
:deep(.el-menu-item.is-active .el-icon) {
    color: #e44860;
}
:deep(.el-menu-item:focus-visible) {
    outline: 2px solid #e9a0ac;
    outline-offset: -2px;
}
.sidebar-bottom {
    flex-shrink: 0;
    padding-top: 12px;
    margin-top: 20px;
    border-top: 1px solid #e4eaf0;
}
@media (max-width: 800px) {
    .sidebar {
        width: 205px;
        flex-basis: 205px;
        padding-left: 10px;
        padding-right: 10px;
    }
    .logo {
        padding-left: 7px;
        font-size: 14px;
        gap: 8px;
    }
}
</style>
