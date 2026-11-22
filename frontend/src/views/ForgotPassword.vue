<template>
    <AuthLayout title="找回密码" subtitle="通过已绑定的手机号验证，重新设置你的密码">
        <template #icon><Lock /></template>
        <div class="reset-steps">
            <span :class="{ active: step === 1 }">01 验证手机号</span><span>—</span
            ><span :class="{ active: step === 2 }">02 设置新密码</span>
        </div>
        <el-form @submit.prevent="submit">
            <template v-if="step === 1">
                <el-form-item
                    ><el-input
                        v-model="phone"
                        placeholder="请输入绑定的手机号"
                        maxlength="11"
                        size="large"
                        :disabled="busy || sending"
                /></el-form-item>
                <ImageCaptcha
                    ref="captchaRef"
                    v-model="captcha"
                    :disabled="busy || sending"
                    @busy="captchaBusy = $event"
                />
                <el-form-item
                    ><el-input
                        v-model="code"
                        placeholder="请输入6位短信验证码"
                        maxlength="6"
                        size="large"
                        :disabled="busy"
                        ><template #append
                            ><el-button
                                :disabled="countdown > 0 || sending || busy || captchaBusy"
                                :loading="sending"
                                @click="send"
                                >{{
                                    countdown > 0 ? `${countdown}秒后重发` : '获取验证码'
                                }}</el-button
                            ></template
                        ></el-input
                    ></el-form-item
                >
            </template>
            <template v-else>
                <p class="verified">手机号已验证，请在5分钟内设置新密码。</p>
                <el-form-item
                    ><el-input
                        v-model="password"
                        type="password"
                        show-password
                        placeholder="新密码（6至20位）"
                        maxlength="20"
                        size="large"
                        :disabled="busy"
                /></el-form-item>
                <el-form-item
                    ><el-input
                        v-model="confirmation"
                        type="password"
                        show-password
                        placeholder="再次输入新密码"
                        maxlength="20"
                        size="large"
                        :disabled="busy"
                /></el-form-item>
            </template>
            <el-button
                native-type="submit"
                class="auth-button"
                :loading="busy"
                :disabled="sending || captchaBusy"
                >{{ step === 1 ? '验证并继续' : '确认修改密码' }}</el-button
            >
        </el-form>
        <template #footer
            ><div class="reset-back">
                <router-link to="/login">返回登录</router-link
                ><button v-if="step === 2" :disabled="busy" @click="restart">重新验证手机号</button>
            </div></template
        >
    </AuthLayout>
</template>
<script setup>
import { ref, onUnmounted } from 'vue'
import { useRouter } from 'vue-router'
import { Lock } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import AuthLayout from '../components/AuthLayout.vue'
import ImageCaptcha from '../components/ImageCaptcha.vue'
import request from '../api/request'
import { clearAuth, cachedAccounts, tokenClaims } from '../api/user'
import { shouldRefreshCaptcha } from '../utils/authErrors'
const router = useRouter()
const step = ref(1),
    phone = ref(''),
    code = ref(''),
    password = ref(''),
    confirmation = ref(''),
    resetToken = ref('')
const captcha = ref({ captchaId: '', captchaCode: '' }),
    captchaRef = ref(null),
    captchaBusy = ref(false),
    busy = ref(false),
    sending = ref(false),
    countdown = ref(0)
let timer
const validPhone = () => /^1[3-9]\d{9}$/.test(phone.value)
async function post(path, data) {
    const response = await request.post('/password-reset/' + path, data)
    if (!response.data?.success) {
        if (shouldRefreshCaptcha(response.data)) captchaRef.value?.refresh()
        const error = new Error(response.data?.message || '操作失败')
        throw error
    }
    return response.data.data
}
function message(error) {
    ElMessage.error(error.response?.data?.message || error.message || '网络异常，请稍后重试')
}
async function send() {
    if (sending.value || busy.value || captchaBusy.value || countdown.value > 0) return
    if (!validPhone()) {
        ElMessage.warning('请输入正确的绑定手机号')
        return
    }
    if (!captcha.value.captchaCode.trim()) {
        ElMessage.warning('请输入图形验证码')
        return
    }
    sending.value = true
    try {
        await post('send-code', { phone: phone.value, ...captcha.value })
        ElMessage.success('若手机号已绑定可用账号，验证码将发送至该号码')
        countdown.value = 60
        clearInterval(timer)
        timer = setInterval(() => {
            countdown.value--
            if (countdown.value <= 0) clearInterval(timer)
        }, 1000)
    } catch (error) {
        message(error)
    } finally {
        sending.value = false
    }
}
async function submit() {
    if (busy.value || sending.value || captchaBusy.value) return
    if (step.value === 1 && (!validPhone() || !/^\d{6}$/.test(code.value))) {
        ElMessage.warning('请输入正确的手机号和6位短信验证码')
        return
    }
    if (
        step.value === 2 &&
        (password.value.length < 6 || password.value.length > 20 || !password.value.trim())
    ) {
        ElMessage.warning('新密码须为6至20位')
        return
    }
    if (step.value === 2 && password.value !== confirmation.value) {
        ElMessage.warning('两次密码输入不一致')
        return
    }
    busy.value = true
    try {
        if (step.value === 1) {
            const data = await post('verify', { phone: phone.value, code: code.value })
            resetToken.value = data.resetToken
            step.value = 2
        } else {
            const result = await post('confirm', {
                resetToken: resetToken.value,
                password: password.value
            })
            if (String(tokenClaims(localStorage.getItem('token') || '').userId) === result.userId)
                clearAuth()
            localStorage.setItem(
                'loginAccounts',
                JSON.stringify(
                    cachedAccounts().map((account) =>
                        String(account.userId) === result.userId
                            ? { ...account, token: '', refreshToken: '', tokenExpireAt: 0 }
                            : account
                    )
                )
            )
            ElMessage.success('密码修改成功，请重新登录')
            await router.push('/login')
        }
    } catch (error) {
        message(error)
    } finally {
        busy.value = false
    }
}
function restart() {
    resetToken.value = ''
    password.value = ''
    confirmation.value = ''
    code.value = ''
    step.value = 1
}
onUnmounted(() => clearInterval(timer))
</script>
<style scoped>
.reset-steps {
    display: flex;
    align-items: center;
    justify-content: space-between;
    font-size: 12px;
    color: #9ba590;
    margin: 0 0 26px;
}
.reset-steps .active {
    color: #597646;
    font-weight: 600;
}
.verified {
    font-size: 12px;
    color: #718468;
    margin-bottom: 22px;
}
.reset-back {
    display: flex;
    justify-content: center;
    gap: 20px;
    padding-top: 22px;
}
.reset-back a,
.reset-back button {
    color: #6c8556;
    text-decoration: none;
    background: none;
    border: 0;
    font: inherit;
    cursor: pointer;
}
</style>
