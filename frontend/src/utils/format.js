/** 秒 -> mm:ss；空值显示 -- */
export function formatDuration(seconds) {
    if (seconds === null || seconds === undefined || Number.isNaN(Number(seconds))) return '--'
    const s = Math.round(Number(seconds))
    const m = Math.floor(s / 60)
    return `${String(m).padStart(2, '0')}:${String(s % 60).padStart(2, '0')}`
}

/** 数量显示：≥1万缩写为 x.x万（爱心/评论计数通用） */
export function formatCount(value) {
    const n = Number(value) || 0
    return n > 9999 ? `${(n / 10000).toFixed(1)}万` : String(n)
}
