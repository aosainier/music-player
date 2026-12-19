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

export function createPlayReportTracker(onReport, createEventId = createPlayEventId) {
    let attempt = null

    function reset(songId) {
        attempt =
            songId == null
                ? null
                : {
                      songId,
                      eventId: createEventId(),
                      effectiveSeconds: 0,
                      hasReported: false,
                      position: null
                  }
    }

    function resume(songId, position) {
        if (songId == null || !Number.isFinite(position)) return
        if (attempt?.songId !== songId) reset(songId)
        if (attempt.position === null) attempt.position = position
    }

    function sample(position, duration) {
        if (
            !attempt ||
            attempt.hasReported ||
            attempt.position === null ||
            !Number.isFinite(position)
        )
            return

        attempt.effectiveSeconds += Math.max(0, position - attempt.position)
        attempt.position = position
        if (!Number.isFinite(duration) || duration <= 0) return

        const threshold = duration >= 60 ? 30 : duration / 2
        // Fractional media positions can sum to just below their mathematical total.
        if (attempt.effectiveSeconds === 0 || attempt.effectiveSeconds + 1e-9 < threshold) return

        const songDuration = Math.ceil(duration)
        // Preserve the exact local threshold while sending whole seconds accepted by the API.
        const minimumReportSeconds = songDuration >= 60 ? 30 : Math.ceil(songDuration / 2)
        const playDuration = Math.max(Math.floor(attempt.effectiveSeconds), minimumReportSeconds)
        attempt.hasReported = true
        onReport({ eventId: attempt.eventId, songId: attempt.songId, playDuration, songDuration })
    }

    function suspend(position, duration) {
        sample(position, duration)
        if (attempt) attempt.position = null
    }

    return { reset, resume, sample, suspend }
}
