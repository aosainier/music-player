<template>
    <div class="captcha-row">
        <el-input
            :model-value="modelValue.captchaCode"
            @update:model-value="updateCode"
            placeholder="请输入图形验证码"
            maxlength="4"
        />
        <button
            type="button"
            :disabled="busy || disabled"
            @click="refresh"
            title="点击换一张"
            class="captcha-refresh"
        >
            <img v-if="image" :src="image" alt="图形验证码，点击换一张" class="captcha-image" />
            <span v-else>{{ busy ? '加载中…' : '点击加载验证码' }}</span>
        </button>
    </div>
</template>
<script setup>
import { ref, onMounted, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { getCaptcha } from '../api/user'
import { useCaptchaExpiry } from '../composables/useCaptchaExpiry'
const props = defineProps({ modelValue: { type: Object, required: true }, disabled: Boolean })
const emit = defineEmits(['update:modelValue', 'busy'])
const image = ref('')
const busy = ref(false)
const expiry = useCaptchaExpiry(() => props.disabled || busy.value, refresh)
function updateCode(captchaCode) {
    emit('update:modelValue', { ...props.modelValue, captchaCode })
}
async function refresh() {
    if (busy.value || props.disabled) return
    busy.value = true
    emit('busy', true)
    try {
        const result = await getCaptcha(props.modelValue.captchaId)
        if (!result.success) throw new Error(result.message)
        image.value = result.data.image
        expiry.renewed()
        emit('update:modelValue', { captchaId: result.data.captchaId, captchaCode: '' })
    } catch (error) {
        ElMessage.error(error.message || '验证码加载失败')
    } finally {
        busy.value = false
        emit('busy', false)
    }
}
onMounted(refresh)
watch(
    () => props.disabled,
    (disabled) => {
        if (!disabled && !image.value) refresh()
    }
)
defineExpose({ refresh: expiry.requestRefresh })
</script>

<style scoped>
.captcha-row {
    display: flex;
    gap: 12px;
    align-items: center;
    margin-bottom: 16px;
}
.captcha-row :deep(.el-input) {
    min-width: 0;
    flex: 1;
}
.captcha-refresh {
    flex-shrink: 0;
    width: 132px;
    height: 46px;
    padding: 0;
    background: #fff;
    border: 1px solid #dfe5dc;
    border-radius: 12px;
    display: flex;
    align-items: center;
    justify-content: center;
    overflow: hidden;
    cursor: pointer;
    color: #2f593f;
}
.captcha-refresh:hover {
    border-color: #2f593f;
}
.captcha-refresh:focus-visible {
    outline: 2px solid #2f593f;
    outline-offset: 2px;
}
.captcha-refresh:disabled {
    cursor: wait;
}
/* 使用原图尺寸，避免缩小字符；禁用时保持图片对比度。 */
.captcha-image {
    display: block;
    width: 130px;
    height: 44px;
    background: #fff;
}
</style>
