<template>
    <AuthLayout title="手机号登录" subtitle="使用手机号快速登录">
        <template #icon>
            <Iphone />
        </template>

        <el-form ref="phoneLoginFormRef" :model="phoneLoginForm" :rules="rules" label-width="0">
            <el-form-item prop="phone">
                <el-input
                    v-model="phoneLoginForm.phone"
                    placeholder="请输入手机号"
                    size="large"
                    maxlength="11"
                    clearable
                >
                    <template #prefix>
                        <el-icon>
                            <Iphone />
                        </el-icon>
                    </template>
                </el-input>
            </el-form-item>

            <ImageCaptcha
                ref="captchaRef"
                v-model="captcha"
                :disabled="loading || sending"
                @busy="captchaBusy = $event"
            />

            <el-form-item prop="code">
                <el-input
                    v-model="phoneLoginForm.code"
                    placeholder="请输入验证码"
                    size="large"
                    maxlength="6"
                    clearable
                    @keyup.enter="handleLogin"
                >
                    <template #prefix>
                        <el-icon>
                            <Message />
                        </el-icon>
                    </template>

                    <template #append>
                        <el-button
                            class="code-button"
                            :disabled="countdown > 0 || sending || loading || captchaBusy"
                            :loading="sending"
                            @click="sendVerificationCode"
                        >
                            {{ countdown > 0 ? `${countdown}s后重新获取` : '获取验证码' }}
                        </el-button>
                    </template>
                </el-input>
            </el-form-item>

            <el-form-item>
                <el-button
                    type="primary"
                    class="auth-button"
                    :loading="loading"
                    :disabled="sending || captchaBusy"
                    @click="handleLogin"
                >
                    {{ loading ? '登录中...' : '登录' }}
                </el-button>
            </el-form-item>
        </el-form>

        <div class="back-login" @click="goLogin">
            <el-icon>
                <Back />
            </el-icon>
            <span>密码登录</span>
        </div>
    </AuthLayout>
</template>

<script setup>
import { ref, reactive, onUnmounted } from 'vue'
import { ElMessage } from 'element-plus'
import { Iphone, Message, Back } from '@element-plus/icons-vue'
import { useRoute, useRouter } from 'vue-router'
import AuthLayout from '../components/AuthLayout.vue'
import ImageCaptcha from '../components/ImageCaptcha.vue'
import { shouldShowCaptcha, shouldRefreshCaptcha } from '../utils/authErrors'
import { sendCode, phoneLogin } from '../api/user'

const router = useRouter()
const route = useRoute()

const phoneLoginForm = reactive({
    phone: '',
    code: ''
})

const captcha = ref({ captchaId: '', captchaCode: '' })
const captchaRef = ref(null)
const captchaBusy = ref(false)
const loginCaptchaRequired = ref(false)

const phoneLoginFormRef = ref(null)

const loading = ref(false)
const sending = ref(false)
const countdown = ref(0)

let timer = null

const rules = {
    phone: [
        {
            required: true,
            message: '请输入手机号',
            trigger: 'blur'
        },
        {
            pattern: /^1[3-9]\d{9}$/,
            message: '请输入正确的手机号',
            trigger: 'blur'
        }
    ],
    code: [
        {
            required: true,
            message: '请输入验证码',
            trigger: 'blur'
        },
        {
            pattern: /^\d{6}$/,
            message: '验证码必须为6位数字',
            trigger: 'blur'
        }
    ]
}

function validateCaptcha() {
    if (captcha.value.captchaCode.trim()) return true
    ElMessage.warning('请输入图形验证码')
    return false
}

const sendVerificationCode = async () => {
    if (captchaBusy.value || loading.value || sending.value) return
    if (!phoneLoginFormRef.value) {
        return
    }

    try {
        await phoneLoginFormRef.value.validateField('phone')
        if (!validateCaptcha()) return
    } catch {
        return
    }

    sending.value = true

    try {
        const result = await sendCode(
            phoneLoginForm.phone,
            captcha.value.captchaId,
            captcha.value.captchaCode
        )

        if (result.success) {
            ElMessage.success('验证码已发送')

            countdown.value = 60

            if (timer) {
                clearInterval(timer)
            }

            timer = setInterval(() => {
                countdown.value--

                if (countdown.value <= 0) {
                    clearInterval(timer)
                    timer = null
                    countdown.value = 0
                }
            }, 1000)
        } else {
            if (shouldRefreshCaptcha(result)) captchaRef.value?.refresh()
            ElMessage.error(result.message || '验证码发送失败')
        }
    } catch (error) {
        ElMessage.error(error.response?.data?.message || error.message || '验证码发送失败')
    } finally {
        sending.value = false
    }
}

const handleLogin = async () => {
    if (captchaBusy.value || loading.value || sending.value) return
    try {
        await phoneLoginFormRef.value.validateField(['phone', 'code'])
        if (loginCaptchaRequired.value && !validateCaptcha()) return
    } catch {
        return
    }

    loading.value = true

    try {
        const result = await phoneLogin({
            phone: phoneLoginForm.phone,
            code: phoneLoginForm.code,
            captchaId: captcha.value.captchaId,
            captchaCode: captcha.value.captchaCode
        })

        if (result.success) {
            ElMessage.success('登录成功！')



            const room = route.query.room
            router.push(typeof room === 'string' && room
                ? { name: 'ListeningRoom', query: { code: room } }
                : '/main')
        } else {
            if (shouldShowCaptcha(result)) loginCaptchaRequired.value = true
            if (shouldRefreshCaptcha(result)) captchaRef.value?.refresh()
            ElMessage.error(result.message || '手机号登录失败')
        }
    } catch (error) {
        ElMessage.error(error.response?.data?.message || error.message || '手机号登录失败')
    } finally {
        loading.value = false
    }
}

const goLogin = () => {
    router.push({ path: '/login', query: { room: route.query.room } })
}

onUnmounted(() => {
    if (timer) {
        clearInterval(timer)
        timer = null
    }
})
</script>

<style scoped>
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

.code-button {
    height: 38px;
    border: none;
    color: #409eff;
    background: transparent;
}

.code-button:hover {
    color: #337ecc;
    background: transparent;
}

.back-login {
    display: flex;
    justify-content: center;
    align-items: center;
    gap: 5px;
    margin-top: 8px;
    color: #909399;
    font-size: 14px;
    cursor: pointer;
    transition: all 0.3s;
}

.back-login:hover {
    color: #409eff;
}
</style>
