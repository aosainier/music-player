export const DEFAULT_EXPIRY_BUFFER_MS = 30_000

export function parseExpiryMs(expiresAt) {
    if (expiresAt == null || expiresAt === '') return null
    if (typeof expiresAt === 'number') return Number.isFinite(expiresAt) ? expiresAt : null
    if (expiresAt instanceof Date) {
        const ms = expiresAt.getTime()
        return Number.isFinite(ms) ? ms : null
    }
    const ms = Date.parse(String(expiresAt))
    return Number.isFinite(ms) ? ms : null
}

export function isPlayUrlExpired(expiresAt, nowMs = Date.now(), bufferMs = DEFAULT_EXPIRY_BUFFER_MS) {
    const expiryMs = parseExpiryMs(expiresAt)
    if (expiryMs === null) return false
    return expiryMs <= nowMs + bufferMs
}

export function isLocalMetadataUrl(url, temporary) {
    return Boolean(!temporary && typeof url === 'string' && url.startsWith('/uploads/'))
}

export function isTemporaryOrMinioUrl(url) {
    if (typeof url !== 'string' || !url) return false
    return url.startsWith('minio://') || url.includes('X-Amz-Signature=')
}

export function createPlaybackUrlManager({
    fetchPlayUrl,
    now = () => Date.now(),
    expiryBufferMs = DEFAULT_EXPIRY_BUFFER_MS
} = {}) {
    let seq = 0
    let activeController = null
    let retryAllowedForCurrentAttempt = true

    function abortActive() {
        if (activeController) {
            activeController.abort()
            activeController = null
        }
    }

    async function resolveForTrack(song, { resetRetry = true } = {}) {
        abortActive()
        const mySeq = ++seq
        if (resetRetry) retryAllowedForCurrentAttempt = true

        const songId = song?.id ?? song?.songId ?? null
        if (songId == null || songId === '') {
            if (song?.url && !String(song.url).startsWith('minio://')) {
                return {
                    stale: false,
                    songId: null,
                    url: song.url,
                    expiresAt: null,
                    expiresInSeconds: null,
                    temporary: false
                }
            }
            throw new Error('当前歌曲缺少可播放地址')
        }

        const controller = new AbortController()
        activeController = controller
        try {
            const data = await fetchPlayUrl(songId, { signal: controller.signal })
            if (mySeq !== seq || controller.signal.aborted) {
                return { stale: true }
            }
            if (!data?.url) {
                throw new Error('未获取到有效播放地址')
            }
            return {
                stale: false,
                songId,
                url: data.url,
                expiresAt: data.expiresAt ?? null,
                expiresInSeconds: data.expiresInSeconds ?? null,
                temporary: Boolean(data.temporary)
            }
        } catch (error) {
            if (mySeq !== seq || controller.signal.aborted || error?.name === 'AbortError' || error?.code === 'ERR_CANCELED') {
                return { stale: true }
            }
            throw error
        } finally {
            if (activeController === controller) {
                activeController = null
            }
        }
    }

    function shouldRefreshBeforePlay(song, currentState) {
        const songId = song?.id ?? song?.songId ?? null
        if (songId == null || songId === '') return false
        if (!currentState?.playUrl) return true
        return isPlayUrlExpired(currentState.playUrlExpiresAt, now(), expiryBufferMs)
    }

    async function refreshAfterError(song, currentState) {
        const songId = song?.id ?? song?.songId ?? null
        const expired = isPlayUrlExpired(currentState?.playUrlExpiresAt, now(), expiryBufferMs)
        if (
            !retryAllowedForCurrentAttempt ||
            songId == null ||
            songId === '' ||
            (!currentState?.playUrlTemporary && !expired)
        ) {
            return { skipped: true, stale: false }
        }
        // 先置 false，防止连续 error 事件触发无限重试。
        retryAllowedForCurrentAttempt = false
        const result = await resolveForTrack(song, { resetRetry: false })
        return { skipped: false, ...result }
    }

    function markPlaybackHealthy() {
        retryAllowedForCurrentAttempt = true
    }

    function cancel() {
        seq += 1
        abortActive()
    }

    return {
        resolveForTrack,
        shouldRefreshBeforePlay,
        refreshAfterError,
        markPlaybackHealthy,
        cancel
    }
}
