const LINE_TIME = /^\[(\d{1,3}):([0-5]\d)(?:[.:](\d{1,3}))?\](.*)$/
export const MAX_TIMESTAMP_MS = 59_999_999

export function parseEditableLyrics(lrc) {
    return (lrc || '').split(/\r?\n/).filter((line) => line !== '').map((line, key) => {
        const match = line.trim().match(LINE_TIME)
        if (!match || !match[4].trim()) return { key, raw: line }
        const milliseconds = Number((match[3] || '').padEnd(3, '0'))
        return {
            key, text: match[4].trim(),
            timestampMs: Number(match[1]) * 60_000 + Number(match[2]) * 1000 + milliseconds
        }
    })
}

export function renderEditableLyrics(lines) {
    const parts = lines.map((line) => {
        if ('raw' in line) return line.raw
        if (!validLyricLine(line)) throw new Error('请输入有效的时间戳和单行歌词')
        const minutes = String(Math.floor(line.timestampMs / 60_000)).padStart(2, '0')
        const seconds = String(Math.floor(line.timestampMs / 1000) % 60).padStart(2, '0')
        const milliseconds = String(line.timestampMs % 1000).padStart(3, '0')
        return `[${minutes}:${seconds}.${milliseconds}]${line.text.trim()}`
    })
    return parts.join('\n')
}

export function validLyricLine(line) {
    return Number.isInteger(line.timestampMs) && line.timestampMs >= 0 &&
        line.timestampMs <= MAX_TIMESTAMP_MS && Boolean(line.text?.trim()) && !/[\r\n]/.test(line.text)
}

export function lyricPreviewRange(timestampMs, lines, offset) {
    if (!Number.isInteger(timestampMs) || timestampMs < 0 || timestampMs > MAX_TIMESTAMP_MS) return null
    const lineStart = timestampMs / 1000 + offset
    const start = Math.max(0, lineStart)
    let end = Infinity
    for (const line of lines) {
        if (!Number.isInteger(line.timestampMs) || line.timestampMs <= timestampMs) continue
        end = Math.min(end, line.timestampMs / 1000 + offset)
    }
    if (!Number.isFinite(end)) end = lineStart + 4
    return end > start ? { start, end } : null
}
