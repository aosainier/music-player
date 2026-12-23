<template>
    <AuthLayout title="创建账号" subtitle="注册账号，开启音乐之旅">
        <!-- 顶部图标 -->
        <template #icon>
            <UserFilled />
        </template>

        <!-- 注册表单 -->
        <el-form ref="registerFormRef" :model="registerForm" :rules="rules" label-width="0">
            <!-- 用户名 -->
            <el-form-item prop="username">
                <el-input
                    v-model="registerForm.username"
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
                    v-model="registerForm.password"
                    type="password"
                    placeholder="请输入密码"
                    show-password
                    size="large"
                >
                    <template #prefix>
                        <el-icon>
                            <Lock />
                        </el-icon>
                    </template>
                </el-input>
            </el-form-item>

            <!-- 确认密码 -->
            <el-form-item prop="confirmPassword">
                <el-input
                    v-model="registerForm.confirmPassword"
                    type="password"
                    placeholder="请再次输入密码"
                    show-password
                    size="large"
                    @keyup.enter="handleRegister"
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
            <!-- 注册按钮 -->
            <el-form-item>
                <el-button
                    type="primary"
                    class="auth-button"
                    :loading="loading"
                    :disabled="captchaBusy"
                    @click="handleRegister"
                >
                    {{ loading ? '注册中...' : '注册' }}
                </el-button>
            </el-form-item>
        </el-form>

        <!-- 返回登录 -->
        <template #footer>
            已有账号？
            <span @click="goLogin">立即登录</span>
        </template>
    </AuthLayout>
</template>

<script setup>
import { ref, reactive } from 'vue'

import { ElMessage } from 'element-plus'

import { User, Lock, UserFilled } from '@element-plus/icons-vue'

import { useRoute, useRouter } from 'vue-router'

import AuthLayout from '../components/AuthLayout.vue'
import ImageCaptcha from '../components/ImageCaptcha.vue'
import { shouldShowCaptcha, shouldRefreshCaptcha } from '../utils/authErrors'

import { register } from '../api/user'

// 路由
const captcha = ref({ captchaId: '', captchaCode: '' })
const captchaRef = ref(null)
const captchaBusy = ref(false)
const captchaRequired = ref(true)
const router = useRouter()
const route = useRoute()

// 注册表单数据
const registerForm = reactive({
    username: '',
    password: '',
    confirmPassword: ''
})

// 表单引用
const registerFormRef = ref()

// 注册加载状态
const loading = ref(false)

// 确认密码校验
const validateConfirmPassword = (rule, value, callback) => {
    if (value === '') {
        callback(new Error('请再次输入密码'))
    } else if (value !== registerForm.password) {
        callback(new Error('两次输入的密码不一致'))
    } else {
        callback()
    }
}

// 表单校验规则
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
    ],

    confirmPassword: [
        {
            validator: validateConfirmPassword,
            trigger: 'blur'
        }
    ]
}

// 注册
const handleRegister = async () => {
    if (loading.value || captchaBusy.value) return

    // 1. 表单校验
    try {
        await registerFormRef.value.validate()
    } catch (error) {
        return
    }

    // 2. 开始加载
    loading.value = true

    try {
        // 3. 调用后端注册接口
        const result = await register({
            username: registerForm.username,
            password: registerForm.password,
            ...captcha.value
        })

        if (shouldRefreshCaptcha(result)) captchaRef.value?.refresh()
        if (!result?.success) {
            ElMessage.error(result?.message || '注册失败')
            return
        }
        // 4. 注册成功
        ElMessage.success('注册成功！')

        // 5. 跳转到登录页面
        router.push({ path: '/login', query: { room: route.query.room } })
    } catch (error) {
        // 6. 注册失败
        ElMessage.error(error.response?.data?.message || '注册失败')
    } finally {
        // 7. 结束加载状态
        loading.value = false
    }
}

// 返回登录页面
const goLogin = () => {
    router.push({ path: '/login', query: { room: route.query.room } })
}
</script>

<style scoped>
/* 登录 / 注册按钮 */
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

/* 按钮悬停 */
.auth-button:hover {
    transform: translateY(-2px);

    box-shadow: 0 8px 20px rgba(64, 158, 255, 0.35);
}
</style>
