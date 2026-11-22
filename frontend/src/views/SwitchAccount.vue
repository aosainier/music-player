<template>
    <div class="switch-account-page" :aria-busy="switching">
        <!-- 标题 -->
        <div class="page-title">切换账号</div>

        <!-- 账号列表 -->
        <div
            v-for="account in accountList"
            :key="account.userId"
            class="account-item"
            :class="{
                'current-account': account.userId === currentUserId,

                'other-account': account.userId !== currentUserId
            }"
            @click="handleSwitch(account)"
        >
            <!-- 头像 -->
            <el-avatar :src="account.avatar || avatar" :size="56">
                {{ account.nickname?.charAt(0) || '用' }}
            </el-avatar>

            <!-- 账号信息 -->
            <div class="account-info">
                <div class="account-name-row">
                    <span class="account-name">
                        {{ account.nickname || account.username || '未设置昵称' }}
                    </span>

                    <!-- 当前账号 -->
                    <span v-if="account.userId === currentUserId" class="current-tag">
                        当前登录
                    </span>
                </div>

                <!-- 用户名 -->
                <div class="account-username">
                    {{ account.username }}
                </div>
            </div>
        </div>

        <!-- 添加其他账号 -->
        <div class="account-item add-account" @click="addAccount">
            <div class="add-icon">
                <el-icon>
                    <Plus />
                </el-icon>
            </div>

            <div class="add-text">添加其他账号</div>
        </div>

        <!-- 提示 -->
        <div class="account-tip">支持至多3个账号间切换</div>
    </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import avatar from '../assets/default.jpg'
import { cachedAccounts, switchAccountSession, tokenClaims } from '../api/user'
const router = useRouter()
const accountList = ref([]),
    currentUserId = ref(null),
    switching = ref(false)
function loadAccounts() {
    accountList.value = cachedAccounts()
    const id = tokenClaims(localStorage.getItem('token') || '').userId
    currentUserId.value =
        accountList.value.find((item) => String(item.userId) === String(id))?.userId ?? null
}
async function handleSwitch(account) {
    if (switching.value || String(account.userId) === String(currentUserId.value)) return
    switching.value = true
    try {
        await switchAccountSession(account.userId)
        loadAccounts()
        ElMessage.success('切换账号成功')
        // 重建页面，清理上一账号的内存和组件状态。
        window.location.assign('/main/home')
    } catch (error) {
        ElMessage.warning(
            error.response?.data?.message || error.message || '切换失败，请重新登录该账号'
        )
        loadAccounts()
    } finally {
        switching.value = false
    }
}
async function addAccount() {
    if (!switching.value) await router.push('/login')
}
onMounted(loadAccounts)
</script>

<style scoped>
.switch-account-page {
    width: 100%;
    height: 100%;

    box-sizing: border-box;

    padding: 24px 40px;

    background-color: #f5f7fa;

    color: #243447;
}

.page-title {
    font-size: 22px;
    font-weight: 600;

    margin-bottom: 28px;

    color: #1f2d3d;
}

.account-item {
    width: 420px;

    min-height: 56px;

    display: flex;
    align-items: center;

    cursor: pointer;

    margin-bottom: 22px;
}

.current-account {
    cursor: default;
}

.other-account:hover {
    opacity: 0.75;
}

.account-info {
    margin-left: 16px;
}

.account-name-row {
    display: flex;
    align-items: center;

    gap: 8px;
}

.account-name {
    font-size: 15px;
    font-weight: 600;

    color: #243447;
}

.account-username {
    margin-top: 4px;

    font-size: 12px;

    color: #9aa6b2;
}

.current-tag {
    padding: 1px 6px;

    border-radius: 3px;

    font-size: 12px;

    color: #f56c6c;

    background-color: #fff0f0;
}

.add-account {
    margin-top: 4px;
}

.add-icon {
    width: 56px;
    height: 56px;

    box-sizing: border-box;

    display: flex;
    align-items: center;
    justify-content: center;

    border: 1px solid #e0e5eb;

    border-radius: 50%;

    background-color: #f1f3f6;

    color: #596979;
}

.add-icon .el-icon {
    font-size: 26px;
}

.add-text {
    margin-left: 16px;

    font-size: 15px;
    font-weight: 600;

    color: #243447;
}

.add-account:hover {
    opacity: 0.7;
}

.account-tip {
    width: 100%;

    margin-top: 20px;

    padding-top: 16px;

    border-top: 1px solid #e6e9ed;

    text-align: center;

    font-size: 13px;

    color: #9aa6b2;
}
</style>
