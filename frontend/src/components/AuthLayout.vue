<template>
    <div class="auth-page">
        <header class="topbar">
            <router-link class="brand" :to="authLink('/login')" aria-label="返回登录首页">
                <svg class="brand-icon" viewBox="0 0 28 28" fill="none" aria-hidden="true">
                    <circle cx="13" cy="14" r="9.5" stroke="currentColor" stroke-width="1.6" />
                    <circle cx="13" cy="14" r="3" stroke="currentColor" stroke-width="1.5" />
                    <path
                        d="M13 7.5a6.5 6.5 0 0 1 6.5 6.5"
                        stroke="currentColor"
                        stroke-width="1.2"
                        opacity="0.65"
                    />
                    <path
                        d="M22.5 11v6M25 9v10M27.5 12.5v3"
                        stroke="#2f593f"
                        stroke-width="1.5"
                        stroke-linecap="round"
                    />
                </svg>
                <span class="brand-text">{{ brandName }}</span>
            </router-link>

            <div class="live-pill" aria-live="polite">
                <span class="live-dot" aria-hidden="true"></span>
                <span>{{ liveStatusText }}</span>
            </div>
        </header>

        <main class="main-shell">
            <section
                ref="heroRef"
                class="hero-stage"
                aria-label="精选热榜"
                @pointermove="handleHeroPointerMove"
                @pointerleave="handleHeroPointerLeave"
            >
                <canvas ref="waveCanvas" class="wave-canvas" aria-hidden="true"></canvas>

                <div class="hero-content">
                    <h1 class="hero-title">
                        让生活，有自己的<span class="title-accent">旋律。</span>
                    </h1>

                    <div
                        class="cover-trio"
                        @mouseenter="isHoveringCarousel = true"
                        @mouseleave="isHoveringCarousel = false"
                    >
                        <button
                            v-for="(track, idx) in tracks"
                            :key="track.id"
                            type="button"
                            class="cover-card"
                            :class="getSlotClass(idx)"
                            :aria-label="`切换至 ${track.title}`"
                            @click="activeIndex = idx"
                        >
                            <img
                                :src="track.cover || track.fallbackCover"
                                :alt="track.title"
                                class="cover-img"
                                @error="handleTrackCoverError($event, track)"
                            />
                        </button>
                    </div>

                    <div v-if="currentTrack" class="track-meta">
                        <span class="track-caption">
                            {{ currentTrack.title }} · {{ currentTrack.badge }}
                        </span>
                        <span class="eq-bars" aria-hidden="true">
                            <i></i><i></i><i></i><i></i><i></i>
                        </span>
                    </div>

                    <div class="carousel-dots" role="tablist" aria-label="热榜封面切换">
                        <button
                            v-for="(track, idx) in tracks"
                            :key="`dot-${track.id}`"
                            type="button"
                            role="tab"
                            class="dot-btn"
                            :class="{ 'is-active': idx === activeIndex }"
                            :aria-selected="idx === activeIndex"
                            :aria-label="`第 ${idx + 1} 首：${track.title}`"
                            @click="activeIndex = idx"
                        ></button>
                    </div>
                </div>
            </section>

            <section class="auth-stage">
                <div class="auth-card">
                    <div class="auth-header">
                        <h2 class="auth-title">{{ title }}</h2>
                        <p v-if="subtitle" class="auth-subtitle">{{ subtitle }}</p>
                    </div>

                    <div v-if="showAuthTabs" class="tab-track" role="tablist" aria-label="登录方式">
                        <span
                            class="tab-indicator"
                            :style="{
                                transform:
                                    authTab === 'phone' ? 'translateX(100%)' : 'translateX(0)'
                            }"
                        ></span>
                        <button
                            type="button"
                            role="tab"
                            class="tab-btn"
                            :class="{ 'is-active': authTab === 'password' }"
                            :aria-selected="authTab === 'password'"
                            @click="switchAuthTab('password')"
                        >
                            账号密码
                        </button>
                        <button
                            type="button"
                            role="tab"
                            class="tab-btn"
                            :class="{ 'is-active': authTab === 'phone' }"
                            :aria-selected="authTab === 'phone'"
                            @click="switchAuthTab('phone')"
                        >
                            手机号登录
                        </button>
                    </div>

                    <slot></slot>

                    <div v-if="$slots.footer" class="auth-footer">
                        <slot name="footer"></slot>
                    </div>
                </div>
            </section>
        </main>
    </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { getRankList, getRanking } from '../api/song'
import sceneCover from '../assets/annual-story/scene-cover.jpg'
import sceneSong from '../assets/annual-story/scene-song.jpg'
import sceneArtist from '../assets/annual-story/scene-artist.jpg'

const props = defineProps({
    title: {
        type: String,
        default: ''
    },
    subtitle: {
        type: String,
        default: ''
    },
    authTab: {
        type: String,
        default: ''
    },
    brandName: {
        type: String,
        default: 'AOSA // SOUND'
    }
})

const route = useRoute()
const router = useRouter()

const defaultTracks = [
    {
        id: 'default-1',
        title: '夜航星',
        badge: '热榜 No.1',
        cover: sceneCover,
        fallbackCover: sceneCover
    },
    {
        id: 'default-2',
        title: '落日唱盘',
        badge: '热榜 No.2',
        cover: sceneSong,
        fallbackCover: sceneSong
    },
    {
        id: 'default-3',
        title: '晚风现场',
        badge: '热榜 No.3',
        cover: sceneArtist,
        fallbackCover: sceneArtist
    }
]

const tracks = ref(defaultTracks.map((item) => ({ ...item })))
const activeIndex = ref(0)
const isHoveringCarousel = ref(false)
let carouselTimer = null
let rankController = null

const currentTrack = computed(() => tracks.value[activeIndex.value] || tracks.value[0])
const showAuthTabs = computed(() => props.authTab === 'password' || props.authTab === 'phone')

const roomCode = computed(() => (typeof route.query.room === 'string' ? route.query.room.trim() : ''))
const liveStatusText = computed(() =>
    roomCode.value ? `邀请加入 · 一起听房间 ${roomCode.value}` : '一起听 · 实时声场在线'
)

function authLink(path) {
    return roomCode.value ? { path, query: { room: roomCode.value } } : { path }
}

function switchAuthTab(tab) {
    if (tab === props.authTab) return
    const targetPath = tab === 'phone' ? '/phone-login' : '/login'
    router.push({ path: targetPath, query: { ...route.query } })
}

function handleTrackCoverError(event, track) {
    const img = event?.target
    if (!img || img.dataset.fallbackApplied) return
    img.dataset.fallbackApplied = '1'
    img.src = track.fallbackCover
}

function getSlotClass(index) {
    const len = tracks.value.length
    if (len === 0) return ''
    const diff = (index - activeIndex.value + len) % len
    if (diff === 0) return 'is-center'
    if (diff === 1) return 'is-right'
    return 'is-left'
}

function startCarousel() {
    stopCarousel()
    if (tracks.value.length <= 1) return
    carouselTimer = setInterval(() => {
        if (!isHoveringCarousel.value) {
            activeIndex.value = (activeIndex.value + 1) % tracks.value.length
        }
    }, 5200)
}

function stopCarousel() {
    if (carouselTimer) {
        clearInterval(carouselTimer)
        carouselTimer = null
    }
}

async function loadTopTracks() {
    rankController?.abort()
    rankController = new AbortController()
    try {
        let list = await getRankList('day', { limit: 3, signal: rankController.signal })
        if (!Array.isArray(list) || list.length === 0) {
            list = await getRanking()
        }
        if (!Array.isArray(list) || list.length === 0) return
        tracks.value = defaultTracks.map((fallback, idx) => {
            const song = list[idx]
            if (!song) return { ...fallback }
            return {
                id: song.id ?? fallback.id,
                title: song.name || fallback.title,
                badge: `热榜 No.${idx + 1}`,
                cover: song.cover || fallback.cover,
                fallbackCover: fallback.fallbackCover
            }
        })
    } catch {
        // 登录页允许离线或匿名降级，静默保留精选占位封面
    }
}

// 轻量化 Canvas 声波丝线
const waveCanvas = ref(null)
const heroRef = ref(null)
let rafId = null
let waveCtx = null
let canvasWidth = 0
let canvasHeight = 0
let reducedMotion = false

const pointer = {
    targetY: 0.5,
    currentY: 0.5,
    targetAmp: 1,
    currentAmp: 1
}

const threadConfigs = [
    { amp: 24, freq: 0.0048, speed: 0.00055, phase: 0.0, yOffset: -24, alpha: 0.22, width: 1.25 },
    { amp: 28, freq: 0.0044, speed: 0.00048, phase: 0.8, yOffset: -14, alpha: 0.16, width: 1.0 },
    { amp: 20, freq: 0.0052, speed: 0.00062, phase: 1.7, yOffset: -4, alpha: 0.14, width: 0.9 },
    { amp: 32, freq: 0.0041, speed: 0.00042, phase: 2.5, yOffset: 6, alpha: 0.2, width: 1.15 },
    { amp: 22, freq: 0.0056, speed: 0.00058, phase: 3.3, yOffset: 16, alpha: 0.13, width: 0.9 },
    { amp: 26, freq: 0.0047, speed: 0.0005, phase: 4.1, yOffset: 24, alpha: 0.15, width: 0.95 },
    { amp: 18, freq: 0.0061, speed: 0.00066, phase: 5.0, yOffset: 34, alpha: 0.11, width: 0.8 }
]

function resizeCanvas() {
    const canvas = waveCanvas.value
    const host = heroRef.value
    if (!canvas || !host) return
    const rect = host.getBoundingClientRect()
    const dpr = Math.min(window.devicePixelRatio || 1, 2)
    canvasWidth = Math.max(1, rect.width)
    canvasHeight = Math.max(1, rect.height)
    canvas.width = Math.round(canvasWidth * dpr)
    canvas.height = Math.round(canvasHeight * dpr)
    waveCtx = canvas.getContext('2d')
    if (waveCtx) {
        waveCtx.setTransform(dpr, 0, 0, dpr, 0, 0)
    }
}

function drawWaves(time = 0) {
    if (!waveCtx || !canvasWidth || !canvasHeight) return
    waveCtx.clearRect(0, 0, canvasWidth, canvasHeight)

    pointer.currentY += (pointer.targetY - pointer.currentY) * 0.04
    pointer.currentAmp += (pointer.targetAmp - pointer.currentAmp) * 0.05

    const baseY = canvasHeight * 0.56 + (pointer.currentY - 0.5) * 26

    for (const cfg of threadConfigs) {
        waveCtx.beginPath()
        const step = 8
        for (let x = 0; x <= canvasWidth + step; x += step) {
            const progress = x / canvasWidth
            const envelope = Math.sin(progress * Math.PI)
            const primary =
                Math.sin(x * cfg.freq + time * cfg.speed + cfg.phase) * cfg.amp * pointer.currentAmp
            const secondary =
                Math.cos(x * cfg.freq * 1.9 - time * cfg.speed * 0.7 + cfg.phase) * (cfg.amp * 0.35)
            const y = baseY + cfg.yOffset + (primary + secondary) * (0.45 + 0.55 * envelope)
            if (x === 0) waveCtx.moveTo(x, y)
            else waveCtx.lineTo(x, y)
        }
        const gradient = waveCtx.createLinearGradient(0, 0, canvasWidth, 0)
        gradient.addColorStop(0, 'rgba(53, 102, 71, 0)')
        gradient.addColorStop(0.22, `rgba(53, 102, 71, ${cfg.alpha})`)
        gradient.addColorStop(0.5, `rgba(74, 126, 92, ${cfg.alpha * 1.15})`)
        gradient.addColorStop(0.78, `rgba(53, 102, 71, ${cfg.alpha})`)
        gradient.addColorStop(1, 'rgba(53, 102, 71, 0)')

        waveCtx.strokeStyle = gradient
        waveCtx.lineWidth = cfg.width
        waveCtx.stroke()
    }
}

function animate(time) {
    drawWaves(time)
    rafId = requestAnimationFrame(animate)
}

function handleHeroPointerMove(event) {
    const host = heroRef.value
    if (!host || reducedMotion) return
    const rect = host.getBoundingClientRect()
    pointer.targetY = (event.clientY - rect.top) / Math.max(rect.height, 1)
    pointer.targetAmp = 1.24
}

function handleHeroPointerLeave() {
    pointer.targetY = 0.5
    pointer.targetAmp = 1
}

onMounted(() => {
    reducedMotion = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches ?? false
    resizeCanvas()
    window.addEventListener('resize', resizeCanvas)
    if (reducedMotion) {
        drawWaves(1200)
    } else {
        rafId = requestAnimationFrame(animate)
        startCarousel()
    }
    loadTopTracks()
})

onBeforeUnmount(() => {
    window.removeEventListener('resize', resizeCanvas)
    if (rafId) cancelAnimationFrame(rafId)
    stopCarousel()
    rankController?.abort()
})
</script>

<style scoped>
.auth-page {
    --bg-ivory: #f6f7f3;
    --ink-primary: #1a261e;
    --ink-secondary: #5c6a61;
    --ink-muted: #7a867e;
    --brand: #2f593f;
    --brand-hover: #254832;
    --brand-accent: #356647;
    --surface-card: rgba(255, 255, 255, 0.92);
    --surface-track: #eef1ec;
    --border-subtle: rgba(25, 40, 30, 0.08);
    --border-input: #dfe5dc;

    --el-color-primary: #2f593f;
    --el-color-primary-light-3: #467357;
    --el-border-color: #dfe5dc;
    --el-text-color-regular: #1a261e;
    --el-text-color-placeholder: #9ba59e;
    --el-fill-color-blank: #fafbf9;
    --el-color-danger: #c24136;

    min-height: 100svh;
    width: 100%;
    box-sizing: border-box;
    display: flex;
    flex-direction: column;
    position: relative;
    overflow-x: hidden;
    color: var(--ink-primary);
    font-family: -apple-system, BlinkMacSystemFont, 'PingFang SC', 'Hiragino Sans GB', 'Microsoft YaHei',
        sans-serif;
    background:
        radial-gradient(circle at 86% 24%, rgba(214, 232, 214, 0.56) 0%, transparent 46%),
        radial-gradient(circle at 12% 84%, rgba(226, 238, 224, 0.52) 0%, transparent 44%),
        var(--bg-ivory);
}

.topbar {
    height: 68px;
    padding: 0 36px;
    display: flex;
    align-items: center;
    justify-content: space-between;
    border-bottom: 1px solid rgba(25, 40, 30, 0.06);
    position: relative;
    z-index: 3;
}

.brand {
    display: inline-flex;
    align-items: center;
    gap: 10px;
    text-decoration: none;
    color: #1d2921;
}

.brand-icon {
    width: 26px;
    height: 26px;
}

.brand-text {
    font-size: 15px;
    font-weight: 700;
    letter-spacing: 0.14em;
}

.live-pill {
    display: inline-flex;
    align-items: center;
    gap: 8px;
    height: 34px;
    padding: 0 14px;
    border-radius: 999px;
    font-size: 13px;
    color: #2c3a31;
    background: rgba(255, 255, 255, 0.78);
    border: 1px solid var(--border-subtle);
    backdrop-filter: blur(10px);
    box-shadow: 0 4px 14px rgba(25, 40, 30, 0.04);
}

.live-dot {
    width: 7px;
    height: 7px;
    border-radius: 50%;
    background: #36a463;
    box-shadow: 0 0 0 3px rgba(54, 164, 99, 0.16);
    animation: pulseDot 2.2s ease-in-out infinite;
}

@keyframes pulseDot {
    0%,
    100% {
        box-shadow: 0 0 0 3px rgba(54, 164, 99, 0.16);
    }
    50% {
        box-shadow: 0 0 0 6px rgba(54, 164, 99, 0.06);
    }
}

.main-shell {
    flex: 1;
    width: 100%;
    max-width: 1280px;
    margin: 0 auto;
    padding: 32px 36px 48px;
    box-sizing: border-box;
    display: grid;
    grid-template-columns: minmax(0, 1.32fr) minmax(360px, 0.88fr);
    align-items: center;
    gap: 48px;
}

.hero-stage {
    position: relative;
    min-height: 500px;
    display: flex;
    align-items: center;
    justify-content: center;
}

.wave-canvas {
    position: absolute;
    inset: 0 -24px;
    width: calc(100% + 48px);
    height: 100%;
    pointer-events: none;
    z-index: 0;
}

.hero-content {
    position: relative;
    z-index: 1;
    width: 100%;
    display: flex;
    flex-direction: column;
    align-items: center;
}

.hero-title {
    margin: 0 0 36px;
    font-size: clamp(28px, 3vw, 38px);
    font-weight: 700;
    letter-spacing: 0.01em;
    color: var(--ink-primary);
    text-align: center;
}

.title-accent {
    color: var(--brand-accent);
}

.cover-trio {
    position: relative;
    width: 100%;
    max-width: 560px;
    height: 292px;
    perspective: 1100px;
}

.cover-card {
    position: absolute;
    top: 50%;
    left: 50%;
    width: 268px;
    height: 268px;
    padding: 0;
    border: 1px solid rgba(25, 40, 30, 0.1);
    border-radius: 16px;
    overflow: hidden;
    cursor: pointer;
    background: #d5ded4;
    transition:
        transform 0.65s cubic-bezier(0.22, 1, 0.36, 1),
        opacity 0.5s ease,
        box-shadow 0.5s ease,
        filter 0.5s ease;
}

.cover-card:focus-visible {
    outline: 2px solid var(--brand);
    outline-offset: 4px;
}

.cover-card.is-center {
    z-index: 3;
    transform: translate(-50%, -50%) translateZ(0) scale(1);
    opacity: 1;
    box-shadow:
        0 24px 48px -18px rgba(24, 42, 30, 0.28),
        0 6px 16px rgba(24, 42, 30, 0.08);
}

.cover-card.is-left {
    z-index: 1;
    transform: translate(-106%, -50%) rotateY(16deg) scale(0.8);
    opacity: 0.88;
    filter: saturate(0.92);
    box-shadow: 0 18px 34px -16px rgba(20, 32, 24, 0.24);
}

.cover-card.is-right {
    z-index: 1;
    transform: translate(6%, -50%) rotateY(-16deg) scale(0.8);
    opacity: 0.88;
    filter: saturate(0.92);
    box-shadow: 0 18px 34px -16px rgba(20, 32, 24, 0.24);
}

.cover-card.is-left:hover {
    transform: translate(-102%, -50%) rotateY(11deg) scale(0.84);
    opacity: 0.96;
}

.cover-card.is-right:hover {
    transform: translate(2%, -50%) rotateY(-11deg) scale(0.84);
    opacity: 0.96;
}

.cover-img {
    width: 100%;
    height: 100%;
    display: block;
    object-fit: cover;
}

.track-meta {
    margin-top: 22px;
    display: inline-flex;
    align-items: center;
    gap: 24px;
    max-width: 100%;
}

.track-caption {
    font-size: 15px;
    font-weight: 500;
    color: #243229;
    letter-spacing: 0.02em;
    max-width: 300px;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
}

.eq-bars {
    display: inline-flex;
    align-items: flex-end;
    gap: 3px;
    height: 15px;
    flex-shrink: 0;
}

.eq-bars i {
    display: block;
    width: 2.5px;
    border-radius: 99px;
    background: var(--brand-accent);
    animation: eqBounce 1.15s ease-in-out infinite;
}

.eq-bars i:nth-child(1) {
    height: 6px;
    animation-delay: 0s;
}
.eq-bars i:nth-child(2) {
    height: 14px;
    animation-delay: 0.2s;
}
.eq-bars i:nth-child(3) {
    height: 10px;
    animation-delay: 0.4s;
}
.eq-bars i:nth-child(4) {
    height: 13px;
    animation-delay: 0.15s;
}
.eq-bars i:nth-child(5) {
    height: 7px;
    animation-delay: 0.35s;
}

@keyframes eqBounce {
    0%,
    100% {
        transform: scaleY(0.55);
        opacity: 0.72;
    }
    50% {
        transform: scaleY(1);
        opacity: 1;
    }
}

.carousel-dots {
    margin-top: 18px;
    display: flex;
    align-items: center;
    gap: 10px;
}

.dot-btn {
    width: 8px;
    height: 8px;
    padding: 0;
    border-radius: 50%;
    border: 1.5px solid #96a49a;
    background: transparent;
    cursor: pointer;
    transition: all 0.25s ease;
}

.dot-btn.is-active {
    border-color: var(--brand);
    background: var(--brand);
    transform: scale(1.12);
}

.auth-stage {
    display: flex;
    justify-content: center;
}

.auth-card {
    width: 100%;
    max-width: 400px;
    padding: 40px 34px 34px;
    box-sizing: border-box;
    border-radius: 22px;
    background: var(--surface-card);
    border: 1px solid var(--border-subtle);
    backdrop-filter: blur(18px);
    box-shadow:
        0 24px 60px -24px rgba(25, 42, 30, 0.16),
        0 4px 16px rgba(25, 42, 30, 0.04);
}

.auth-header {
    text-align: center;
    margin-bottom: 24px;
}

.auth-title {
    margin: 0;
    font-size: 26px;
    font-weight: 700;
    color: var(--ink-primary);
}

.auth-subtitle {
    margin: 8px 0 0;
    font-size: 13.5px;
    color: var(--ink-muted);
    line-height: 1.6;
}

.tab-track {
    position: relative;
    display: grid;
    grid-template-columns: 1fr 1fr;
    padding: 4px;
    margin-bottom: 24px;
    border-radius: 999px;
    background: var(--surface-track);
}

.tab-indicator {
    position: absolute;
    top: 4px;
    left: 4px;
    width: calc(50% - 4px);
    height: calc(100% - 8px);
    border-radius: 999px;
    background: #ffffff;
    box-shadow: 0 2px 8px rgba(25, 40, 30, 0.08);
    transition: transform 0.28s cubic-bezier(0.22, 1, 0.36, 1);
}

.tab-btn {
    position: relative;
    z-index: 1;
    height: 34px;
    border: none;
    background: transparent;
    font-size: 13.5px;
    font-weight: 500;
    color: var(--ink-secondary);
    cursor: pointer;
    transition: color 0.2s ease;
}

.tab-btn.is-active {
    color: var(--ink-primary);
    font-weight: 600;
}

.auth-card :deep(.el-form-item) {
    margin-bottom: 16px;
}

.auth-card :deep(.el-input__wrapper) {
    height: 46px;
    box-sizing: border-box;
    padding: 0 14px;
    border-radius: 12px;
    background: #fafbf9;
    box-shadow: 0 0 0 1px var(--border-input) inset;
    transition:
        box-shadow 0.2s ease,
        background-color 0.2s ease;
}

.auth-card :deep(.el-input__wrapper.is-focus) {
    background: #ffffff;
    box-shadow:
        0 0 0 1px var(--brand) inset,
        0 0 0 3px rgba(47, 89, 63, 0.12);
}

.auth-card :deep(.el-input__inner) {
    color: var(--ink-primary);
    font-size: 14px;
}

.auth-card :deep(.el-input__prefix) {
    color: #8b968e;
}

.auth-card :deep(.el-input-group__append) {
    padding: 0 6px;
    border-radius: 0 12px 12px 0;
    background: #f2f5f0;
    border: 0;
    box-shadow: 0 0 0 1px var(--border-input) inset;
}

.auth-card :deep(.code-button) {
    height: 36px;
    padding: 0 10px;
    border: none;
    background: transparent;
    color: var(--brand);
    font-size: 12.5px;
    font-weight: 600;
}

.auth-card :deep(.code-button:hover) {
    color: var(--brand-hover);
    background: transparent;
}

.auth-card :deep(.code-button.is-disabled) {
    color: var(--ink-muted);
}

.auth-card :deep(.auth-button) {
    width: 100%;
    height: 46px;
    margin-top: 4px;
    border: 0;
    border-radius: 12px;
    background: var(--brand);
    color: #ffffff;
    font-size: 15px;
    font-weight: 600;
    letter-spacing: 0.08em;
    box-shadow: 0 12px 24px -10px rgba(47, 89, 63, 0.48);
    transition:
        background-color 0.2s ease,
        transform 0.15s ease,
        box-shadow 0.2s ease;
}

.auth-card :deep(.auth-button:hover) {
    background: var(--brand-hover);
    box-shadow: 0 14px 28px -10px rgba(47, 89, 63, 0.56);
    transform: none;
}

.auth-card :deep(.auth-button:active) {
    transform: translateY(1px);
}

.auth-card :deep(.el-form-item__error) {
    font-size: 11.5px;
    padding-top: 3px;
}

.auth-footer {
    margin-top: 20px;
    text-align: center;
    font-size: 13px;
    color: var(--ink-muted);
}

.auth-footer :deep(span) {
    color: var(--brand);
    font-weight: 600;
    cursor: pointer;
    margin-left: 4px;
}

.auth-footer :deep(span:hover) {
    text-decoration: underline;
}

@media (max-width: 960px) {
    .topbar {
        padding: 0 20px;
    }

    .main-shell {
        grid-template-columns: 1fr;
        padding: 28px 20px 44px;
        gap: 28px;
    }

    .hero-stage {
        min-height: auto;
    }

    .hero-title {
        margin-bottom: 24px;
    }

    .cover-trio {
        height: 224px;
        max-width: 400px;
    }

    .cover-card {
        width: 196px;
        height: 196px;
    }

    .auth-card {
        padding: 32px 24px 28px;
    }
}

@media (max-width: 600px) {
    .hero-stage {
        display: none;
    }

    .main-shell {
        padding: 32px 16px 40px;
    }

    .live-pill {
        font-size: 12px;
        padding: 0 11px;
    }
}

@media (prefers-reduced-motion: reduce) {
    .live-dot,
    .eq-bars i {
        animation: none;
    }

    .cover-card,
    .tab-indicator {
        transition: none;
    }
}
</style>
