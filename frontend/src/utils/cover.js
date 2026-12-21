/** 占位封面使用 picsum 图片，加载失败时回退到本地自制默认封面。 */
export const COVER_FALLBACK = '/cover/default.jpg'

let n = 0

/** 生成下一张 300×300 占位封面。 */
export function makeCover() {
    return `https://picsum.photos/seed/music-${(n++ % 24) + 1}/300/300`
}

/** 图片加载失败时替换为备用封面。 */
export function handleCoverError(e) {
    const el = e?.target
    if (el && !el.src.endsWith(COVER_FALLBACK)) el.src = COVER_FALLBACK
}

/** 按色相聚合封面颜色，兼顾面积和色彩强度，生成高明度的背景色。 */
export function coverBackgroundColor(pixels) {
    const groups = new Map()
    for (let i = 0; i < pixels.length; i += 4) {
        const r = pixels[i] / 255
        const g = pixels[i + 1] / 255
        const b = pixels[i + 2] / 255
        const max = Math.max(r, g, b)
        const min = Math.min(r, g, b)
        const lightness = (max + min) / 2
        const chroma = max - min
        if (pixels[i + 3] < 128 || lightness < 0.08 || lightness > 0.94 || chroma < 0.06) continue

        const saturation = chroma / (1 - Math.abs(2 * lightness - 1))
        let hue
        if (max === r) hue = ((g - b) / chroma + 6) % 6
        else if (max === g) hue = (b - r) / chroma + 2
        else hue = (r - g) / chroma + 4
        hue *= Math.PI / 3

        // 相邻明暗的同色像素共同计分，避免被阴影切碎成多个候选。
        const key = Math.round(hue / (Math.PI / 6)) % 12
        const group = groups.get(key) || { count: 0, weight: 0, x: 0, y: 0 }
        const weight = saturation * (1 - Math.abs(lightness - 0.5))
        group.count++
        group.weight += weight
        group.x += Math.cos(hue) * weight
        group.y += Math.sin(hue) * weight
        groups.set(key, group)
    }
    const candidates = [...groups.values()]
    // 很小的彩色标记不应主导整页背景。
    const minimum = Math.max(3, (pixels.length / 4) * 0.02)
    const dominant = candidates
        .filter((group) => group.count >= minimum)
        .sort((a, b) => b.weight / Math.sqrt(b.count) - a.weight / Math.sqrt(a.count))[0]
    if (!dominant) return ''

    const hue = (Math.atan2(dominant.y, dominant.x) / (2 * Math.PI) + 1) % 1
    const saturation = Math.min(0.52, Math.max(0.28, (dominant.weight / dominant.count) * 0.7))
    const lightness = 0.93
    const amplitude = saturation * Math.min(lightness, 1 - lightness)
    const channel = (offset) => {
        const k = (offset + hue * 12) % 12
        return Math.round(255 * (lightness - amplitude * Math.max(-1, Math.min(k - 3, 9 - k, 1))))
    }
    return [channel(0), channel(8), channel(4)].join(', ')
}
