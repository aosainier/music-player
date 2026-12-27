<template>
    <div class="scene-layer" :class="[`layer-${chapter}`, { still }]" aria-hidden="true">
        <!-- 06 深夜：月光、星穹、安静的城市剪影与耳机窗边背影 -->
        <template v-if="chapter === 'night'">
            <svg class="art-svg night-svg" viewBox="0 0 1440 900" preserveAspectRatio="xMidYMid slice">
                <defs>
                    <radialGradient id="as-moon-halo" cx="50%" cy="50%" r="50%">
                        <stop offset="0%" stop-color="#fff4d8" stop-opacity="0.95" />
                        <stop offset="28%" stop-color="#d8e3ff" stop-opacity="0.34" />
                        <stop offset="65%" stop-color="#6c83bd" stop-opacity="0.1" />
                        <stop offset="100%" stop-color="#0f172a" stop-opacity="0" />
                    </radialGradient>
                    <linearGradient id="as-lamp-glow" x1="0" y1="0" x2="1" y2="1">
                        <stop offset="0%" stop-color="#ffbf74" stop-opacity="0.34" />
                        <stop offset="100%" stop-color="#ffbf74" stop-opacity="0" />
                    </linearGradient>
                    <linearGradient id="as-sky-fade" x1="0" y1="0" x2="0" y2="1">
                        <stop offset="0%" stop-color="#0c1224" stop-opacity="0.2" />
                        <stop offset="100%" stop-color="#090d1b" stop-opacity="0.92" />
                    </linearGradient>
                </defs>

                <!-- 月轮与光晕 -->
                <circle cx="965" cy="240" r="220" fill="url(#as-moon-halo)" />
                <circle cx="965" cy="240" r="64" fill="#fff5df" opacity="0.96" />
                <circle cx="984" cy="226" r="56" fill="#eef3ff" opacity="0.26" />

                <!-- 闪烁星群 -->
                <g class="night-stars">
                    <circle
                        v-for="(s, i) in nightStars"
                        :key="i"
                        :cx="s.x"
                        :cy="s.y"
                        :r="s.r"
                        fill="#fff7e6"
                        :style="{ animationDelay: s.delay, opacity: s.o }"
                    />
                </g>

                <!-- 流星 -->
                <g class="shooting-star">
                    <line x1="680" y1="120" x2="840" y2="205" stroke="#fff2d2" stroke-width="2" stroke-linecap="round" opacity="0.7" />
                    <circle cx="840" cy="205" r="2.8" fill="#fff7e6" />
                </g>

                <!-- 沉睡城市剪影 -->
                <rect x="0" y="610" width="1440" height="290" fill="url(#as-sky-fade)" />
                <g fill="#0c1222" opacity="0.9">
                    <path
                        d="M0 720 V650 H68 V615 H118 V665 H168 V590 H226 V640 H282 V600 H340 V655 H402 V622 H460 V672 H540 V612 H606 V650 H682 V580 H742 V642 H804 V540 H864 V602 H916 V566 H980 V622 H1036 V548 H1098 V606 H1158 V575 H1228 V634 H1294 V592 H1358 V648 H1440 V618 V900 H0 Z"
                    />
                </g>
                <!-- 零星温暖窗灯 -->
                <g fill="#f7ca86">
                    <rect v-for="(w, idx) in cityLights" :key="idx" :x="w.x" :y="w.y" :width="w.w" :height="w.h" :opacity="w.o" rx="1" />
                </g>

                <!-- 右侧窗框与台灯暖晕 -->
                <g class="window-scene">
                    <rect x="850" y="0" width="590" height="900" fill="none" />
                    <polygon points="1030,680 1440,560 1440,900 940,900" fill="url(#as-lamp-glow)" />
                    <!-- 窗框轮廓 -->
                    <rect x="820" y="40" width="24" height="860" fill="#070a14" opacity="0.88" />
                    <rect x="1408" y="0" width="32" height="900" fill="#070a14" opacity="0.9" />
                    <rect x="820" y="704" width="620" height="28" fill="#0a0e1b" />
                    <rect x="820" y="732" width="620" height="168" fill="#080b15" />
                    <!-- 窗外水平细框 -->
                    <rect x="844" y="410" width="564" height="9" fill="#080b16" opacity="0.84" />
                    <!-- 耳机背影轮廓 -->
                    <g transform="translate(1152, 468)">
                        <!-- 肩颈与身体 -->
                        <path
                            d="M16 250 C14 196 34 146 68 128 C78 122 108 122 120 129 C154 148 172 198 172 250 Z"
                            fill="#090d1a"
                        />
                        <!-- 柔和月光轮廓高光 -->
                        <path
                            d="M68 128 C34 146 14 196 16 250"
                            fill="none"
                            stroke="#dbe6ff"
                            stroke-width="2.2"
                            opacity="0.4"
                        />
                        <!-- 头部 -->
                        <ellipse cx="94" cy="78" rx="37" ry="42" fill="#090d1a" />
                        <path
                            d="M61 62 C64 38 82 32 95 32"
                            fill="none"
                            stroke="#e4ecff"
                            stroke-width="2.2"
                            opacity="0.48"
                        />
                        <!-- 头戴式耳机 -->
                        <path
                            d="M54 78 C54 34 134 34 134 78"
                            fill="none"
                            stroke="#d8c3a5"
                            stroke-width="6"
                            opacity="0.72"
                        />
                        <rect x="46" y="66" width="15" height="34" rx="7" fill="#171e31" stroke="#f0d5ac" stroke-width="1.8" opacity="0.9" />
                        <rect x="127" y="66" width="15" height="34" rx="7" fill="#171e31" stroke="#f0d5ac" stroke-width="1.8" opacity="0.9" />
                    </g>
                    <!-- 小台灯剪影 -->
                    <g transform="translate(1330, 594)">
                        <line x1="22" y1="112" x2="22" y2="54" stroke="#141726" stroke-width="5" />
                        <path d="M-2 54 L46 54 L36 22 L8 22 Z" fill="#ffcf8c" opacity="0.86" />
                        <ellipse cx="22" cy="112" rx="22" ry="6" fill="#0c101c" />
                    </g>
                </g>
            </svg>
        </template>

        <!-- 07 曲风：有机流动的多彩声波颜料带 -->
        <template v-else-if="chapter === 'genres'">
            <svg class="art-svg genres-svg" viewBox="0 0 1440 900" preserveAspectRatio="none">
                <defs>
                    <filter id="as-wave-blur">
                        <feGaussianBlur stdDeviation="24" />
                    </filter>
                    <linearGradient
                        v-for="(w, idx) in waveDefs"
                        :id="`as-wave-grad-${idx}`"
                        :key="`g-${idx}`"
                        x1="0%"
                        y1="0%"
                        x2="100%"
                        y2="0%"
                    >
                        <stop offset="0%" :stop-color="w.colorA" stop-opacity="0.1" />
                        <stop offset="32%" :stop-color="w.colorA" :stop-opacity="w.opacity" />
                        <stop offset="68%" :stop-color="w.colorB" :stop-opacity="w.opacity" />
                        <stop offset="100%" :stop-color="w.colorB" stop-opacity="0.12" />
                    </linearGradient>
                </defs>
                <g filter="url(#as-wave-blur)" class="wave-group">
                    <path
                        v-for="(w, idx) in waveDefs"
                        :key="`p-${idx}`"
                        :d="w.d"
                        :fill="`url(#as-wave-grad-${idx})`"
                        class="sound-ribbon"
                        :style="{ animationDelay: `${idx * -1.8}s` }"
                    />
                </g>
                <!-- 纤细发光旋律线 -->
                <g fill="none" opacity="0.45">
                    <path
                        v-for="(w, idx) in waveLines"
                        :key="`l-${idx}`"
                        :d="w.d"
                        :stroke="w.color"
                        stroke-width="1.4"
                        class="sound-line"
                        :style="{ animationDelay: `${idx * -1.4}s` }"
                    />
                </g>
            </svg>
        </template>

        <!-- 08 四季：无硬边连续四季电影长卷 + 樱花/落叶/飞雪 -->
        <template v-else-if="chapter === 'seasons'">
            <svg class="art-svg seasons-svg" viewBox="0 0 1440 900" preserveAspectRatio="xMidYMid slice">
                <defs>
                    <linearGradient id="as-season-sky" x1="0" y1="0" x2="1" y2="0">
                        <stop offset="0%" stop-color="#f6c7cc" />
                        <stop offset="28%" stop-color="#6fa5cf" />
                        <stop offset="56%" stop-color="#e3925c" />
                        <stop offset="84%" stop-color="#3c527a" />
                        <stop offset="100%" stop-color="#1b2640" />
                    </linearGradient>
                    <linearGradient id="as-season-sky-vert" x1="0" y1="0" x2="0" y2="1">
                        <stop offset="0%" stop-color="#2c243a" stop-opacity="0.48" />
                        <stop offset="55%" stop-color="#1a1e30" stop-opacity="0.22" />
                        <stop offset="100%" stop-color="#0f1526" stop-opacity="0.78" />
                    </linearGradient>
                    <linearGradient id="as-season-ground" x1="0" y1="0" x2="1" y2="0">
                        <stop offset="0%" stop-color="#805368" />
                        <stop offset="28%" stop-color="#1d5f86" />
                        <stop offset="58%" stop-color="#7c3e2f" />
                        <stop offset="85%" stop-color="#334866" />
                        <stop offset="100%" stop-color="#203049" />
                    </linearGradient>
                    <radialGradient id="as-lamp-winter" cx="50%" cy="50%" r="50%">
                        <stop offset="0%" stop-color="#ffe2a8" stop-opacity="0.85" />
                        <stop offset="100%" stop-color="#ffe2a8" stop-opacity="0" />
                    </radialGradient>
                    <linearGradient id="as-music-ribbon" x1="0" y1="0" x2="1" y2="0">
                        <stop offset="0%" stop-color="#ffdce4" stop-opacity="0.25" />
                        <stop offset="30%" stop-color="#fff0c6" stop-opacity="0.9" />
                        <stop offset="65%" stop-color="#ffc27a" stop-opacity="0.9" />
                        <stop offset="100%" stop-color="#dbe9ff" stop-opacity="0.35" />
                    </linearGradient>
                </defs>

                <!-- 连续天幕 -->
                <rect width="1440" height="900" fill="url(#as-season-sky)" />
                <rect width="1440" height="900" fill="url(#as-season-sky-vert)" />

                <!-- 柔和云带 -->
                <g fill="#fff4ea" opacity="0.26">
                    <ellipse cx="180" cy="240" rx="220" ry="44" />
                    <ellipse cx="520" cy="195" rx="240" ry="40" />
                    <ellipse cx="920" cy="260" rx="260" ry="46" />
                    <ellipse cx="1280" cy="215" rx="210" ry="38" />
                </g>

                <!-- 远山/海平线/秋林/雪原连续剪影 -->
                <path
                    d="M0 595 Q160 515 330 578 T690 568 Q880 510 1070 572 T1440 548 V900 H0 Z"
                    fill="url(#as-season-ground)"
                    opacity="0.72"
                />
                <!-- 夏日海面波光 -->
                <g stroke="#d7f2ff" stroke-width="2" opacity="0.35" stroke-linecap="round">
                    <line x1="390" y1="640" x2="475" y2="640" />
                    <line x1="430" y1="676" x2="545" y2="676" />
                    <line x1="360" y1="712" x2="488" y2="712" />
                    <line x1="468" y1="744" x2="565" y2="744" />
                </g>
                <!-- 春樱树影 -->
                <g fill="#61374d" opacity="0.6">
                    <path d="M55 900 Q72 720 42 560 L66 560 Q94 720 84 900 Z" />
                    <circle cx="88" cy="520" r="95" fill="#f7b7c6" opacity="0.52" />
                    <circle cx="176" cy="560" r="78" fill="#ffd9e2" opacity="0.44" />
                    <circle cx="28" cy="566" r="66" fill="#eb9fb2" opacity="0.46" />
                </g>
                <!-- 秋枫树影 -->
                <g opacity="0.66">
                    <path d="M905 900 Q912 720 895 570 L916 570 Q930 720 932 900 Z" fill="#4f2920" />
                    <circle cx="912" cy="520" r="88" fill="#df6e3c" opacity="0.62" />
                    <circle cx="838" cy="562" r="64" fill="#f49d4f" opacity="0.52" />
                    <circle cx="978" cy="558" r="70" fill="#c94f38" opacity="0.56" />
                </g>
                <!-- 冬日暖光路灯 -->
                <g>
                    <circle cx="1290" cy="500" r="110" fill="url(#as-lamp-winter)" />
                    <line x1="1290" y1="510" x2="1290" y2="790" stroke="#182235" stroke-width="5" />
                    <circle cx="1290" cy="502" r="11" fill="#fff3ce" />
                </g>

                <!-- 串联四季的金色旋律光带 -->
                <path
                    d="M-20 620 C210 470 420 680 680 510 S1120 650 1460 470"
                    fill="none"
                    stroke="url(#as-music-ribbon)"
                    stroke-width="3.2"
                    stroke-dasharray="4 10"
                    stroke-linecap="round"
                />
                <path
                    d="M-20 624 C210 474 420 684 680 514 S1120 654 1460 474"
                    fill="none"
                    stroke="#fff3d2"
                    stroke-width="1.2"
                    opacity="0.45"
                />
                <!-- 前景深色地平线压暗，保证文字对比度 -->
                <rect x="0" y="690" width="1440" height="210" fill="#101524" opacity="0.34" />
            </svg>
            <!-- 飘落的樱花/秋叶/初雪 -->
            <div class="season-particles">
                <span
                    v-for="(p, idx) in seasonMotes"
                    :key="idx"
                    :class="['season-mote', p.kind]"
                    :style="{
                        left: p.x,
                        top: p.y,
                        animationDuration: p.dur,
                        animationDelay: p.delay,
                        transform: `scale(${p.scale})`
                    }"
                ></span>
            </div>
        </template>

        <!-- 09 人格：星宿星座连线与发光黑胶星球 -->
        <template v-else-if="chapter === 'portrait'">
            <svg class="art-svg portrait-svg" viewBox="0 0 1440 900" preserveAspectRatio="xMidYMid slice">
                <defs>
                    <radialGradient id="as-planet-glow" cx="50%" cy="50%" r="50%">
                        <stop offset="0%" stop-color="#f8b97a" stop-opacity="0.35" />
                        <stop offset="48%" stop-color="#9e6d9e" stop-opacity="0.16" />
                        <stop offset="100%" stop-color="#191e3a" stop-opacity="0" />
                    </radialGradient>
                </defs>
                <circle cx="1110" cy="310" r="290" fill="url(#as-planet-glow)" />
                <!-- 细腻星座连线 -->
                <g stroke="#f5dbb0" stroke-width="1.1" opacity="0.34" fill="none">
                    <polyline points="120,180 230,260 360,210 470,320 620,250" />
                    <polyline points="920,150 1020,190 1120,130 1260,210 1330,360" />
                    <polyline points="190,640 310,700 440,655" />
                </g>
                <g fill="#fff2d6">
                    <circle
                        v-for="(pt, i) in constellationNodes"
                        :key="i"
                        :cx="pt.x"
                        :cy="pt.y"
                        :r="pt.r"
                        opacity="0.82"
                    />
                </g>
                <!-- 右侧发光环形黑胶星球 -->
                <g transform="translate(1110, 310)" class="vinyl-planet">
                    <ellipse
                        cx="0"
                        cy="0"
                        rx="178"
                        ry="42"
                        transform="rotate(-16)"
                        fill="none"
                        stroke="#f6d29f"
                        stroke-width="2"
                        opacity="0.52"
                    />
                    <circle r="92" fill="#171728" stroke="#f0cca0" stroke-width="1.5" opacity="0.92" />
                    <circle r="72" fill="none" stroke="#ffdfae" stroke-width="0.9" opacity="0.28" />
                    <circle r="54" fill="none" stroke="#ffdfae" stroke-width="0.9" opacity="0.24" />
                    <circle r="28" fill="#d98b66" opacity="0.72" />
                    <circle r="6" fill="#fff2d8" />
                </g>
            </svg>
        </template>
    </div>
</template>

<script setup>
import { computed } from 'vue'

const props = defineProps({
    chapter: { type: String, required: true },
    still: { type: Boolean, default: false },
    genres: { type: Array, default: () => [] }
})

const nightStars = Array.from({ length: 42 }, (_, i) => ({
    x: ((i * 197) % 1360) + 40,
    y: ((i * 113) % 470) + 28,
    r: (i % 4 === 0 ? 2.1 : i % 3 === 0 ? 1.5 : 1.05),
    o: 0.35 + ((i * 17) % 55) / 100,
    delay: `${(i % 7) * 0.65}s`
}))

const cityLights = Array.from({ length: 28 }, (_, i) => ({
    x: ((i * 139) % 1340) + 24,
    y: 624 + ((i * 53) % 150),
    w: i % 3 === 0 ? 8 : 5,
    h: i % 2 === 0 ? 6 : 4,
    o: 0.22 + ((i * 13) % 52) / 100
}))

const palette = [
    { a: '#f7b267', b: '#f27d52', line: '#ffd99d' }, // 暖橘民谣
    { a: '#e888a1', b: '#d06784', line: '#ffc2d0' }, // 暮粉流行
    { a: '#a283ec', b: '#785cc4', line: '#d4c3ff' }, // 紫晶摇滚
    { a: '#7fb3f5', b: '#5280cf', line: '#c7e0ff' }, // 月蓝古典
    { a: '#e8cf9b', b: '#c69a68', line: '#fff0ce' } // 香槟其他
]

const waveDefs = computed(() => {
    const count = Math.max(4, Math.min(5, props.genres.length || 4))
    return Array.from({ length: count }, (_, i) => {
        const colors = palette[i % palette.length]
        const pct = props.genres[i]?.percent ?? [42, 28, 18, 12, 8][i]
        const baseY = 230 + i * 135
        const amp = 44 + Math.min(90, pct * 1.65)
        const thick = 34 + Math.min(82, pct * 1.35)
        return {
            colorA: colors.a,
            colorB: colors.b,
            opacity: 0.34 + Math.min(0.28, pct / 120),
            d: `M-80 ${baseY} C280 ${baseY - amp} 560 ${baseY + amp} 920 ${baseY - amp * 0.65} S1300 ${baseY + amp * 0.7} 1520 ${baseY - 20} L1520 ${baseY + thick} C1260 ${baseY + amp * 0.7 + thick} 920 ${baseY - amp * 0.65 + thick} 560 ${baseY + amp + thick} S240 ${baseY - amp + thick} -80 ${baseY + thick} Z`
        }
    })
})

const waveLines = computed(() =>
    waveDefs.value.slice(0, 4).map((w, i) => {
        const colors = palette[i % palette.length]
        const baseY = 248 + i * 135
        const amp = 40 + (props.genres[i]?.percent ?? [42, 28, 18, 12][i]) * 1.3
        return {
            color: colors.line,
            d: `M-40 ${baseY} C300 ${baseY - amp} 620 ${baseY + amp} 960 ${baseY - amp * 0.5} T1480 ${baseY}`
        }
    })
)

const seasonMotes = [
    ...Array.from({ length: 8 }, (_, i) => ({
        kind: 'sakura',
        x: `${3 + i * 3.8}%`,
        y: `${-6 + (i % 4) * 18}%`,
        dur: `${9 + (i % 4) * 2.2}s`,
        delay: `${-i * 1.3}s`,
        scale: 0.75 + (i % 3) * 0.2
    })),
    ...Array.from({ length: 7 }, (_, i) => ({
        kind: 'leaf',
        x: `${52 + i * 3.6}%`,
        y: `${-4 + (i % 3) * 20}%`,
        dur: `${10 + (i % 4) * 2.1}s`,
        delay: `${-i * 1.6}s`,
        scale: 0.8 + (i % 3) * 0.18
    })),
    ...Array.from({ length: 12 }, (_, i) => ({
        kind: 'snow',
        x: `${74 + ((i * 7) % 25)}%`,
        y: `${-8 + (i % 5) * 18}%`,
        dur: `${7 + (i % 4) * 2}s`,
        delay: `${-i * 0.9}s`,
        scale: 0.6 + (i % 3) * 0.35
    }))
]

const constellationNodes = [
    { x: 120, y: 180, r: 2.8 },
    { x: 230, y: 260, r: 2.2 },
    { x: 360, y: 210, r: 3.1 },
    { x: 470, y: 320, r: 2.0 },
    { x: 620, y: 250, r: 2.6 },
    { x: 920, y: 150, r: 2.5 },
    { x: 1020, y: 190, r: 2.2 },
    { x: 1120, y: 130, r: 3.2 },
    { x: 1260, y: 210, r: 2.4 },
    { x: 1330, y: 360, r: 2.2 },
    { x: 190, y: 640, r: 2.4 },
    { x: 310, y: 700, r: 2.8 },
    { x: 440, y: 655, r: 2.0 }
]
</script>

<style scoped>
.scene-layer {
    position: absolute;
    inset: 0;
    pointer-events: none;
    overflow: hidden;
}
.art-svg {
    position: absolute;
    inset: 0;
    width: 100%;
    height: 100%;
    display: block;
}
.genres-svg {
    mix-blend-mode: screen;
}
.night-stars circle {
    animation: twinkle 4.2s ease-in-out infinite alternate;
}
@keyframes twinkle {
    from {
        opacity: 0.25;
    }
    to {
        opacity: 0.96;
    }
}
.shooting-star {
    animation: shoot 11s ease-in-out infinite;
    transform-origin: 760px 160px;
}
@keyframes shoot {
    0%,
    78%,
    100% {
        opacity: 0;
        transform: translate(-120px, -60px);
    }
    83% {
        opacity: 0.9;
    }
    92% {
        opacity: 0;
        transform: translate(110px, 60px);
    }
}
.sound-ribbon {
    animation: waveDrift 14s ease-in-out infinite alternate;
}
.sound-line {
    animation: waveDrift 10s ease-in-out infinite alternate;
}
@keyframes waveDrift {
    from {
        transform: translateY(-10px) scaleY(0.96);
    }
    to {
        transform: translateY(14px) scaleY(1.05);
    }
}
.season-particles {
    position: absolute;
    inset: 0;
    overflow: hidden;
}
.season-mote {
    position: absolute;
    display: block;
    animation-name: seasonFall;
    animation-timing-function: linear;
    animation-iteration-count: infinite;
}
.season-mote.sakura {
    width: 11px;
    height: 7px;
    border-radius: 70% 10% 70% 10%;
    background: rgba(255, 210, 224, 0.85);
}
.season-mote.leaf {
    width: 12px;
    height: 7px;
    border-radius: 10% 80% 10% 80%;
    background: rgba(242, 138, 72, 0.86);
}
.season-mote.snow {
    width: 6px;
    height: 6px;
    border-radius: 50%;
    background: rgba(235, 244, 255, 0.86);
    box-shadow: 0 0 8px rgba(235, 244, 255, 0.55);
}
@keyframes seasonFall {
    0% {
        transform: translate(0, -30px) rotate(0deg);
        opacity: 0;
    }
    15% {
        opacity: 0.9;
    }
    85% {
        opacity: 0.8;
    }
    100% {
        transform: translate(-36px, 95vh) rotate(240deg);
        opacity: 0;
    }
}
.vinyl-planet {
    transform-box: fill-box;
    transform-origin: center;
    animation: planetFloat 9s ease-in-out infinite alternate;
}
@keyframes planetFloat {
    from {
        transform: translate(1110px, 316px);
    }
    to {
        transform: translate(1110px, 296px);
    }
}
.still .night-stars circle,
.still .shooting-star,
.still .sound-ribbon,
.still .sound-line,
.still .season-mote,
.still .vinyl-planet {
    animation: none !important;
}
@media (max-width: 899px), (max-aspect-ratio: 1/1) {
    .window-scene {
        transform: translate(-180px, 90px) scale(0.92);
        transform-origin: bottom right;
        opacity: 0.78;
    }
    .vinyl-planet {
        opacity: 0.35;
    }
}
</style>
