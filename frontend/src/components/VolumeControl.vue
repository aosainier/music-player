<template>
    <div
        class="volume-control"
        @mouseenter="opened = true"
        @mouseleave="leave"
        @focusin="opened = true"
        @focusout="onBlur"
        @keydown.esc="opened = false"
    >
        <button
            class="volume-button"
            type="button"
            :aria-label="silent ? '取消静音' : '静音'"
            :title="silent ? '取消静音' : '点击静音'"
            @click="toggleMute"
        >
            <svg
                width="23"
                height="23"
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                stroke-width="1.7"
                stroke-linecap="round"
                stroke-linejoin="round"
                aria-hidden="true"
            >
                <path d="M11 4 5.5 8H2v8h3.5L11 20Z" />
                <path v-if="silent" d="m16 9 5 6m0-6-5 6" />
                <template v-else>
                    <path d="M15 8a6 6 0 0 1 0 8" />
                    <path v-if="percent > 50" d="M18 5a10 10 0 0 1 0 14" />
                </template>
            </svg>
        </button>
        <div v-show="opened" class="volume-popup" @pointerdown="dragging = true">
            <el-slider
                :model-value="percent"
                vertical
                height="112px"
                :show-tooltip="false"
                :min="0"
                :max="100"
                aria-label="音量"
                @update:model-value="changeVolume"
            />
            <span class="volume-percent">{{ percent }}%</span>
        </div>
    </div>
</template>
<script setup>
import { ref, computed, onMounted, onUnmounted } from 'vue'
import { player, setVolume, setMuted } from '../utils/player'
const opened = ref(false)
const dragging = ref(false)
const silent = computed(() => player.isMuted || player.volume === 0)
const percent = computed(() => (silent.value ? 0 : Math.round(player.volume * 100)))
let lastVolume = 1
function changeVolume(value) {
    setVolume(Number(value) / 100)
    setMuted(value === 0)
}
function toggleMute() {
    if (silent.value) {
        if (player.volume === 0) setVolume(lastVolume)
        setMuted(false)
    } else {
        lastVolume = player.volume
        setMuted(true)
    }
}
function leave() {
    if (!dragging.value) opened.value = false
}
function onBlur(event) {
    if (!event.currentTarget.contains(event.relatedTarget)) opened.value = false
}
function release() {
    dragging.value = false
}
onMounted(() => window.addEventListener('pointerup', release))
onUnmounted(() => window.removeEventListener('pointerup', release))
</script>
<style scoped>
.volume-control {
    position: relative;
    display: inline-flex;
    align-items: center;
    justify-content: center;
}
.volume-button {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    width: 30px;
    height: 32px;
    padding: 0;
    border: 0;
    background: transparent;
    color: #bfc2c3;
    cursor: pointer;
}
.volume-button:hover {
    color: #fff;
}
.volume-button:focus-visible {
    outline: 2px solid #aaa;
    border-radius: 5px;
}
.volume-popup {
    position: absolute;
    bottom: 100%;
    left: 50%;
    transform: translateX(-50%);
    width: 54px;
    padding: 20px 0 12px;
    border-radius: 9px;
    background: #424248;
    box-shadow: 0 6px 25px #0003;
    display: flex;
    flex-direction: column;
    align-items: center;
    gap: 10px;
    z-index: 50;
    --el-color-primary: #ff3759;
    --el-slider-button-size: 14px;
}
.volume-popup::after {
    content: '';
    position: absolute;
    bottom: -6px;
    border-width: 6px 6px 0;
    border-style: solid;
    border-color: #424248 transparent transparent;
}
.volume-popup :deep(.el-slider) {
    --el-slider-main-bg-color: #ff3759;
    --el-slider-runway-bg-color: #6a6a70;
    --el-slider-button-size: 14px;
}
.volume-popup :deep(.el-slider__button) {
    border: 0;
    background: #fff;
}
.volume-percent {
    color: #f0f0f0;
    font-size: 12px;
    line-height: 1.5;
    font-variant-numeric: tabular-nums;
}
</style>
