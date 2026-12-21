/**
 * 歌词加载与轮询控制器：支持切歌取消、过时请求丢弃，以及音频原地恢复后的同曲重拉。
 */
export function isLoadableSong(song) {
    return Boolean(
        song &&
            (song.id ||
                song.songId ||
                (song.name && song.name !== '加载中...' && song.name !== '未知歌曲'))
    )
}

export function createLyricLoader({
    fetchLyric,
    isVisible,
    getSong,
    getSongKey,
    onPlaceholder,
    onReset,
    onLoaded,
    onPollResult,
    onError,
    onLoadingChange,
    schedulePoll = setTimeout,
    clearPoll = clearTimeout,
    pollMs = 5000
}) {
    let reqId = 0
    let pollTimer

    function stopPolling() {
        if (pollTimer !== undefined) {
            clearPoll(pollTimer)
            pollTimer = undefined
        }
    }

    function isCurrent(id, expectedKey) {
        return id === reqId && Boolean(isVisible()) && getSongKey(getSong()) === expectedKey
    }

    function scheduleNextPoll(id, song, expectedKey) {
        pollTimer = schedulePoll(async () => {
            pollTimer = undefined
            if (!isCurrent(id, expectedKey)) return
            try {
                const result = await fetchLyric(song)
                if (!isCurrent(id, expectedKey)) return
                onPollResult(result)
                if (!result.lyrics?.length && (result.status === 'pending' || result.status === 'running')) {
                    scheduleNextPoll(id, song, expectedKey)
                }
            } catch {
                // 轮询失败时保留当前提示，重新打开或恢复时再试。
            }
        }, pollMs)
    }

    function cancel() {
        stopPolling()
        reqId += 1
        onLoadingChange(false)
    }

    async function load() {
        stopPolling()
        if (!isVisible()) return false

        const id = ++reqId
        const song = getSong()
        const expectedKey = getSongKey(song)

        if (!isLoadableSong(song)) {
            onPlaceholder()
            onLoadingChange(false)
            return false
        }

        onReset()
        onLoadingChange(true)
        try {
            const result = await fetchLyric(song)
            if (!isCurrent(id, expectedKey)) return false
            onLoaded(result)
            if (!result.lyrics?.length && (result.status === 'pending' || result.status === 'running')) {
                scheduleNextPoll(id, song, expectedKey)
            }
            return true
        } catch (error) {
            if (isCurrent(id, expectedKey)) {
                onError(error)
            }
            return false
        } finally {
            if (id === reqId) {
                onLoadingChange(false)
            }
        }
    }

    function handleAudioRecovered() {
        if (!isVisible() || !isLoadableSong(getSong())) return Promise.resolve(false)
        return load()
    }

    return { load, cancel, handleAudioRecovered }
}
