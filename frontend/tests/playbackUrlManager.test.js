import test from 'node:test'
import assert from 'node:assert/strict'
import {
    createPlaybackUrlManager,
    isLocalMetadataUrl,
    isPlayUrlExpired,
    isTemporaryOrMinioUrl
} from '../src/utils/playbackUrlManager.js'
import { createPlayReportTracker } from '../src/utils/playReport.js'

test('resolves temporary presigned URL and local path correctly', async () => {
    const manager = createPlaybackUrlManager({
        fetchPlayUrl: async (id) => {
            if (id === 10) {
                return {
                    songId: 10,
                    url: 'https://cdn.example.com/music-audio/10.mp3?X-Amz-Signature=sig1',
                    expiresAt: '2026-12-20T10:15:00Z',
                    expiresInSeconds: 900,
                    temporary: true
                }
            }
            return {
                songId: 1,
                url: '/uploads/music/legacy.mp3',
                expiresAt: null,
                expiresInSeconds: null,
                temporary: false
            }
        }
    })

    const minioRes = await manager.resolveForTrack({ id: 10 })
    assert.equal(minioRes.stale, false)
    assert.equal(minioRes.temporary, true)
    assert.equal(minioRes.expiresInSeconds, 900)
    assert.equal(isLocalMetadataUrl(minioRes.url, minioRes.temporary), false)
    assert.equal(isTemporaryOrMinioUrl(minioRes.url), true)

    const localRes = await manager.resolveForTrack({ id: 1 })
    assert.equal(localRes.stale, false)
    assert.equal(localRes.temporary, false)
    assert.equal(localRes.url, '/uploads/music/legacy.mp3')
    assert.equal(isLocalMetadataUrl(localRes.url, localRes.temporary), true)
    assert.equal(isTemporaryOrMinioUrl(localRes.url), false)
})

test('discards late response and aborts signal when switching tracks', async () => {
    const signals = []
    let resolveFirst
    const manager = createPlaybackUrlManager({
        fetchPlayUrl: (id, { signal }) => {
            signals.push(signal)
            if (id === 1) {
                return new Promise((resolve) => {
                    resolveFirst = resolve
                })
            }
            return Promise.resolve({ songId: 2, url: '/uploads/music/2.mp3', temporary: false })
        }
    })

    const firstPromise = manager.resolveForTrack({ id: 1 })
    const secondRes = await manager.resolveForTrack({ id: 2 })
    assert.equal(signals[0].aborted, true)
    assert.equal(secondRes.stale, false)
    assert.equal(secondRes.songId, 2)

    resolveFirst({ songId: 1, url: '/uploads/music/1.mp3', temporary: false })
    const firstRes = await firstPromise
    assert.equal(firstRes.stale, true)
})

test('shouldRefreshBeforePlay checks missing URL and expiry buffer', () => {
    const nowMs = Date.parse('2026-12-20T10:14:40Z')
    const manager = createPlaybackUrlManager({
        fetchPlayUrl: async () => ({}),
        now: () => nowMs,
        expiryBufferMs: 30_000
    })

    assert.equal(manager.shouldRefreshBeforePlay({ id: 10 }, { playUrl: '', playUrlExpiresAt: null }), true)
    assert.equal(
        manager.shouldRefreshBeforePlay(
            { id: 10 },
            { playUrl: 'https://cdn/10.mp3', playUrlExpiresAt: '2026-12-20T10:15:00Z' }
        ),
        true
    )
    assert.equal(
        manager.shouldRefreshBeforePlay(
            { id: 10 },
            { playUrl: 'https://cdn/10.mp3', playUrlExpiresAt: '2026-12-20T10:20:00Z' }
        ),
        false
    )
    assert.equal(isPlayUrlExpired(null, nowMs), false)
})

test('refreshAfterError retries once per episode until playback is healthy again', async () => {
    let calls = 0
    const manager = createPlaybackUrlManager({
        fetchPlayUrl: async (id) => {
            calls += 1
            return {
                songId: id,
                url: `https://cdn.example.com/music-audio/${id}.mp3?X-Amz-Signature=s${calls}`,
                expiresAt: '2026-12-20T10:30:00Z',
                expiresInSeconds: 900,
                temporary: true
            }
        }
    })

    const state = { playUrl: 'https://old', playUrlExpiresAt: '2026-12-20T10:00:00Z', playUrlTemporary: true }
    const first = await manager.refreshAfterError({ id: 10 }, state)
    assert.equal(first.skipped, false)
    assert.equal(first.stale, false)
    assert.equal(calls, 1)

    // 连续错误在未恢复播放健康状态前不再重试
    const second = await manager.refreshAfterError({ id: 10 }, state)
    assert.equal(second.skipped, true)
    assert.equal(calls, 1)

    // 恢复播放后再次过期可重新刷新
    manager.markPlaybackHealthy()
    const third = await manager.refreshAfterError({ id: 10 }, state)
    assert.equal(third.skipped, false)
    assert.equal(calls, 2)
})

test('preserves eventId and effectiveSeconds across expiry refresh without double reporting', async () => {
    const reports = []
    const tracker = createPlayReportTracker(
        (report) => reports.push(report),
        () => 'fixed-event-id'
    )
    const manager = createPlaybackUrlManager({
        fetchPlayUrl: async (id) => ({
            songId: id,
            url: `https://cdn.example.com/music-audio/${id}.mp3?X-Amz-Signature=refreshed`,
            expiresAt: '2026-12-20T10:30:00Z',
            expiresInSeconds: 900,
            temporary: true
        })
    })

    // 开始播放 20 秒
    tracker.reset(10)
    tracker.resume(10, 0)
    tracker.sample(20, 120)

    // 模拟临时地址过期：挂起统计并刷新地址，不 reset
    tracker.suspend(20, 120)
    const refreshed = await manager.refreshAfterError(
        { id: 10 },
        { playUrl: 'https://expired', playUrlTemporary: true, playUrlExpiresAt: '2026-12-20T10:00:00Z' }
    )
    assert.equal(refreshed.skipped, false)

    // 从 20 秒恢复继续播放 10 秒 -> 恰好触发一次上报
    manager.markPlaybackHealthy()
    tracker.resume(10, 20)
    tracker.sample(30, 120)
    tracker.sample(60, 120)

    assert.deepEqual(reports, [
        { eventId: 'fixed-event-id', songId: 10, playDuration: 30, songDuration: 120 }
    ])
})
