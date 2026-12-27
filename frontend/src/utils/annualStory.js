const namedTrack = (track) => track?.playCount > 0 && track.name?.trim()

export function topTracks(stats) {
    return (stats?.topSongs ?? []).filter(namedTrack)
}

export function chapters(report) {
    const stats = report?.stats
    const pages = ['cover']
    if (!stats || report.empty || !(stats.totalDurationSeconds > 0 || stats.totalPlayCount > 0)) {
        return pages
    }

    pages.push('overview')
    if (stats.favoriteArtist?.artist?.trim()) pages.push('artist')
    // 年度第一名缺少曲名时，不把下一首提升为年度单曲。
    if (namedTrack(stats.topSongs?.[0])) pages.push('song')
    if (topTracks(stats).length) pages.push('top')
    if (stats.latestNightPlay?.lastPlayedAt) pages.push('night')
    if (genreRows(stats).length) pages.push('genres')
    if (seasonRows(stats).some((row) => row.seconds > 0)) pages.push('seasons')
    if (report.portrait?.message?.trim()) pages.push('portrait')
    pages.push('share')
    return pages
}

export function genreRows(stats) {
    return Object.entries(stats?.genres ?? {})
        .filter(([name, totals]) => name.trim() && name !== '未标注' && totals?.seconds > 0)
        .map(([name, totals]) => ({ name, seconds: totals.seconds }))
        .sort((a, b) => b.seconds - a.seconds || a.name.localeCompare(b.name, 'zh-CN'))
        .slice(0, 5)
}

export function seasonRows(stats) {
    return ['春', '夏', '秋', '冬'].map((name) => ({
        name,
        seconds: stats?.seasonal?.[name]?.seconds ?? 0
    }))
}

export function formatDuration(seconds) {
    const total = Number.isFinite(seconds) && seconds > 0 ? Math.floor(seconds) : 0
    const hours = Math.floor(total / 3600)
    const minutes = Math.floor((total % 3600) / 60)
    if (hours) return `${hours}小时` + (minutes ? `${minutes}分钟` : '')
    if (minutes) return `${minutes}分钟` + (total % 60 ? `${total % 60}秒` : '')
    return `${total}秒`
}

export function swipeStep(dx, dy) {
    if (Math.abs(dx) < 48 || Math.abs(dx) <= Math.abs(dy) * 1.25) return 0
    return dx < 0 ? 1 : -1
}

const numberFormat = new Intl.NumberFormat('zh-CN')

export function durationHero(seconds) {
    const total = Number.isFinite(seconds) && seconds > 0 ? Math.floor(seconds) : 0
    const hours = Math.floor(total / 3600)
    const minutes = Math.floor((total % 3600) / 60)
    const remainSeconds = total % 60
    if (hours) {
        return {
            value: numberFormat.format(hours),
            unit: '小时',
            detail: minutes ? `${minutes}分钟` : ''
        }
    }
    if (minutes) {
        return {
            value: numberFormat.format(minutes),
            unit: '分钟',
            detail: remainSeconds ? `${remainSeconds}秒` : ''
        }
    }
    return {
        value: numberFormat.format(total),
        unit: '秒',
        detail: ''
    }
}

export function genreBreakdown(stats) {
    const rows = genreRows(stats)
    const total = rows.reduce((sum, row) => sum + row.seconds, 0)
    if (!total) return []
    return rows.map((row) => ({
        ...row,
        percent: Math.max(1, Math.round((row.seconds / total) * 100))
    }))
}

export function peakSeasonName(rows) {
    let best = null
    for (const row of rows ?? []) {
        if (row?.seconds > 0 && (!best || row.seconds > best.seconds)) {
            best = row
        }
    }
    return best ? best.name : ''
}

export function personaTitle(portrait) {
    const tags = portrait?.tags ?? []
    const text = tags.map((t) => t?.label ?? '').join(' ')
    const isNight = tags.some((tag) => tag?.label === '深夜听众')
    const isRepeat = /repeat|循环|重温|单曲/i.test(text)
    const isFolk = /民谣|folk/i.test(text)
    const hasGenre = /genre|曲风|流派|偏爱/i.test(text)

    if (isNight && isFolk) return '星夜民谣漫游者'
    if (isNight && isRepeat) return '深夜循环收藏家'
    if (isRepeat && isFolk) return '民谣单曲守望者'
    if (isNight) return '凌晨星光听众'
    if (isRepeat) return '旋律回响收藏家'
    if (isFolk || hasGenre) return '曲风漫游诗人'
    return '时光旋律旅人'
}
