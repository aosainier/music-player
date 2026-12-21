<template>
    <div class="header">
        <SearchBox />

        <!-- 用户信息 -->
        <div class="user">
            <UserAvatar
                :src="currentProfile?.avatar || ''"
                :size="36"
                :loading="!currentProfile && !profileLoaded"
            />

            <el-dropdown trigger="click" @command="handleCommand">
                <div class="user-name">
                    <span>{{ user.name }}</span>

                    <el-icon class="arrow">
                        <ArrowDown />
                    </el-icon>
                </div>

                <template #dropdown>
                    <el-dropdown-menu>
                        <el-dropdown-item command="profile">
                            <el-icon>
                                <User />
                            </el-icon>
                            个人资料
                        </el-dropdown-item>

                        <el-dropdown-item command="security"
                            ><el-icon><Lock /></el-icon>账号安全</el-dropdown-item
                        >
                        <el-dropdown-item command="switchAccount">
                            <el-icon>
                                <User />
                            </el-icon>
                            切换账号
                        </el-dropdown-item>

                        <el-dropdown-item command="logout">
                            <el-icon>
                                <SwitchButton />
                            </el-icon>
                            退出登录
                        </el-dropdown-item>
                    </el-dropdown-menu>
                </template>
            </el-dropdown>
        </div>
    </div>
</template>

<script setup>
import { ref, onMounted, watch } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { Search, ArrowDown, SwitchButton, User, Lock } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'

import avatar from '../assets/default.jpg'
import UserAvatar from './UserAvatar.vue'
import SearchBox from './SearchBox.vue'
import { currentProfile } from '../utils/userProfile'
const profileLoaded = ref(false)
import { getUserInfo, logout } from '../api/user'
import { currentSession, sameSession } from '../api/sessionRefresh'

const router = useRouter()
const route = useRoute()

// 用户信息
const user = ref({
    name: currentProfile.value?.nickname || currentProfile.value?.username || '用户',
    avatar: currentProfile.value?.avatar || ''
})

watch(currentProfile, (profile) => {
    if (profile) {
        user.value.name = profile.nickname || profile.username || user.value.name
        user.value.avatar = profile.avatar || ''
    }
})
// 获取用户信息
const loadUserInfo = async () => {
    const session = currentSession()
    if (!session) {
        router.push('/login')
        return
    }

    try {
        const res = await getUserInfo()
        profileLoaded.value = true

        if (res && res.success) {
            user.value.name = res.data.nickname || res.data.username

            user.value.avatar = res.data.avatar || avatar

            return
        }

        throw new Error(res?.message || '登录状态已失效')
    } catch {
        profileLoaded.value = true
        if (sameSession(session, currentSession())) ElMessage.warning('获取个人资料失败，请稍后重试')
    }
}

// 退出登录
const handleLogout = async () => {
    try {
        await logout()
    } catch {
        ElMessage.warning('未能确认服务端退出')
    } finally {
        if (!currentSession()) router.push('/login')
    }
}

// 用户菜单
const handleCommand = (command) => {
    switch (command) {
        case 'profile':
            router.push('/main/profile')
            break

        case 'security':
            router.push('/main/settings')
            break

        case 'switchAccount':
            router.push('/main/switch-account')
            break

        case 'logout':
            handleLogout()
            break
    }
}

// 页面加载时获取用户信息
onMounted(() => {
    loadUserInfo()
})

// 仅在路由进入 /main 时重新加载资料。实际首页路径是重定向目标 /main/home。
watch(
    () => route.path,
    (newPath, oldPath) => {
        if (newPath === '/main' && oldPath !== '/main') {
            loadUserInfo()
        }
    }
)
</script>

<style scoped>
/* 顶部导航 */
.header {
    width: 100%;
    height: 60px;
    box-sizing: border-box;

    display: flex;
    align-items: center;
    justify-content: space-between;

    padding: 0 30px;

    background-color: #f5f5f5;
}

/* 搜索区域 */
.search {
    width: 400px;
    height: 38px;

    display: flex;
    align-items: center;

    box-sizing: border-box;

    border: 1px solid #ddd;
    border-radius: 20px;

    background-color: #fff;
    overflow: hidden;
}

/* 搜索按钮 */
.search-button {
    width: 45px;
    height: 38px;

    display: flex;
    align-items: center;
    justify-content: center;

    flex-shrink: 0;
}

.search-button .el-icon {
    font-size: 18px;
    color: #666;
}

/* 搜索输入框 */
.search :deep(.el-autocomplete) {
    flex: 1;
}

.search :deep(.el-input__wrapper) {
    height: 36px;

    box-shadow: none;
    background-color: transparent;
}

/* 用户区域 */
.user {
    display: flex;
    align-items: center;
    gap: 10px;
}

/* 用户头像 */
.user :deep(.el-avatar) {
    border: 1px solid #eee;
}

/* 用户名称 */
.user-name {
    display: flex;
    align-items: center;
    gap: 4px;

    cursor: pointer;
    user-select: none;

    font-size: 14px;
    color: #333;
}

/* 下拉箭头 */
.arrow {
    font-size: 13px;
    color: #999;
}
</style>
