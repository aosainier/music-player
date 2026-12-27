let samplePlayer
const pendingReports = new Set()

export function registerPlaybackFlush(callback) {
    samplePlayer = callback
    return () => {
        if (samplePlayer === callback) samplePlayer = undefined
    }
}

function trackRequest(request) {
    if (!request?.then) return
    pendingReports.add(request)
    const remove = () => pendingReports.delete(request)
    request.then(remove, remove)
}

// 在获取登录锁前提交末段，避免令牌刷新与退出登录互相等待。
export async function flushBeforeAccountChange(timeoutMs = 2000) {
    samplePlayer?.()
    if (!pendingReports.size) return
    let timer
    try {
        await Promise.race([
            Promise.allSettled(pendingReports),
            new Promise((resolve) => { timer = setTimeout(resolve, timeoutMs) })
        ])
    } finally {
        clearTimeout(timer)
    }
}

function createPlayEventId() {
    const crypto = globalThis.crypto
    if (typeof crypto.randomUUID === 'function') return crypto.randomUUID()

    // randomUUID requires a secure context, but getRandomValues also works over HTTP.
    const bytes = crypto.getRandomValues(new Uint8Array(16))
    bytes[6] = (bytes[6] & 0x0f) | 0x40
    bytes[8] = (bytes[8] & 0x3f) | 0x80
    const hex = Array.from(bytes, (byte) => byte.toString(16).padStart(2, '0')).join('')
    return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`
}

const HOUR_MS = 3600000
const wholeSeconds = (seconds) => Math.floor(seconds + 1e-9)

// 在整点处分摊本次音频进度。仅对会话累计值取整，跨小时的零头留到凑足一秒时计入。
function recordHours(attempt, elapsed, now) {
    const start = attempt.sampledAt
    const hours = attempt.hours
    if (!hours || elapsed <= 0) return
    if (now < start || now - start > 48 * HOUR_MS) {
        attempt.hours = null
        return
    }

    let hourStart = Math.floor(start / HOUR_MS) * HOUR_MS
    let accounted = wholeSeconds(attempt.effectiveSeconds)
    do {
        const end = Math.min(now, hourStart + HOUR_MS)
        const fraction = end === now ? 1 : (end - start) / (now - start)
        const total = wholeSeconds(attempt.effectiveSeconds + elapsed * fraction)
        const previous = hours.get(hourStart)
        const seconds = (previous?.seconds ?? 0) + total - accounted
        if (seconds > 0) {
            const lastPlayedAt = Math.min(end, hourStart + HOUR_MS - 1)
            hours.set(hourStart, { hourStart, seconds, lastPlayedAt })
            if (hours.size > 48) {
                attempt.hours = null
                return
            }
        }
        accounted = total
        hourStart += HOUR_MS
    } while (hourStart < now)
}

export function createPlayReportTracker(onReport, createEventId = createPlayEventId, onProgress, clock = Date.now) {
    let attempt = null

    function reset(songId) {
        flush()
        attempt =
            songId == null
                ? null
                : {
                      songId,
                      eventId: createEventId(),
                      effectiveSeconds: 0,
                      hours: new Map(),
                      sampledAt: null,
                      songDuration: 0,
                      lastProgress: 0,
                      hasReported: false,
                      position: null
                  }
    }

    function resume(songId, position) {
        if (songId == null || !Number.isFinite(position)) return
        if (attempt?.songId !== songId) reset(songId)
        if (attempt.position === null) {
            attempt.position = position
            attempt.sampledAt = clock()
        }
    }

    function sample(position, duration) {
        if (!attempt || attempt.position === null || !Number.isFinite(position)) return

        const now = clock()
        const elapsed = Math.max(0, position - attempt.position)
        if (onProgress) recordHours(attempt, elapsed, now)
        attempt.effectiveSeconds += elapsed
        attempt.position = position
        attempt.sampledAt = now
        if (!Number.isFinite(duration) || duration <= 0) return

        const songDuration = Math.ceil(duration)
        attempt.songDuration = songDuration
        if (attempt.effectiveSeconds + 1e-9 >= attempt.lastProgress + 30) flush()
        if (attempt.hasReported) return

        const threshold = duration >= 60 ? 30 : duration / 2
        // Fractional media positions can sum to just below their mathematical total.
        if (attempt.effectiveSeconds === 0 || attempt.effectiveSeconds + 1e-9 < threshold) return

        // Preserve the exact local threshold while sending whole seconds accepted by the API.
        const minimumReportSeconds = songDuration >= 60 ? 30 : Math.ceil(songDuration / 2)
        const playDuration = Math.max(Math.floor(attempt.effectiveSeconds), minimumReportSeconds)
        attempt.hasReported = true
        trackRequest(onReport({ eventId: attempt.eventId, songId: attempt.songId, playDuration, songDuration }))
    }

    // 同一事件只更新累计秒数，暂停和恢复时保留不足一秒的余量。
    function flush() {
        if (!onProgress || !attempt?.songDuration) return
        const playDuration = wholeSeconds(attempt.effectiveSeconds)
        if (playDuration <= attempt.lastProgress) return
        attempt.lastProgress = playDuration
        const { eventId, songId, songDuration } = attempt
        const progress = { eventId, songId, playDuration, songDuration }
        if (attempt.hours) progress.listeningHours = Array.from(attempt.hours.values())
        trackRequest(onProgress(progress))
    }

    function suspend(position, duration) {
        sample(position, duration)
        flush()
        if (attempt) attempt.position = null
    }

    return { reset, resume, sample, suspend, flush }
}
