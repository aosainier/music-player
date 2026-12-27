<template>
    <Teleport to="body">
        <dialog
            ref="dialog"
            class="annual-story"
            :class="{ still }"
            :data-chapter="page"
            aria-label="年度听歌回顾"
            @cancel.prevent="exit"
            @mousemove="onParallax"
            @mouseleave="resetParallax"
            @touchstart.passive="start"
            @touchend="end"
            @touchcancel="touch = null"
        >
            <!-- 背景电影舞台：落日胶片插画 + 动态转场 + 氛围层 -->
            <div class="stage" aria-hidden="true" :style="parallaxStyle">
                <transition name="scene-fade">
                    <img
                        v-if="currentBackdrop"
                        :key="currentBackdrop.key"
                        :src="currentBackdrop.src"
                        :class="['scene-img', currentBackdrop.cls]"
                        :style="{ objectPosition: currentBackdrop.pos }"
                        alt=""
                        decoding="async"
                    />
                </transition>
                <div class="stage-scrim"></div>
                <AnnualSceneLayers
                    v-if="layerChapters.includes(page)"
                    :chapter="page"
                    :still="still"
                    :genres="genreList"
                />
                <div class="film-grain"></div>
                <div class="ambient-motes">
                    <span
                        v-for="(m, i) in dustMotes"
                        :key="i"
                        class="mote"
                        :style="{
                            left: m.x,
                            top: m.y,
                            width: m.size,
                            height: m.size,
                            animationDuration: m.dur,
                            animationDelay: m.delay
                        }"
                    ></span>
                </div>
            </div>

            <!-- 极简毛玻璃顶部导航栏 -->
            <header class="story-header">
                <button class="pill-btn back-btn" @click="exit" aria-label="返回听歌报告">
                    ← 返回
                </button>
                <label class="year-pill">
                    <select v-model.number="year" aria-label="选择年份">
                        <option v-for="y in years" :key="y" :value="y">{{ y }} 年</option>
                    </select>
                </label>
                <div class="header-actions">
                    <button
                        class="pill-btn"
                        :aria-label="still ? '开启动效' : '关闭动效'"
                        @click="still = !still"
                    >
                        <span class="btn-dot" :class="{ off: still }"></span>
                        {{ still ? '开启动效' : '关闭动效' }}
                    </button>
                    <button
                        class="pill-btn bgm-btn"
                        :class="{ active: playing }"
                        title="选择本机音频作为配乐，仅在本页播放"
                        :aria-label="playing ? '关闭配乐' : '开启配乐'"
                        @click="music"
                    >
                        <span v-if="playing" class="eq" aria-hidden="true">
                            <i></i><i></i><i></i>
                        </span>
                        <span v-else aria-hidden="true">♪</span>
                        {{ playing ? '关闭配乐' : '开启配乐' }}
                    </button>
                </div>
                <input hidden ref="picker" type="file" accept="audio/*" @change="chooseMusic" />
                <audio ref="audio" loop @play="playing = true" @pause="playing = false"></audio>
            </header>

            <!-- 章节主体内容 -->
            <main class="story-main" :key="page + '-' + year" aria-live="polite">
                <template v-if="!report">
                    <div class="state-block">
                        <div class="state-spinner" v-if="!error" aria-hidden="true"></div>
                        <h2>{{ error || '正在整理你的听歌记录…' }}</h2>
                        <button v-if="error" class="cta primary" @click="load">重新加载</button>
                    </div>
                </template>

                <template v-else>
                    <!-- 01 封面 -->
                    <section v-if="page === 'cover'" class="chapter chapter-cover">
                        <div class="cover-eyebrow">
                            <span class="eyebrow-year">{{ year }}</span>
                            <span class="eyebrow-sep">·</span>
                            <span>{{ report.mode === 'PREVIEW' ? '年中预览' : '全年快照' }}</span>
                            <span class="eyebrow-sep">·</span>
                            <span>年度听歌报告</span>
                        </div>
                        <h1 class="cover-title">这一年，<br />听见自己</h1>
                        <p v-if="report.empty" class="chapter-lead">
                            这一年暂无听歌记录，换个年份看看吧。
                        </p>
                        <template v-else>
                            <p class="chapter-lead">
                                戴上耳机，把散落在日落与星夜里的旋律再听一遍。
                            </p>
                            <button class="cta primary" @click="move(1)">开启年度回顾　→</button>
                        </template>
                    </section>

                    <!-- 02 年度听歌总览 -->
                    <section v-else-if="page === 'overview'" class="chapter chapter-overview">
                        <small class="chapter-tag">{{ year }} · 年度听歌总览</small>
                        <h2>音乐陪伴你的每一天</h2>
                        <div class="hero-metric">
                            <span class="hero-num">{{ displayHeroDuration }}</span>
                            <span class="hero-unit">{{ heroDuration.unit }}</span>
                            <span v-if="heroDuration.detail" class="hero-detail">
                                {{ heroDuration.detail }}
                            </span>
                        </div>
                        <p class="hero-caption">累计听歌时长</p>
                        <div class="metric-strip">
                            <div class="metric-item">
                                <strong>{{ displayDays }}</strong>
                                <span>听歌天数 · 天</span>
                            </div>
                            <div class="metric-item">
                                <strong>{{ displayPlays }}</strong>
                                <span>有效播放 · 次</span>
                            </div>
                            <div class="metric-item">
                                <strong>{{ numFmt.format(stats.songCount ?? 0) }}</strong>
                                <span>听过歌曲 · 首</span>
                            </div>
                        </div>
                        <p class="chapter-whisper">
                            {{
                                stats.listeningDays > 0
                                    ? `这一年，有 ${Math.min(100, Math.round((stats.listeningDays / yearTotalDays) * 100))}% 的日子被旋律温柔填满`
                                    : '每一段短暂的停驻，都算作相遇'
                            }}
                        </p>
                    </section>

                    <!-- 03 年度最爱歌手 -->
                    <section v-else-if="page === 'artist'" class="chapter chapter-artist">
                        <small class="chapter-tag">{{ year }} · 年度最爱歌手</small>
                        <h2>那个陪伴你最久的声音</h2>
                        <div class="artist-name">{{ stats.favoriteArtist.artist }}</div>
                        <div class="metric-strip compact">
                            <div class="metric-item">
                                <strong>{{
                                    numFmt.format(stats.favoriteArtist.playCount ?? 0)
                                }}</strong>
                                <span>年度收听 · 次</span>
                            </div>
                            <div v-if="stats.favoriteArtist.seconds > 0" class="metric-item">
                                <strong class="metric-text">
                                    {{ formatDuration(stats.favoriteArtist.seconds) }}
                                </strong>
                                <span>累计陪伴</span>
                            </div>
                        </div>
                        <p class="chapter-whisper">TA 的声音，承包了你这一年最动人的时刻</p>
                    </section>

                    <!-- 04 年度单曲 -->
                    <section v-else-if="page === 'song'" class="chapter chapter-song">
                        <small class="chapter-tag">{{ year }} · 年度单曲</small>
                        <h2>有些旋律，听多少遍都不会腻</h2>
                        <div class="song-hero">
                            <div class="mini-vinyl" aria-hidden="true">
                                <span class="vinyl-label"></span>
                            </div>
                            <div class="song-copy">
                                <div class="song-title">《{{ stats.topSongs[0].name }}》</div>
                                <div class="song-artist">
                                    {{ stats.topSongs[0].artist || '未知歌手' }}
                                </div>
                            </div>
                        </div>
                        <div class="metric-strip compact">
                            <div class="metric-item">
                                <strong>{{
                                    numFmt.format(stats.topSongs[0].playCount ?? 0)
                                }}</strong>
                                <span>单曲循环 · 次</span>
                            </div>
                            <div class="metric-item">
                                <strong class="metric-text">
                                    {{ formatDuration(stats.topSongs[0].seconds) }}
                                </strong>
                                <span>聆听时长</span>
                            </div>
                        </div>
                    </section>

                    <!-- 05 年度十大歌曲 -->
                    <section v-else-if="page === 'top'" class="chapter chapter-top">
                        <div class="top-head">
                            <small class="chapter-tag">{{ year }} · 年度十大歌曲</small>
                            <h2>属于你的年度歌单</h2>
                            <p class="chapter-whisper">
                                翻开这一年的唱片内页，记下循环最多的名字。
                            </p>
                        </div>
                        <div class="sleeve-ticket" :class="{ 'two-col': topList.length > 5 }">
                            <div class="ticket-head">
                                <span>SIDE A · {{ year }}</span>
                                <span>{{ topList.length }} TRACKS</span>
                            </div>
                            <ol class="track-list">
                                <li
                                    v-for="song in topList"
                                    :key="song.songId ?? song.name"
                                    :data-rank="
                                        String(stats.topSongs.indexOf(song) + 1).padStart(2, '0')
                                    "
                                >
                                    <span class="track-meta">
                                        <strong :title="song.name">{{ song.name }}</strong>
                                        <em>{{ song.artist || '未知歌手' }}</em>
                                    </span>
                                    <span class="track-count">{{ song.playCount }} 次</span>
                                </li>
                            </ol>
                        </div>
                    </section>

                    <!-- 06 深夜听歌记录 -->
                    <section v-else-if="page === 'night'" class="chapter chapter-night">
                        <small class="chapter-tag">{{ year }} · 深夜听歌记录</small>
                        <h2>世界睡着了，你还在听</h2>
                        <div class="night-clock">{{ night.slice(11, 16) }}</div>
                        <p class="night-date">
                            {{ night.slice(5, 10).replace('-', ' 月 ') }} 日 · 凌晨最晚一次听歌
                        </p>
                        <p class="chapter-lead night-song">
                            {{
                                stats.latestNightPlay.name
                                    ? `当时耳边正响起 《${stats.latestNightPlay.name}》`
                                    : '你还在安静地听歌'
                            }}
                        </p>
                        <p class="chapter-whisper">安静、孤独，却又被旋律轻轻拥抱。</p>
                    </section>

                    <!-- 07 年度音乐偏好 -->
                    <section v-else-if="page === 'genres'" class="chapter chapter-genres">
                        <small class="chapter-tag">{{ year }} · 年度音乐偏好</small>
                        <h2>你的音乐世界是什么颜色</h2>
                        <div class="genre-list">
                            <div
                                v-for="(row, i) in genreList"
                                :key="row.name"
                                class="genre-row"
                                :style="{ '--wave-color': genreColors[i % genreColors.length] }"
                            >
                                <div class="genre-top">
                                    <span class="genre-name">{{ row.name }}</span>
                                    <span class="genre-pct">{{ row.percent }}%</span>
                                    <span class="genre-time">{{
                                        formatDuration(row.seconds)
                                    }}</span>
                                </div>
                                <div class="genre-track">
                                    <u
                                        :style="{
                                            width: `${Math.max(6, (row.seconds / genrePeak) * 100)}%`
                                        }"
                                    ></u>
                                </div>
                            </div>
                        </div>
                        <p v-if="genreList[0]" class="chapter-whisper">
                            温暖的「{{ genreList[0].name }}」色，是你今年最鲜明的音乐底色
                        </p>
                    </section>

                    <!-- 08 四季音乐回忆 -->
                    <section v-else-if="page === 'seasons'" class="chapter chapter-seasons">
                        <small class="chapter-tag">{{ year }} · 四季音乐回忆</small>
                        <h2>春夏秋冬，都有音乐陪伴</h2>
                        <div class="season-grid">
                            <div
                                v-for="row in seasonList"
                                :key="row.name"
                                class="season-card"
                                :class="{ peak: row.name === peakSeason }"
                            >
                                <div class="season-title">
                                    <span class="season-name">{{ row.name }}</span>
                                    <span class="season-motif">{{ seasonMotifs[row.name] }}</span>
                                    <span v-if="row.name === peakSeason" class="peak-badge">
                                        最常陪伴
                                    </span>
                                </div>
                                <div class="season-duration">
                                    {{ formatDuration(row.seconds) }}
                                </div>
                                <div class="season-meter">
                                    <u
                                        :style="{
                                            width: `${Math.max(row.seconds > 0 ? 10 : 0, (row.seconds / seasonPeak) * 100)}%`
                                        }"
                                    ></u>
                                </div>
                            </div>
                        </div>
                    </section>

                    <!-- 09 AI 音乐人格 -->
                    <section v-else-if="page === 'portrait'" class="chapter chapter-portrait">
                        <div class="persona-card">
                            <div class="persona-kicker">
                                <span>{{ year }} · AI 音乐人格</span>
                                <span class="persona-badge">
                                    {{ report.portrait.source === 'AI' ? 'AI 润色' : '专属画像' }}
                                </span>
                            </div>
                            <div class="persona-title">{{ personaTitle(report.portrait) }}</div>
                            <div v-if="report.portrait.tags?.length" class="persona-tags">
                                <span
                                    v-for="tag in report.portrait.tags"
                                    :key="tag.dimension"
                                    class="persona-pill"
                                >
                                    {{ tag.label }}
                                </span>
                            </div>
                            <div v-if="report.portrait.tags?.length" class="persona-reasons">
                                <p v-for="tag in report.portrait.tags" :key="tag.dimension">
                                    <strong>{{ tag.label }}</strong>
                                    <span>{{ tag.reason }}</span>
                                </p>
                            </div>
                        </div>
                        <div class="portrait-copy">
                            <small class="chapter-tag">藏在音乐里的另一个你</small>
                            <h2>年度寄语</h2>
                            <blockquote class="portrait-message">
                                {{ report.portrait.message }}
                            </blockquote>
                        </div>
                    </section>

                    <!-- 10 年度分享海报 -->
                    <section v-else-if="page === 'share'" class="chapter chapter-share">
                        <div class="poster-preview" aria-live="polite">
                            <img v-if="posterUrl" :src="posterUrl" alt="所选内容的年度海报预览" />
                            <button v-else-if="posterError" class="cta secondary" @click="retry++">
                                重新生成
                            </button>
                            <span v-else>正在生成预览…</span>
                        </div>
                        <div class="share-copy">
                            <small class="chapter-tag">{{ year }} · 年度纪念海报</small>
                            <h2>留住这一年的旋律</h2>
                            <fieldset class="poster-fields">
                                <legend>选择海报公开内容</legend>
                                <label v-for="field in options" :key="field.key">
                                    <input type="checkbox" v-model="selected" :value="field.key" />
                                    {{ field.label }}
                                </label>
                            </fieldset>
                            <p class="privacy-note">
                                仅在本机生成，不含账号和具体听歌时间。取消全部勾选可保存纯封面。
                            </p>
                            <div class="share-actions">
                                <button
                                    class="cta primary"
                                    :disabled="!posterUrl"
                                    @click="savePoster"
                                >
                                    保存海报
                                </button>
                                <button v-if="poster?.message" class="cta secondary" @click="share">
                                    复制年度寄语
                                </button>
                                <button class="cta ghost" @click="index = 0">重新回顾 ↺</button>
                            </div>
                        </div>
                    </section>
                </template>
            </main>

            <!-- 底部极简章节进度条 -->
            <footer v-if="pages.length > 1" class="story-footer">
                <button class="nav-arrow" aria-label="上一页" :disabled="!index" @click="move(-1)">
                    ←
                </button>
                <nav class="progress-dots" aria-label="章节进度">
                    <button
                        v-for="(name, i) in pages"
                        :key="name"
                        :aria-label="titles[name]"
                        :aria-current="i === index ? 'step' : undefined"
                        @click="index = i"
                    ></button>
                </nav>
                <span class="page-counter">
                    {{ String(index + 1).padStart(2, '0') }} /
                    {{ String(pages.length).padStart(2, '0') }}
                </span>
                <button
                    class="nav-arrow"
                    aria-label="下一页"
                    :disabled="index === pages.length - 1"
                    @click="move(1)"
                >
                    →
                </button>
            </footer>

            <output v-if="notice" class="toast">{{ notice }}</output>
        </dialog>
    </Teleport>
</template>

<script setup>
import { computed, ref, watch, onMounted, onBeforeUnmount } from 'vue'
import { useRouter } from 'vue-router'
import AnnualSceneLayers from '../components/AnnualSceneLayers.vue'
import { getAnnualReport } from '../api/listening'
import { currentSession, sameSession } from '../api/sessionRefresh'
import { currentProfile } from '../utils/userProfile'
import { player } from '../utils/player'
import { roomPlayback } from '../utils/roomPlayback'
import { posterOptions, posterData, renderAnnualPosterBlob } from '../utils/annualPoster'
import {
    chapters,
    durationHero,
    formatDuration,
    genreBreakdown,
    peakSeasonName,
    personaTitle,
    seasonRows,
    swipeStep,
    topTracks
} from '../utils/annualStory'

// 电影插画资源映射（后续如需为 night / genres / seasons / portrait 替换独立插画，只需在此新增一行）
import sceneCover from '../assets/annual-story/scene-cover.jpg'
import sceneOverview from '../assets/annual-story/scene-overview.jpg'
import sceneArtist from '../assets/annual-story/scene-artist.jpg'
import sceneSong from '../assets/annual-story/scene-song.jpg'

const BACKDROPS = {
    cover: { key: 'cover', src: sceneCover, cls: 'bg-cover', pos: '62% 52%' },
    overview: { key: 'overview', src: sceneOverview, cls: 'bg-overview', pos: '55% 48%' },
    artist: { key: 'artist', src: sceneArtist, cls: 'bg-artist', pos: '66% 42%' },
    song: { key: 'song', src: sceneSong, cls: 'bg-song', pos: '66% 52%' },
    top: { key: 'top', src: sceneSong, cls: 'bg-top', pos: '50% 50%' },
    night: { key: 'night', src: sceneOverview, cls: 'bg-night', pos: '42% 38%' },
    genres: { key: 'genres', src: sceneOverview, cls: 'bg-genres', pos: '50% 50%' },
    seasons: null,
    portrait: { key: 'portrait', src: sceneOverview, cls: 'bg-portrait', pos: '52% 45%' },
    share: { key: 'share', src: sceneCover, cls: 'bg-share', pos: '58% 52%' }
}

const layerChapters = ['night', 'genres', 'seasons', 'portrait']

const titles = {
    cover: '年度听歌报告',
    overview: '听歌总览',
    artist: '年度歌手',
    song: '年度单曲',
    top: '年度十佳',
    night: '深夜记录',
    genres: '曲风偏好',
    seasons: '四季',
    portrait: '音乐人格',
    share: '分享'
}

const seasonMotifs = {
    春: '樱风',
    夏: '海浪',
    秋: '落叶',
    冬: '初雪'
}

const genreColors = ['#f6a960', '#eb88a0', '#a687ec', '#7cb4f5', '#e9cf9c']

const dustMotes = Array.from({ length: 18 }, (_, i) => ({
    x: `${(i * 53 + 7) % 94}%`,
    y: `${(i * 37 + 11) % 88}%`,
    size: `${2 + (i % 3) * 1.4}px`,
    dur: `${9 + (i % 5) * 2.4}s`,
    delay: `${-i * 1.1}s`
}))

const numFmt = new Intl.NumberFormat('zh-CN')
const router = useRouter()
const exit = () => router.replace('/main/listening-report')
const current = Number(
    new Intl.DateTimeFormat('en', { year: 'numeric', timeZone: 'Asia/Shanghai' }).format(new Date())
)
const years = Array.from({ length: current - 1969 }, (_, i) => current - i)

const year = ref(current),
    index = ref(0),
    report = ref(null),
    error = ref(''),
    notice = ref('')
const posterUrl = ref(''),
    posterError = ref(false),
    retry = ref(0)
const selected = ref(['days', 'duration', 'plays', 'artist', 'song', 'persona', 'message'])
const dialog = ref(),
    audio = ref(),
    picker = ref(),
    playing = ref(false)
const still = ref(window.matchMedia('(prefers-reduced-motion: reduce)').matches)
const parallax = ref({ x: 0, y: 0 })

// 总览数字增长动画
const animatedHours = ref(0)
const animatedDays = ref(0)
const animatedPlays = ref(0)
let countRaf

const stats = computed(() => report.value?.stats)
const pages = computed(() => (report.value ? chapters(report.value) : []))
const page = computed(() => pages.value[index.value] || 'loading')
const currentBackdrop = computed(() =>
    page.value in BACKDROPS ? BACKDROPS[page.value] : BACKDROPS.cover
)
const night = computed(() => stats.value?.latestNightPlay?.lastPlayedAt || '')
const topList = computed(() => topTracks(stats.value))
const genreList = computed(() => genreBreakdown(stats.value))
const genrePeak = computed(() => Math.max(1, ...genreList.value.map((r) => r.seconds)))
const seasonList = computed(() => seasonRows(stats.value))
const seasonPeak = computed(() => Math.max(1, ...seasonList.value.map((r) => r.seconds)))
const peakSeason = computed(() => peakSeasonName(seasonList.value))
const heroDuration = computed(() => durationHero(stats.value?.totalDurationSeconds ?? 0))
const yearTotalDays = computed(() => {
    const y = year.value
    return (y % 4 === 0 && y % 100 !== 0) || y % 400 === 0 ? 366 : 365
})

const displayHeroDuration = computed(() => numFmt.format(animatedHours.value))
const displayDays = computed(() => numFmt.format(animatedDays.value))
const displayPlays = computed(() => numFmt.format(animatedPlays.value))

const parallaxStyle = computed(() =>
    still.value
        ? {}
        : {
              '--px': `${parallax.value.x}px`,
              '--py': `${parallax.value.y}px`
          }
)

let request, owner, touch, localUrl, timer

function announce(text) {
    notice.value = text
    clearTimeout(timer)
    timer = setTimeout(() => (notice.value = ''), 3200)
}

function animateOverviewNumbers() {
    cancelAnimationFrame(countRaf)
    const targetHero = Number(String(heroDuration.value.value).replace(/,/g, '')) || 0
    const targetDays = stats.value?.listeningDays ?? 0
    const targetPlays = stats.value?.totalPlayCount ?? 0

    if (still.value) {
        animatedHours.value = targetHero
        animatedDays.value = targetDays
        animatedPlays.value = targetPlays
        return
    }
    const startTs = performance.now()
    const duration = 850
    const tick = (now) => {
        const p = Math.min(1, (now - startTs) / duration)
        const ease = 1 - Math.pow(1 - p, 3)
        animatedHours.value = Math.round(targetHero * ease)
        animatedDays.value = Math.round(targetDays * ease)
        animatedPlays.value = Math.round(targetPlays * ease)
        if (p < 1) countRaf = requestAnimationFrame(tick)
    }
    countRaf = requestAnimationFrame(tick)
}

watch([page, report, still], () => {
    if (page.value === 'overview' && stats.value) animateOverviewNumbers()
})

function onParallax(e) {
    if (still.value || !dialog.value) return
    const rect = dialog.value.getBoundingClientRect()
    const nx = (e.clientX - rect.left) / Math.max(1, rect.width) - 0.5
    const ny = (e.clientY - rect.top) / Math.max(1, rect.height) - 0.5
    parallax.value = { x: Math.round(-nx * 18), y: Math.round(-ny * 12) }
}
function resetParallax() {
    parallax.value = { x: 0, y: 0 }
}

async function load() {
    request?.abort()
    const controller = (request = new AbortController())
    owner = currentSession()
    report.value = null
    index.value = 0
    error.value = ''
    try {
        const data = await getAnnualReport(year.value, { signal: controller.signal })
        if (controller.signal.aborted) return
        if (!sameSession(owner, currentSession())) return exit()
        if (!data?.stats || data.year !== year.value) throw new Error()
        report.value = data
    } catch {
        if (!controller.signal.aborted) error.value = '暂时无法读取年度报告'
    }
}

function checkOwner() {
    if (owner && !sameSession(owner, currentSession())) {
        request?.abort()
        report.value = null
        exit()
    }
}

watch(year, load)
watch(currentProfile, checkOwner)

function move(step) {
    if (pages.value[index.value + step]) index.value += step
}

function key(e) {
    if (e.target.tagName === 'SELECT' || e.altKey || e.metaKey || e.ctrlKey) return
    if (['ArrowRight', 'ArrowLeft'].includes(e.key)) {
        e.preventDefault()
        move(e.key === 'ArrowRight' ? 1 : -1)
    }
}

function start(e) {
    touch =
        e.touches.length === 1 && !e.target.closest('header,footer,button,select')
            ? e.touches[0]
            : null
}

function end(e) {
    const t = e.changedTouches[0]
    if (touch && t) move(swipeStep(t.clientX - touch.clientX, t.clientY - touch.clientY))
    touch = null
}

const options = computed(() => (report.value ? posterOptions(report.value) : []))
const poster = computed(() =>
    page.value === 'share' ? posterData(report.value, selected.value) : null
)
watch([poster, retry], ([data], _, cleanup) => {
    posterError.value = false
    if (!data) return
    let cancelled = false
    const timerId = setTimeout(async () => {
        try {
            const blob = await renderAnnualPosterBlob({ data, coverImageUrl: sceneCover })
            if (!cancelled) posterUrl.value = URL.createObjectURL(blob)
        } catch {
            if (!cancelled) posterError.value = true
        }
    }, 90)
    cleanup(() => {
        cancelled = true
        clearTimeout(timerId)
        if (posterUrl.value) URL.revokeObjectURL(posterUrl.value)
        posterUrl.value = ''
    })
})
async function share() {
    const msg = poster.value?.message
    if (!msg || !sameSession(owner, currentSession())) return
    try {
        await navigator.clipboard.writeText(msg)
        announce('年度寄语已复制')
    } catch {
        window.prompt('复制年度寄语', msg)
    }
}

function savePoster() {
    if (!posterUrl.value || !sameSession(owner, currentSession())) return
    const a = document.createElement('a')
    a.href = posterUrl.value
    a.download = `music-player-${year.value}-annual-report.png`
    document.body.appendChild(a)
    a.click()
    a.remove()
    announce('已请求下载海报')
}

function chooseMusic(e) {
    const file = e.target.files[0]
    if (!file) return
    if (localUrl) URL.revokeObjectURL(localUrl)
    localUrl = URL.createObjectURL(file)
    audio.value.src = localUrl
    e.target.value = ''
    music()
}

async function music() {
    if (playing.value) return audio.value.pause()
    if (player.isPlaying && roomPlayback.value) return announce('请先暂停一起听歌')
    if (!audio.value.src) return picker.value.click()
    if (player.isPlaying) window.dispatchEvent(new Event('toggle-play'))
    audio.value.volume = 0.32
    try {
        await audio.value.play()
    } catch {
        if (!audio.value) return
        playing.value = false
        audio.value.removeAttribute('src')
        if (localUrl) URL.revokeObjectURL(localUrl)
        localUrl = null
        announce('配乐无法播放，请重新选择音频')
    }
}

watch(
    () => player.isPlaying,
    (running) => {
        if (running) audio.value?.pause()
    }
)

onMounted(() => {
    dialog.value.showModal()
    for (const src of [sceneCover, sceneOverview, sceneArtist, sceneSong]) {
        const img = new Image()
        img.src = src
    }
    window.addEventListener('storage', checkOwner)
    window.addEventListener('keydown', key)
    load()
})

onBeforeUnmount(() => {
    request?.abort()
    cancelAnimationFrame(countRaf)
    clearTimeout(timer)
    window.removeEventListener('storage', checkOwner)
    window.removeEventListener('keydown', key)
    audio.value?.pause()
    if (localUrl) URL.revokeObjectURL(localUrl)
    dialog.value?.close()
})
</script>
<style scoped src="./annualStory.css"></style>
