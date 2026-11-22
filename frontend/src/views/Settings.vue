<template>
    <div class="settings">
        <button class="back" @click="router.back()">← 返回</button>
        <h2>设置</h2>
        <p class="page-description">管理账号信息与安全设置</p>
        <section class="security-card" aria-labelledby="security-title" v-loading="loading">
            <h3 id="security-title">账号安全</h3>
            <template v-if="loadError">
                <p role="alert">账号安全信息加载失败，请重试。</p>
                <el-button @click="loadUserInfo">重新加载</el-button>
            </template>
            <template v-else-if="!loading">
                <div class="security-row">
                    <div class="security-icon"><Lock /></div>
                    <div class="security-detail">
                        <strong>登录密码</strong>
                        <p class="hint">更新登录密码，保护你的账号安全。</p>
                    </div>
                    <el-button class="security-action" @click="openPassword">修改密码</el-button>
                </div>
                <div class="security-row">
                    <div class="security-icon mail-icon"><Message /></div>
                    <div class="security-detail">
                        <div class="email-heading">
                            <strong>绑定邮箱</strong
                            ><el-tag :type="account.emailBound ? 'success' : 'info'" size="small">{{
                                account.emailBound ? '已绑定' : '未绑定'
                            }}</el-tag>
                        </div>
                        <p class="hint">
                            {{
                                account.emailBound
                                    ? account.maskedEmail
                                    : '尚未绑定邮箱，可在这里添加联系邮箱。'
                            }}
                        </p>
                        <p v-if="account.emailBound" class="demo-note">
                            演示模式下保存邮箱信息，尚未验证真实邮箱控制权。
                        </p>
                    </div>
                    <el-button
                        class="security-action"
                        :disabled="account.emailBound"
                        @click="openBind"
                        >{{ account.emailBound ? '已绑定' : '绑定邮箱' }}</el-button
                    >
                </div>
                <div class="security-row">
                    <div class="security-icon"><Iphone /></div>
                    <div class="security-detail">
                        <div class="email-heading">
                            <strong>绑定手机号</strong
                            ><el-tag :type="account.phoneBound ? 'success' : 'info'" size="small">{{
                                account.phoneBound === null
                                    ? '状态待更新'
                                    : account.phoneBound
                                      ? '已绑定'
                                      : '未绑定'
                            }}</el-tag>
                        </div>
                        <p class="hint">
                            {{
                                account.phoneBound === null
                                    ? '请更新后端后重新加载账号信息。'
                                    : account.phoneBound
                                      ? account.maskedPhone
                                      : '尚未绑定手机号，绑定后可用于短信登录和找回密码。'
                            }}
                        </p>
                    </div>
                    <el-button
                        class="security-action"
                        :disabled="account.phoneBound !== false"
                        @click="phoneBindVisible = true"
                        >{{ account.phoneBound ? '已绑定' : '绑定手机号' }}</el-button
                    >
                </div>
            </template>
        </section>
        <PhoneBindDialog v-model="phoneBindVisible" @bound="onPhoneBound" />
        <el-dialog
            v-model="passwordVisible"
            title="修改登录密码"
            width="min(450px, 92vw)"
            class="security-dialog"
            :close-on-click-modal="false"
            :close-on-press-escape="!passwordBusy"
            :show-close="!passwordBusy"
            @closed="resetPasswordForm"
        >
            <p class="dialog-description">修改后需要重新登录，请妥善保管新密码。</p>
            <el-form label-position="top" @submit.prevent="submitPassword">
                <el-form-item label="当前密码"
                    ><el-input
                        v-model="passwordForm.currentPassword"
                        type="password"
                        show-password
                        autocomplete="current-password"
                        :disabled="passwordBusy"
                /></el-form-item>
                <el-form-item label="新密码"
                    ><el-input
                        v-model="passwordForm.newPassword"
                        type="password"
                        show-password
                        autocomplete="new-password"
                        placeholder="6至20位，建议组合字母、数字与符号"
                        maxlength="20"
                        :disabled="passwordBusy"
                /></el-form-item>
                <el-form-item label="确认新密码"
                    ><el-input
                        v-model="passwordForm.confirmation"
                        type="password"
                        show-password
                        autocomplete="new-password"
                        maxlength="20"
                        :disabled="passwordBusy"
                /></el-form-item>
                <p v-if="passwordError" class="bind-error" role="alert">{{ passwordError }}</p>
                <router-link class="recovery-link" to="/forgot-password"
                    >忘记当前密码？通过手机号找回</router-link
                >
            </el-form>
            <template #footer
                ><el-button :disabled="passwordBusy" @click="passwordVisible = false"
                    >取消</el-button
                ><el-button type="primary" :loading="passwordBusy" @click="submitPassword"
                    >确认修改</el-button
                ></template
            >
        </el-dialog>
        <el-dialog
            class="security-dialog"
            v-model="bindVisible"
            title="绑定邮箱"
            width="min(480px, 92vw)"
            :close-on-click-modal="false"
            :close-on-press-escape="!busy"
            :show-close="!busy"
            @closed="resetBind"
        >
            <el-form label-position="top" @submit.prevent>
                <template v-if="!requestId">
                    <el-alert
                        title="当前为演示模式，验证码请在服务端日志中查看。"
                        type="info"
                        :closable="false"
                    />
                    <el-form-item label="当前密码">
                        <el-input
                            v-model="bindForm.currentPassword"
                            type="password"
                            show-password
                            autocomplete="current-password"
                            :disabled="busy"
                            maxlength="72"
                        />
                    </el-form-item>
                    <el-form-item label="邮箱地址">
                        <el-input
                            v-model="bindForm.email"
                            type="email"
                            autocomplete="email"
                            maxlength="100"
                            :disabled="busy"
                        />
                    </el-form-item>
                </template>
                <template v-else>
                    <p>
                        绑定邮箱：{{
                            pendingMaskedEmail
                        }}。验证码5分钟内有效。演示模式请在服务端日志查看。
                    </p>
                    <el-form-item label="邮箱验证码">
                        <el-input
                            v-model="bindForm.code"
                            inputmode="numeric"
                            autocomplete="one-time-code"
                            maxlength="6"
                            :disabled="busy"
                        />
                    </el-form-item>
                </template>
                <p v-if="bindError" role="alert" class="bind-error">{{ bindError }}</p>
            </el-form>
            <template #footer>
                <el-button :disabled="busy" @click="bindVisible = false">取消</el-button>
                <el-button v-if="requestId" :disabled="busy" @click="restartBind"
                    >修改邮箱 / 重新获取</el-button
                >
                <el-button
                    type="primary"
                    :loading="busy"
                    @click="requestId ? confirmBind() : requestBind()"
                >
                    {{ requestId ? '确认绑定' : '下一步' }}
                </el-button>
            </template>
        </el-dialog>
    </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
    getUserInfo,
    requestEmailBind,
    confirmEmailBind,
    changePassword,
    clearAuth,
    cachedAccounts,
    tokenClaims
} from '../api/user'
import { Lock, Message, Iphone } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import PhoneBindDialog from '../components/PhoneBindDialog.vue'

const router = useRouter()
const passwordVisible = ref(false)
const passwordBusy = ref(false)
const passwordError = ref('')
const passwordForm = reactive({ currentPassword: '', newPassword: '', confirmation: '' })
function resetPasswordForm() {
    passwordForm.currentPassword = ''
    passwordForm.newPassword = ''
    passwordForm.confirmation = ''
    passwordError.value = ''
}
function openPassword() {
    resetPasswordForm()
    passwordVisible.value = true
}
async function submitPassword() {
    if (passwordBusy.value) return
    if (!passwordForm.currentPassword) {
        passwordError.value = '请输入当前密码'
        return
    }
    if (
        passwordForm.newPassword.length < 6 ||
        passwordForm.newPassword.length > 20 ||
        !passwordForm.newPassword.trim()
    ) {
        passwordError.value = '新密码须为6至20位'
        return
    }
    if (passwordForm.newPassword !== passwordForm.confirmation) {
        passwordError.value = '两次新密码输入不一致'
        return
    }
    passwordBusy.value = true
    passwordError.value = ''
    try {
        const result = await changePassword({
            currentPassword: passwordForm.currentPassword,
            newPassword: passwordForm.newPassword
        })
        if (!result?.success) throw new Error(result?.message || '修改失败')
        const id = tokenClaims(localStorage.getItem('token') || '').userId
        localStorage.setItem(
            'loginAccounts',
            JSON.stringify(
                cachedAccounts().map((account) =>
                    String(account.userId) === String(id)
                        ? { ...account, token: '', refreshToken: '', tokenExpireAt: 0 }
                        : account
                )
            )
        )
        clearAuth()
        passwordVisible.value = false
        ElMessage.success('密码修改成功，请重新登录')
        await router.push('/login')
    } catch (error) {
        passwordError.value =
            error.response?.data?.message || error.message || '修改失败，请稍后重试'
    } finally {
        passwordBusy.value = false
    }
}
const loading = ref(true)
const loadError = ref(false)
const account = reactive({
    emailBound: false,
    maskedEmail: null,
    phoneBound: null,
    maskedPhone: null
})

const phoneBindVisible = ref(false)
function onPhoneBound(info) {
    account.phoneBound = info.phoneBound
    account.maskedPhone = info.maskedPhone
}

const loadUserInfo = async () => {
    loading.value = true
    loadError.value = false
    try {
        const res = await getUserInfo()
        if (!res?.success || typeof res?.data?.emailBound !== 'boolean') {
            throw new Error('邮箱状态不可用')
        }
        account.emailBound = res.data.emailBound
        account.maskedEmail = res.data.maskedEmail
        account.phoneBound = typeof res.data.phoneBound === 'boolean' ? res.data.phoneBound : null
        account.maskedPhone = res.data.maskedPhone
        return true
    } catch {
        loadError.value = true
        return false
    } finally {
        loading.value = false
    }
}

const bindVisible = ref(false)
const busy = ref(false)
const requestId = ref('')
const bindError = ref('')
const pendingMaskedEmail = ref('')
const bindForm = reactive({ currentPassword: '', email: '', code: '' })
const resetBind = () => {
    bindForm.currentPassword = ''
    bindForm.email = ''
    bindForm.code = ''
    requestId.value = ''
    pendingMaskedEmail.value = ''
    bindError.value = ''
}
const openBind = () => {
    resetBind()
    bindVisible.value = true
}
const restartBind = () => {
    resetBind()
}

const resolveErrorMessage = (error, fallback) =>
    error?.response?.data?.message || error?.message || fallback
const requestBind = async () => {
    if (!bindForm.currentPassword || !bindForm.email.trim()) {
        bindError.value = '请输入当前密码和邮箱地址'
        return
    }
    busy.value = true
    bindError.value = ''
    try {
        const res = await requestEmailBind({
            currentPassword: bindForm.currentPassword,
            email: bindForm.email.trim()
        })
        if (!res?.success || !res?.data?.requestId) {
            throw new Error(res?.message || '生成验证码失败')
        }
        requestId.value = res.data.requestId
        const email = bindForm.email.trim()
        const at = email.lastIndexOf('@')
        pendingMaskedEmail.value = (at > 1 ? email.slice(0, 1) : '') + '***' + email.slice(at)
        bindForm.email = ''
        ElMessage.success('验证申请已创建，请在服务端日志查看验证码')
    } catch (error) {
        bindError.value = resolveErrorMessage(error, '生成验证码失败，请稍后再试')
    } finally {
        bindForm.currentPassword = ''
        busy.value = false
    }
}
const confirmBind = async () => {
    if (!/^[0-9]{6}$/.test(bindForm.code)) {
        bindError.value = '请输入6位数字验证码'
        return
    }
    busy.value = true
    bindError.value = ''
    try {
        const res = await confirmEmailBind({ requestId: requestId.value, code: bindForm.code })
        if (res?.success !== true) {
            bindError.value = res?.message || '绑定接口未返回成功结果'
            return
        }
        bindVisible.value = false
        ElMessage.success('邮箱信息已保存（演示模式）')

        const refreshed = await loadUserInfo()
        if (!refreshed) {
            ElMessage.warning('邮箱已绑定，但用户信息刷新失败，请稍后刷新')
        }
    } catch (error) {
        bindError.value = resolveErrorMessage(error, '暂时无法确认绑定结果，请稍后刷新')
    } finally {
        busy.value = false
    }
}

onMounted(loadUserInfo)
</script>

<style scoped>
.page-description {
    max-width: 1100px;
    margin: -12px auto 30px;
    color: #9097a3;
    font-size: 13px;
}
.security-row {
    display: flex;
    align-items: center;
    gap: 20px;
    padding: 28px 0;
    border-bottom: 1px solid #f0f2f5;
}
.security-row:last-child {
    border-bottom: 0;
    padding-bottom: 10px;
}
.security-icon {
    width: 48px;
    height: 48px;
    padding: 13px;
    box-sizing: border-box;
    border-radius: 14px;
    color: #64885a;
    background: #eff5e9;
    flex-shrink: 0;
}
.mail-icon {
    color: #6287af;
    background: #edf4fb;
}
.security-detail {
    flex: 1;
    min-width: 0;
}
.security-detail strong {
    font-size: 15px;
    color: #303b49;
}
.security-detail .hint {
    margin: 9px 0 0;
    font-size: 13px;
}
.security-action {
    min-width: 100px;
    border-radius: 8px;
}
.demo-note {
    font-size: 11px;
    color: #a3a8b0;
    margin: 6px 0 0;
}
.dialog-description {
    color: #8893a1;
    font-size: 13px;
    margin: 0 0 22px;
}
.recovery-link {
    color: #718b5c;
    font-size: 12px;
    text-decoration: none;
}
:global(.security-dialog) {
    border-radius: 16px;
    padding: 26px;
}
:deep(.security-dialog .el-input__wrapper) {
    min-height: 38px;
    border-radius: 8px;
}
:deep(.security-dialog .el-alert) {
    margin-bottom: 22px;
}
@media (max-width: 650px) {
    .settings {
        padding: 25px 20px 120px !important;
    }
    .security-card {
        padding: 20px !important;
    }
    .security-row {
        gap: 12px;
        flex-wrap: wrap;
    }
    .security-action {
        margin-left: auto;
    }
}

.bind-error {
    color: #c45656;
}

.settings {
    min-height: 100%;
    padding: 40px 60px 130px;
    box-sizing: border-box;
    background: linear-gradient(to bottom, #f5f7fa, #fff 450px);
}

.back {
    border: 0;
    background: transparent;
    padding: 0;
    margin-bottom: 20px;
    color: #606266;
    cursor: pointer;
    font: inherit;
}

.back:hover {
    color: #409eff;
}

h2,
.security-card {
    max-width: 1100px;
    margin: 0 auto 25px;
}

.security-card {
    background: #fff;
    border: 1px solid #ebeef5;
    border-radius: 12px;
    padding: 28px;
    min-height: 150px;
}

h3 {
    margin: 0 0 24px;
    font-size: 18px;
}

.email-row,
.email-heading {
    display: flex;
    align-items: center;
    gap: 14px;
}

.email-row {
    justify-content: space-between;
    flex-wrap: wrap;
    gap: 24px;
}

.email-detail {
    min-width: 0;
}

.email-address {
    overflow-wrap: anywhere;
    color: #303133;
}

.hint {
    color: #909399;
    font-size: 13px;
    line-height: 1.6;
}

.email-action {
    display: flex;
    flex-direction: column;
    align-items: flex-start;
    gap: 8px;
}

@media (max-width: 640px) {
    .settings {
        padding: 24px 16px 130px;
    }

    .security-card {
        padding: 20px;
    }
}
</style>
