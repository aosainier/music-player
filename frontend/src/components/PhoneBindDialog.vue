<template>
    <el-dialog
        v-model="visible"
        title="绑定手机号"
        width="min(450px, 92vw)"
        :close-on-click-modal="false"
        :close-on-press-escape="!busy"
        :show-close="!busy"
        destroy-on-close
        @closed="reset"
    >
        <el-form label-position="top" @submit.prevent="confirm">
            <p class="phone-bind-hint">绑定后可使用此号码登录和找回密码。</p>
            <el-form-item label="当前账号密码">
                <el-input
                    v-model="password"
                    type="password"
                    autocomplete="current-password"
                    show-password
                    :disabled="!!busy"
                />
            </el-form-item>
            <el-form-item label="手机号">
                <el-input
                    v-model.trim="phone"
                    autocomplete="tel"
                    inputmode="numeric"
                    maxlength="11"
                    :disabled="!!busy || !!sentPhone"
                />
            </el-form-item>
            <ImageCaptcha
                ref="captchaRef"
                v-model="captcha"
                :disabled="!!busy"
                @busy="captchaBusy = $event"
            />
            <el-form-item label="短信验证码">
                <el-input
                    v-model.trim="code"
                    autocomplete="one-time-code"
                    inputmode="numeric"
                    maxlength="6"
                    placeholder="获取验证码后，输入6位短信验证码"
                    :disabled="!!busy"
                >
                    <template #append>
                        <el-button :disabled="!!busy || captchaBusy || countdown > 0" @click="send">
                            {{ countdown > 0 ? `${countdown} 秒后重发` : '获取验证码' }}
                        </el-button>
                    </template>
                </el-input>
            </el-form-item>
            <el-alert
                v-if="message"
                :title="message"
                :type="messageType"
                :closable="false"
                show-icon
            />
        </el-form>
        <template #footer>
            <el-button :disabled="!!busy" @click="visible = false">取消</el-button>
            <el-button
                type="primary"
                :loading="busy === 'confirm'"
                :disabled="!sentPhone || !!busy"
                @click="confirm"
                >确认绑定</el-button
            >
        </template>
    </el-dialog>
</template>

<script setup>
import { onBeforeUnmount, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { confirmPhoneBind, sendPhoneBindCode } from '../api/user'
import ImageCaptcha from './ImageCaptcha.vue'

const visible = defineModel()
const emit = defineEmits(['bound'])
const password = ref('')
const phone = ref('')
const sentPhone = ref('')
const code = ref('')
const captcha = ref({ captchaId: '', captchaCode: '' })
const captchaRef = ref(null)
const captchaBusy = ref(false)
const busy = ref('')
const countdown = ref(0)
const message = ref('')
const messageType = ref('error')
let timer

function reset() {
    clearInterval(timer)
    countdown.value = 0
    password.value = ''
    phone.value = ''
    sentPhone.value = ''
    code.value = ''
    captcha.value = { captchaId: '', captchaCode: '' }
    captchaBusy.value = false
    message.value = ''
}

onBeforeUnmount(() => clearInterval(timer))

function showMessage(text, type = 'error') {
    message.value = text
    messageType.value = type
}

async function send() {
    if (busy.value || captchaBusy.value || countdown.value > 0) return
    if (!password.value) return showMessage('请输入当前账号密码')
    if (!/^1[3-9]\d{9}$/.test(phone.value)) return showMessage('请输入正确的手机号')
    if (!captcha.value.captchaCode.trim()) return showMessage('请输入图形验证码')

    busy.value = 'send'
    try {
        const res = await sendPhoneBindCode({
            phone: phone.value,
            currentPassword: password.value,
            ...captcha.value
        })
        if (!res?.success) throw new Error(res?.message || '获取验证码失败')
        sentPhone.value = phone.value
        password.value = ''
        code.value = ''
        showMessage('当前为开发环境，请在后端控制台查看短信验证码。', 'info')
        countdown.value = 60
        timer = setInterval(() => {
            if (--countdown.value <= 0) clearInterval(timer)
        }, 1000)
    } catch (error) {
        showMessage(error.response?.data?.message || error.message || '获取验证码失败')
    } finally {
        busy.value = ''
        captchaRef.value?.refresh()
    }
}

async function confirm() {
    if (busy.value || !sentPhone.value) return
    if (!/^\d{6}$/.test(code.value)) return showMessage('请输入6位短信验证码')
    busy.value = 'confirm'
    try {
        const res = await confirmPhoneBind({ phone: sentPhone.value, code: code.value })
        if (!res?.success || !res.data?.phoneBound) {
            throw new Error(res?.message || '绑定手机号失败')
        }
        emit('bound', res.data)
        ElMessage.success('手机号绑定成功')
        visible.value = false
    } catch (error) {
        showMessage(error.response?.data?.message || error.message || '绑定手机号失败')
    } finally {
        busy.value = ''
    }
}
</script>

<style scoped>
.phone-bind-hint {
    margin: 0 0 16px;
    color: var(--el-text-color-secondary);
}
</style>
