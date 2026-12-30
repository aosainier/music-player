<template>
    <AuthLayout title="欢迎回来" subtitle="登录账号，继续你的音乐旅程" auth-tab="password">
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

            <div class="forgot-password">
                <router-link to="/forgot-password">忘记密码？</router-link>
            </div>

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

        <template #footer>
            还没有账号？<span @click="goRegister">立即注册</span>
        </template>
    </AuthLayout>
</template>

<script setup>
/**
 * 登录页面
 * 功能：用户名密码登录、账号本地缓存（最多3个）、跳转手机号登录/注册
 */
import { ref, reactive } from 'vue'
import { ElMessage } from 'element-plus'
import { User, Lock } from '@element-plus/icons-vue'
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
const goRegister = () => {
    router.push({ path: '/register', query: { room: route.query.room } })
}
</script>

<style scoped>
.forgot-password {
    text-align: right;
    margin: -4px 0 14px;
    font-size: 12.5px;
}
.forgot-password a {
    color: #7a867e;
    text-decoration: none;
    transition: color 0.2s ease;
}
.forgot-password a:hover {
    color: #1a261e;
}
</style>
