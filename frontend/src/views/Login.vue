<template>
    <AuthLayout title="欢迎回来" subtitle="登录账号，接着聆听你喜欢的音乐">
        <template #icon>
            <Headset />
        </template>

        <el-form
            ref="loginFormRef"
            :model="loginForm"
            :rules="rules"
            label-width="0"
            @submit.prevent
        >
            <!-- 用户名 -->
            <el-form-item prop="username">
                <el-input
                    v-model="loginForm.username"
                    placeholder="请输入用户名"
                    size="large"
                    clearable
                >
                    <template #prefix>
                        <el-icon>
                            <User />
                        </el-icon>
                    </template>
                </el-input>
            </el-form-item>

            <!-- 密码 -->
            <el-form-item prop="password">
                <el-input
                    v-model="loginForm.password"
                    type="password"
                    placeholder="请输入密码"
                    show-password
                    size="large"
                    @keyup.enter="handleLogin"
                >
                    <template #prefix>
                        <el-icon>
                            <Lock />
                        </el-icon>
                    </template>
                </el-input>
            </el-form-item>

            <ImageCaptcha
                v-if="captchaRequired"
                ref="captchaRef"
                v-model="captcha"
                :disabled="loading"
                @busy="captchaBusy = $event"
            />
            <!-- 登录按钮 -->
            <el-form-item>
                <el-button
                    type="primary"
                    class="auth-button"
                    :loading="loading"
                    :disabled="captchaBusy"
                    @click="handleLogin"
                >
                    {{ loading ? '登录中...' : '登录' }}
                </el-button>
            </el-form-item>
        </el-form>
        <div class="forgot-password">
            <router-link to="/forgot-password">忘记密码？通过手机号找回</router-link>
        </div>

        <!-- 快捷操作 -->
        <div class="quick-actions">
            <!-- 手机号登录 -->
            <div class="quick-action" @click="goPhoneLogin">
                <div class="action-icon">
                    <el-icon>
                        <Iphone />
                    </el-icon>
                </div>
                <span>手机号登录</span>
            </div>

            <!-- 注册 -->
            <div class="quick-action" @click="goRegister">
                <div class="action-icon">
                    <el-icon>
                        <UserFilled />
                    </el-icon>
                </div>
                <span>注册</span>
            </div>
        </div>
    </AuthLayout>
</template>

<script setup>
/**
 * 登录页面
 * 功能：用户名密码登录、账号本地缓存（最多3个）、跳转手机号登录/注册
 */
import { ref, reactive } from 'vue'
import { ElMessage } from 'element-plus'
import { User, Lock, Headset, Iphone, UserFilled } from '@element-plus/icons-vue'
import { useRoute, useRouter } from 'vue-router'
import AuthLayout from '../components/AuthLayout.vue'
import ImageCaptcha from '../components/ImageCaptcha.vue'
import { shouldShowCaptcha, shouldRefreshCaptcha } from '../utils/authErrors'
import { login } from '../api/user'

const captcha = ref({ captchaId: '', captchaCode: '' })
const captchaRef = ref(null)
const captchaBusy = ref(false)
const captchaRequired = ref(false)
const router = useRouter()
const route = useRoute()

// ============================
// 表单数据 & 状态
// ============================
const loginForm = reactive({
    username: '',
    password: ''
})

const loginFormRef = ref(null)
const loading = ref(false)

// ============================
// 表单校验规则
// ============================
const rules = {
    username: [
        {
            required: true,
            message: '请输入用户名',
            trigger: 'blur'
        },
        {
            min: 3,
            max: 20,
            message: '用户名长度必须为 3～20 位',
            trigger: 'blur'
        }
    ],
    password: [
        {
            required: true,
            message: '请输入密码',
            trigger: 'blur'
        },
        {
            min: 6,
            max: 20,
            message: '密码长度必须为 6～20 位',
            trigger: 'blur'
        }
    ]
}

// ============================
// 登录处理
// ============================
const handleLogin = async () => {
    // 防止重复提交
    if (loading.value || captchaBusy.value) return

    // 表单校验
    try {
        await loginFormRef.value.validate()
    } catch {
        return
    }

    loading.value = true

    try {
        // 调用登录接口
        const result = await login({
            username: loginForm.username,
            password: loginForm.password,
            ...captcha.value
        })

        // 登录成功
        if (result && result.success) {
            const accessToken = result.data?.accessToken

            // 后端未返回 accessToken，视为异常
            if (!accessToken) {
                ElMessage.error('登录成功，但服务器没有返回登录凭证')
                return
            }

            // 持久化登录态与账号缓存由 request.js 拦截器统一处理

            ElMessage.success('登录成功！')

            const room = route.query.room
            await router.push(typeof room === 'string' && room
                ? { name: 'ListeningRoom', query: { code: room } }
                : '/main/home')
        } else {
            if (shouldShowCaptcha(result)) captchaRequired.value = true
            if (shouldRefreshCaptcha(result)) captchaRef.value?.refresh()
            // 业务失败（账号/密码错误等）
            ElMessage.error(result?.message || '用户名或密码错误')
        }
    } catch (error) {
        // 网络异常或其它错误
        ElMessage.error(error?.response?.data?.message || error?.message || '登录失败，请稍后再试')
    } finally {
        loading.value = false
    }
}

// ============================
// 快捷跳转
// ============================
const goPhoneLogin = () => {
    router.push({ path: '/phone-login', query: { room: route.query.room } })
}

const goRegister = () => {
    router.push({ path: '/register', query: { room: route.query.room } })
}
</script>

<style scoped>
.forgot-password {
    text-align: right;
    margin: -6px 0 20px;
    font-size: 12px;
}
.forgot-password a {
    color: #71865f;
    text-decoration: none;
}
.forgot-password a:hover {
    text-decoration: underline;
}

.auth-button {
    width: 100%;
    height: 48px;
    border: none;
    border-radius: 12px;
    font-size: 16px;
    letter-spacing: 4px;
    background: linear-gradient(135deg, #409eff, #8b5cf6);
    transition: all 0.3s;
}

.auth-button:hover {
    transform: translateY(-2px);
    box-shadow: 0 8px 20px rgba(64, 158, 255, 0.35);
}

.quick-actions {
    display: flex;
    justify-content: center;
    gap: 70px;
    margin-top: 8px;
}

.quick-action {
    display: flex;
    flex-direction: column;
    align-items: center;
    gap: 8px;
    color: #909399;
    font-size: 13px;
    cursor: pointer;
    transition: all 0.3s;
}

.action-icon {
    width: 42px;
    height: 42px;
    border-radius: 50%;
    display: flex;
    align-items: center;
    justify-content: center;
    background: #f5f7fa;
    color: #606266;
    font-size: 20px;
    transition: all 0.3s;
}

.quick-action:hover {
    color: #409eff;
    transform: translateY(-2px);
}

.quick-action:hover .action-icon {
    background: #ecf5ff;
    color: #409eff;
    box-shadow: 0 5px 15px rgba(64, 158, 255, 0.2);
}
</style>
