<template>
    <span
        class="user-avatar"
        :class="{ pending: loading }"
        :style="{ width: size + 'px', height: size + 'px' }"
        ><img
            v-if="!loading"
            :src="failed ? defaultAvatar : src || defaultAvatar"
            :alt="alt"
            @error="failed = true"
    /></span>
</template>
<script setup>
import { ref, watch } from 'vue'
import defaultAvatar from '../assets/default.jpg'
const props = defineProps({
    src: String,
    alt: { type: String, default: '用户头像' },
    size: { type: Number, default: 48 },
    loading: Boolean
})
const failed = ref(false)
watch(
    () => props.src,
    () => {
        failed.value = false
    }
)
</script>
<style scoped>
.user-avatar {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    flex-shrink: 0;
    border-radius: 50%;
    overflow: hidden;
    vertical-align: middle;
    background: #e8edf1;
}
.user-avatar img {
    display: block;
    width: 100%;
    height: 100%;
    object-fit: cover;
}
.pending {
    background: linear-gradient(100deg, #e8edf1, #f2f5f8, #e8edf1);
    background-size: 200% 100%;
    animation: avatar-load 1.4s ease infinite;
}
@keyframes avatar-load {
    to {
        background-position: -200% 0;
    }
}
@media (prefers-reduced-motion: reduce) {
    .pending {
        animation: none;
    }
}
</style>
