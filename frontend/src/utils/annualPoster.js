import { formatDuration, personaTitle } from './annualStory.js'

export function posterOptions(report) {
    const { stats, portrait } = report
    return [
        ['days', '听歌天数'],
        ['duration', '累计时长'],
        ['plays', '有效播放'],
        ['artist', '最爱歌手', stats.favoriteArtist?.artist?.trim()],
        ['song', '年度单曲', stats.topSongs?.[0]?.name?.trim()],
        ['persona', '音乐人格', portrait?.tags?.length],
        ['message', '年度寄语']
    ]
        .filter((row) => row.length === 2 || row[2])
        .map(([key, label]) => ({ key, label }))
}

// 只将选中的展示字段传入画布，寄语只取末尾的祝福句，去掉后端拼接的统计摘要。
export function posterData(report, selected) {
    const { stats, portrait } = report
    const fields = new Set(selected)
    const metrics = []
    const highlights = []
    const fmt = new Intl.NumberFormat('zh-CN')
    if (fields.has('days'))
        metrics.push({ label: '听歌天数', value: fmt.format(stats.listeningDays), unit: '天' })
    if (fields.has('duration'))
        metrics.push({
            label: '累计时长',
            value: formatDuration(stats.totalDurationSeconds),
            unit: ''
        })
    if (fields.has('plays'))
        metrics.push({ label: '有效播放', value: fmt.format(stats.totalPlayCount), unit: '次' })
    const artist = stats.favoriteArtist?.artist?.trim()
    const song = stats.topSongs?.[0]?.name?.trim()
    if (fields.has('artist') && artist) highlights.push({ label: '年度最爱歌手', value: artist })
    if (fields.has('song') && song)
        highlights.push({ label: '年度单曲', value: '《' + song + '》' })
    const tags = fields.has('persona') ? (portrait?.tags ?? []).map(({ label }) => ({ label })) : []
    const wish = portrait?.message?.match(/(?:^|。)((?:愿|希望)[\u4e00-\u9fff，]+。)$/u)?.[1]
    const message = fields.has('message') ? wish || '愿喜欢的音乐，陪你走过晴雨与黄昏。' : ''
    return { year: report.year, mode: report.mode, metrics, highlights, tags, message }
}

const POSTER_WIDTH = 1080
const POSTER_HEIGHT = 1920

const SERIF_FONT = '"Songti SC", "STSong", "Noto Serif SC", "SimSun", Georgia, serif'
const SANS_FONT = '"PingFang SC", "Hiragino Sans GB", "Microsoft YaHei", system-ui, sans-serif'
const NUM_FONT = 'Georgia, "Times New Roman", serif'

function loadImage(src) {
    return new Promise((resolve, reject) => {
        const img = new Image()
        img.decoding = 'async'
        img.onload = () => resolve(img)
        img.onerror = () => reject(new Error('海报背景图加载失败'))
        img.src = src
    })
}

function drawCoverImage(ctx, img, w, h, focusX = 0.65, focusY = 0.5) {
    const imgRatio = img.width / img.height
    const boxRatio = w / h
    let sw, sh, sx, sy
    if (imgRatio > boxRatio) {
        sh = img.height
        sw = sh * boxRatio
        sx = (img.width - sw) * focusX
        sy = 0
    } else {
        sw = img.width
        sh = sw / boxRatio
        sx = 0
        sy = (img.height - sh) * focusY
    }
    ctx.drawImage(img, sx, sy, sw, sh, 0, 0, w, h)
}

function roundRect(ctx, x, y, w, h, r) {
    const radius = Math.min(r, w / 2, h / 2)
    ctx.beginPath()
    ctx.moveTo(x + radius, y)
    ctx.arcTo(x + w, y, x + w, y + h, radius)
    ctx.arcTo(x + w, y + h, x, y + h, radius)
    ctx.arcTo(x, y + h, x, y, radius)
    ctx.arcTo(x, y, x + w, y, radius)
    ctx.closePath()
}

function wrapText(ctx, text, maxWidth) {
    const lines = []
    let current = ''
    for (const ch of String(text ?? '')) {
        if (ch === '\n') {
            lines.push(current)
            current = ''
            continue
        }
        const test = current + ch
        if (ctx.measureText(test).width > maxWidth && current) {
            lines.push(current)
            current = ch
        } else {
            current = test
        }
    }
    if (current) lines.push(current)
    return lines
}

function drawGrain(ctx, w, h) {
    ctx.save()
    ctx.globalAlpha = 0.04
    for (let i = 0; i < 4200; i++) {
        const x = Math.random() * w
        const y = Math.random() * h
        ctx.fillStyle = i % 2 === 0 ? '#fff6e5' : '#181426'
        ctx.fillRect(x, y, 2, 2)
    }
    ctx.restore()
}

/**
 * 渲染可下载的 1080×1920 竖版年度听歌分享海报 PNG Blob。
 * 严格遵循隐私规则：不绘制精确深夜听歌时刻、不绘制用户账号标识。
 */
export async function renderAnnualPosterBlob({ data, coverImageUrl }) {
    if (document?.fonts?.ready) {
        await document.fonts.ready.catch(() => {})
    }
    const canvas = document.createElement('canvas')
    canvas.width = POSTER_WIDTH
    canvas.height = POSTER_HEIGHT
    const ctx = canvas.getContext('2d')
    if (!ctx) throw new Error('当前浏览器不支持海报渲染')

    const w = POSTER_WIDTH
    const h = POSTER_HEIGHT

    // 底层暖暮渐变兜底
    const baseGrad = ctx.createLinearGradient(0, 0, 0, h)
    baseGrad.addColorStop(0, '#232642')
    baseGrad.addColorStop(0.38, '#5f405c')
    baseGrad.addColorStop(0.66, '#d97a54')
    baseGrad.addColorStop(1, '#1b1d33')
    ctx.fillStyle = baseGrad
    ctx.fillRect(0, 0, w, h)

    // 绘制落日黑胶封面插画
    if (coverImageUrl) {
        try {
            const img = await loadImage(coverImageUrl)
            ctx.save()
            drawCoverImage(ctx, img, w, h * 0.56, 0.66, 0.42)
            ctx.restore()
        } catch {
            // 图片异常时优雅回退至暖暮渐变背景
        }
    }

    // 上部柔和压暗 + 中下部暮色衔接
    const topScrim = ctx.createLinearGradient(0, 0, 0, h * 0.28)
    topScrim.addColorStop(0, 'rgba(18, 22, 42, 0.68)')
    topScrim.addColorStop(1, 'rgba(18, 22, 42, 0)')
    ctx.fillStyle = topScrim
    ctx.fillRect(0, 0, w, h * 0.28)

    const bodyScrim = ctx.createLinearGradient(0, h * 0.34, 0, h)
    bodyScrim.addColorStop(0, 'rgba(23, 22, 40, 0)')
    bodyScrim.addColorStop(0.28, 'rgba(25, 22, 40, 0.88)')
    bodyScrim.addColorStop(0.68, 'rgba(23, 21, 38, 0.96)')
    bodyScrim.addColorStop(1, 'rgba(14, 15, 28, 0.99)')
    ctx.fillStyle = bodyScrim
    ctx.fillRect(0, h * 0.34, w, h * 0.66)

    // 胶片暖金微光光晕
    const glow = ctx.createRadialGradient(w * 0.72, h * 0.38, 20, w * 0.72, h * 0.38, 520)
    glow.addColorStop(0, 'rgba(247, 185, 119, 0.18)')
    glow.addColorStop(1, 'rgba(247, 185, 119, 0)')
    ctx.fillStyle = glow
    ctx.fillRect(0, 0, w, h)

    drawGrain(ctx, w, h)

    // 纤细香槟金内框
    ctx.strokeStyle = 'rgba(247, 214, 168, 0.32)'
    ctx.lineWidth = 2
    roundRect(ctx, 48, 48, w - 96, h - 96, 36)
    ctx.stroke()

    const padX = 96
    const contentW = w - padX * 2
    const { year, mode, metrics, highlights: highlightCols, tags, message } = data

    // 顶部眉标与标题
    ctx.fillStyle = 'rgba(255, 240, 214, 0.85)'
    ctx.font = `500 28px ${SANS_FONT}`
    ctx.fillText(`${year} · ${mode === 'PREVIEW' ? '年中预览' : '全年快照'}`, padX, 134)

    ctx.fillStyle = '#fff3de'
    ctx.font = `700 112px ${NUM_FONT}`
    ctx.fillText(String(year), padX, 260)

    ctx.fillStyle = '#f8cfa0'
    ctx.font = `600 32px ${SANS_FONT}`
    ctx.fillText('年度听歌报告', padX + 4, 314)

    ctx.fillStyle = '#fff6e8'
    ctx.font = `700 66px ${SERIF_FONT}`
    ctx.fillText('这一年，听见自己', padX, 404)

    // 核心数据区（轻薄分隔线，无沉重边框）
    const groupCount = [metrics.length, highlightCols.length, tags.length, message].filter(
        Boolean
    ).length
    let y = 890 + (4 - groupCount) * 98
    const colW = contentW / Math.max(1, metrics.length)
    metrics.forEach((item, idx) => {
        const cx = padX + colW * idx
        ctx.fillStyle = 'rgba(245, 224, 195, 0.68)'
        ctx.font = `400 26px ${SANS_FONT}`
        ctx.fillText(item.label, cx, y + 18)

        ctx.fillStyle = '#fff2dc'
        const isLong = item.value.length > 6
        ctx.font = isLong ? `600 38px ${SERIF_FONT}` : `italic 700 54px ${NUM_FONT}`
        const limit = colW - (item.unit ? 62 : 16)
        ctx.fillText(item.value, cx, y + 86, limit)
        if (item.unit) {
            const vw = Math.min(limit, ctx.measureText(item.value).width)
            ctx.fillStyle = 'rgba(247, 198, 138, 0.85)'
            ctx.font = `400 26px ${SANS_FONT}`
            ctx.fillText(item.unit, cx + vw + 10, y + 84)
        }
    })

    if (metrics.length) {
        y += 146
        ctx.strokeStyle = 'rgba(247, 214, 168, 0.22)'
        ctx.beginPath()
        ctx.moveTo(padX, y)
        ctx.lineTo(w - padX, y)
        ctx.stroke()
        y += 66
    }
    if (highlightCols.length) {
        const hColW = contentW / highlightCols.length
        highlightCols.forEach((item, idx) => {
            const cx = padX + hColW * idx
            ctx.fillStyle = 'rgba(245, 224, 195, 0.65)'
            ctx.font = `400 25px ${SANS_FONT}`
            ctx.fillText(item.label, cx, y)

            ctx.fillStyle = '#ffe2b8'
            ctx.font = `700 46px ${SERIF_FONT}`
            const chars = Array.from(item.value)
            while (chars.length && ctx.measureText(chars.join('') + '…').width > hColW - 20)
                chars.pop()
            const display =
                ctx.measureText(item.value).width > hColW - 20 ? chars.join('') + '…' : item.value
            ctx.fillText(display, cx, y + 66)
        })
        y += 126
    }

    if (tags.length) {
        ctx.fillStyle = 'rgba(247, 198, 138, 0.11)'
        roundRect(ctx, padX - 8, y, contentW + 16, 250, 26)
        ctx.fill()
        ctx.strokeStyle = 'rgba(247, 214, 168, 0.24)'
        ctx.lineWidth = 1.5
        ctx.stroke()

        ctx.fillStyle = 'rgba(245, 224, 195, 0.68)'
        ctx.font = `400 24px ${SANS_FONT}`
        ctx.fillText('音乐人格', padX + 26, y + 54)
        ctx.fillStyle = '#fff3de'
        ctx.font = `700 44px ${SERIF_FONT}`
        ctx.fillText(personaTitle({ tags }), padX + 26, y + 114)
        let tx = padX + 26
        const ty = y + 168
        for (const tag of tags.slice(0, 3)) {
            const label = String(tag?.label ?? '').trim()
            if (!label) continue
            ctx.font = `500 24px ${SANS_FONT}`
            const tw = ctx.measureText(label).width + 40
            if (tx + tw > w - padX - 20) break
            ctx.fillStyle = 'rgba(255, 232, 198, 0.14)'
            roundRect(ctx, tx, ty - 30, tw, 44, 22)
            ctx.fill()
            ctx.strokeStyle = 'rgba(255, 224, 176, 0.36)'
            ctx.stroke()
            ctx.fillStyle = '#ffedd2'
            ctx.fillText(label, tx + 20, ty)
            tx += tw + 16
        }
        y += 300
    }

    // 年度寄语
    if (message) {
        ctx.fillStyle = 'rgba(255, 244, 226, 0.92)'
        ctx.font = `400 32px ${SERIF_FONT}`
        const lines = wrapText(ctx, `“${message}”`, contentW).slice(0, 4)
        lines.forEach((line, i) => ctx.fillText(line, padX, y + 26 + i * 54))
    }

    // 页脚品牌印记
    ctx.strokeStyle = 'rgba(247, 214, 168, 0.2)'
    ctx.lineWidth = 1.5
    ctx.beginPath()
    ctx.moveTo(padX, h - 166)
    ctx.lineTo(w - padX, h - 166)
    ctx.stroke()

    ctx.fillStyle = 'rgba(255, 236, 206, 0.72)'
    ctx.font = `500 28px ${NUM_FONT}`
    ctx.fillText(`music-player · ${year}`, padX, h - 110)

    ctx.fillStyle = 'rgba(247, 198, 138, 0.78)'
    ctx.font = `400 26px ${SANS_FONT}`
    const rightNote = '感谢这一年的音乐陪伴'
    const rnWidth = ctx.measureText(rightNote).width
    ctx.fillText(rightNote, w - padX - rnWidth, h - 110)

    return new Promise((resolve, reject) => {
        canvas.toBlob(
            (blob) => (blob ? resolve(blob) : reject(new Error('海报导出失败'))),
            'image/png'
        )
    })
}
