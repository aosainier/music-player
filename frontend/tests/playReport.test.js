import test from 'node:test'
import assert from 'node:assert/strict'
import { createPlayReportTracker, flushBeforeAccountChange, registerPlaybackFlush } from '../src/utils/playReport.js'

test('account changes wait for the final partial play with the old identity', async (t) => {
    let user = 42
    const saved = []
    let finish
    const tracker = createPlayReportTracker(assert.fail, () => 'original', (progress) =>
        new Promise((resolve) => {
            finish = () => {
                saved.push([user, progress.playDuration])
                resolve()
            }
        })
    )
    tracker.resume(17, 0)
    const unregister = registerPlaybackFlush(() => {
        tracker.sample(12, 240)
        tracker.flush()
    })
    t.after(unregister)
    const switching = flushBeforeAccountChange().then(() => { user = 43 })
    await Promise.resolve()
    assert.equal(user, 42)
    finish()
    await switching
    assert.deepEqual(saved, [[42, 12]])
    assert.equal(user, 43)
})

test('a stalled progress request cannot block logout indefinitely', async (t) => {
    let finish
    const tracker = createPlayReportTracker(assert.fail, () => 'slow', () =>
        new Promise((resolve) => { finish = resolve })
    )
    tracker.resume(17, 0)
    tracker.suspend(12, 240)
    t.after(() => finish())
    await flushBeforeAccountChange(10)
})

function fixture() {
    const reports = []
    const tracker = createPlayReportTracker(
        (report) => reports.push(report),
        () => 'event-1'
    )
    return { reports, tracker }
}

test('an attempt reports once, and only after playing reaches thirty seconds', () => {
    const { reports, tracker } = fixture()
    tracker.reset(17)
    tracker.sample(50, 120)
    tracker.resume(17, 0)
    tracker.sample(29.99, 120)
    assert.deepEqual(reports, [])

    tracker.sample(30, 120)
    tracker.suspend(34, 120)
    tracker.resume(17, 34)
    tracker.sample(50, 120)
    assert.deepEqual(reports, [
        { eventId: 'event-1', songId: 17, playDuration: 30, songDuration: 120 }
    ])
})

const midnight = Date.parse('2027-01-01T00:00:00+08:00')
const hour = 3600000

function progressFixture(clock = () => midnight + 10000) {
    const reports = []
    const progress = []
    let sequence = 0
    const tracker = createPlayReportTracker(
        (report) => reports.push(report),
        () => `event-${++sequence}`,
        (snapshot) => progress.push(snapshot),
        clock
    )
    return { reports, progress, tracker }
}

test('a four-minute track produces one valid play and eight cumulative checkpoints', () => {
    const { reports, progress, tracker } = progressFixture()
    tracker.resume(17, 0)
    for (let position = 1; position <= 240; position++) tracker.sample(position, 240)
    tracker.suspend(240, 240)
    tracker.reset(null)
    assert.deepEqual(reports, [{ eventId: 'event-1', songId: 17, playDuration: 30, songDuration: 240 }])
    assert.deepEqual(progress.map((item) => item.playDuration), [30, 60, 90, 120, 150, 180, 210, 240])
    assert.equal(progress.every((item) => item.eventId === 'event-1'), true)
    for (const snapshot of progress) {
        assert.equal(snapshot.listeningHours[0].seconds, snapshot.playDuration)
    }
})

test('a single active sample splits at Beijing New Year with immutable cumulative snapshots', () => {
    let now = midnight - 12500
    const { reports, progress, tracker } = progressFixture(() => now)
    tracker.resume(17, 0)
    now += 30000
    tracker.sample(30, 240)
    now += 10250
    tracker.suspend(40.25, 240)

    const december = { hourStart: midnight - hour, seconds: 12, lastPlayedAt: midnight - 1 }
    assert.deepEqual(progress[0].listeningHours, [
        december,
        { hourStart: midnight, seconds: 18, lastPlayedAt: midnight + 17500 }
    ])
    assert.deepEqual(progress[1].listeningHours, [
        december,
        { hourStart: midnight, seconds: 28, lastPlayedAt: now }
    ])
    assert.equal(reports.length, 1)
    assert.equal('listeningHours' in reports[0], false)
})

test('pause and seek gaps earn no hours, carrying subsecond progress across a leap day', () => {
    const boundary = Date.parse('2024-03-01T00:00:00+08:00')
    let now = boundary - 1750
    const { progress, tracker } = progressFixture(() => now)
    tracker.resume(17, 0)
    now = boundary
    tracker.suspend(1.75, 240)
    now += 3 * hour
    tracker.resume(17, 115)
    now += 250
    tracker.suspend(115.25, 240)
    assert.deepEqual(progress[1].listeningHours, [
        { hourStart: boundary - hour, seconds: 1, lastPlayedAt: boundary - 1 },
        { hourStart: boundary + 3 * hour, seconds: 1, lastPlayedAt: now }
    ])
})

test('a session exceeding 48 occupied hours still sends its full duration without partial buckets', () => {
    let now = midnight
    const { progress, tracker } = progressFixture(() => now)
    for (let index = 0; index < 49; index++) {
        now = midnight + index * hour
        tracker.resume(17, 0)
        now += 1000
        tracker.suspend(1, 240)
    }
    assert.equal(progress[47].listeningHours.length, 48)
    assert.equal(progress[48].playDuration, 49)
    assert.equal('listeningHours' in progress[48], false)
})

test('switch and pagehide settle partial sessions even when no play counts', () => {
    const { reports, progress, tracker } = progressFixture()
    tracker.resume(17, 42)
    tracker.sample(47.7, 90)
    tracker.flush()
    tracker.flush()
    tracker.sample(49.1, 90)
    tracker.reset(18)
    tracker.resume(18, 0)
    tracker.suspend(3.2, 45)
    tracker.reset(null)
    assert.deepEqual(reports, [])
    assert.deepEqual(progress.map(({ listeningHours, ...payload }) => payload), [
        { eventId: 'event-1', songId: 17, playDuration: 5, songDuration: 90 },
        { eventId: 'event-1', songId: 17, playDuration: 7, songDuration: 90 },
        { eventId: 'event-2', songId: 18, playDuration: 3, songDuration: 45 }
    ])
    assert.deepEqual(progress[2].listeningHours, [
        { hourStart: midnight, seconds: 3, lastPlayedAt: midnight + 10000 }
    ])
})

test('seeking and stalls exclude gaps while reheard audio and fractional segments accumulate', () => {
    const { reports, progress, tracker } = progressFixture()
    tracker.resume(17, 0)
    tracker.sample(0.75, 40)
    tracker.suspend()
    tracker.sample(32, 40)
    tracker.resume(17, 32)
    tracker.suspend(32.25, 40)
    tracker.resume(17, 0)
    tracker.sample(30, 40)
    tracker.suspend(40, 40)
    assert.deepEqual(progress.map((item) => item.playDuration), [1, 31, 41])
    assert.equal(reports.length, 1)
    assert.equal(reports[0].eventId, progress[2].eventId)
})

test('paused, buffering and scrubbing samples add nothing to genuine played segments', () => {
    const { reports, tracker } = fixture()
    tracker.resume(17, 10)
    tracker.sample(18, 120)
    tracker.suspend(20, 120)
    tracker.sample(35, 120)

    tracker.resume(17, 40)
    tracker.suspend(44, 120)
    tracker.sample(60, 120)
    tracker.resume(17, 44)
    tracker.sample(50, 120)

    tracker.suspend()
    tracker.sample(80, 120)
    tracker.resume(17, 5)
    tracker.sample(14.75, 120)
    assert.deepEqual(reports, [])
    tracker.sample(15, 120)
    assert.equal(reports[0]?.playDuration, 30)
})

test('a backwards position reanchors without subtracting time already heard', () => {
    const { reports, tracker } = fixture()
    tracker.resume(17, 20)
    tracker.sample(39, 90)
    tracker.sample(2, 90)
    tracker.sample(13, 90)
    assert.equal(reports[0]?.playDuration, 30)
})

test('suspending playback can settle the final genuine sample at the threshold', () => {
    const { reports, tracker } = fixture()
    tracker.resume(17, 0)
    tracker.sample(29.5, 60)
    tracker.suspend(30, 60)
    tracker.suspend(31, 60)
    assert.deepEqual(reports, [
        { eventId: 'event-1', songId: 17, playDuration: 30, songDuration: 60 }
    ])
})

test('restarting the same song or switching songs creates distinct attempts at reset', () => {
    const reports = []
    let generated = 0
    const tracker = createPlayReportTracker(
        (report) => reports.push(report),
        () => `event-${++generated}`
    )
    tracker.reset(17)
    assert.equal(generated, 1)
    tracker.resume(17, 0)
    tracker.sample(15, 90)

    tracker.reset(17)
    assert.equal(generated, 2)
    tracker.resume(17, 0)
    tracker.sample(15, 90)
    assert.deepEqual(reports, [])
    tracker.sample(30, 90)

    tracker.reset(18)
    tracker.resume(18, 0)
    tracker.sample(30, 90)
    tracker.reset(null)
    tracker.sample(100, 150)
    assert.deepEqual(
        reports.map(({ eventId, songId }) => [eventId, songId]),
        [
            ['event-2', 17],
            ['event-3', 18]
        ]
    )
    assert.equal(generated, 3)
})

test('a short song reports at its exact halfway point with whole seconds accepted by the API', () => {
    for (const [duration, threshold, playDuration, songDuration] of [
        [31, 15.5, 16, 31],
        [59.5, 29.75, 30, 60],
        [0.8, 0.4, 1, 1]
    ]) {
        const { reports, tracker } = fixture()
        tracker.resume(17, 0)
        tracker.sample(threshold - 0.01, duration)
        assert.deepEqual(reports, [])
        tracker.sample(threshold, duration)
        assert.deepEqual(reports, [{ eventId: 'event-1', songId: 17, playDuration, songDuration }])
    }
})

test('fractional segments report at an exact threshold despite floating-point rounding', () => {
    const { reports, tracker } = fixture()
    tracker.resume(17, 0.01)
    tracker.suspend(0.02, 31)
    tracker.resume(17, 0.05)
    tracker.sample(15.54, 31)
    assert.equal(reports[0]?.playDuration, 16)
})

test('invalid duration or position never produces an invalid report', () => {
    const { reports, tracker } = fixture()
    tracker.resume(17, NaN)
    tracker.sample(40, 120)
    tracker.resume(17, 0)
    tracker.sample(40, NaN)
    tracker.sample(40, Infinity)
    tracker.sample(40, 0)
    tracker.sample(Infinity, 120)
    assert.deepEqual(reports, [])

    tracker.sample(40, 120)
    assert.equal(reports[0]?.playDuration, 40)
})

test('UUID fallback sets the version and variant bits when randomUUID is unavailable', (t) => {
    const original = Object.getOwnPropertyDescriptor(globalThis, 'crypto')
    Object.defineProperty(globalThis, 'crypto', {
        configurable: true,
        value: { getRandomValues: (bytes) => bytes.fill(0xff) }
    })
    t.after(() => Object.defineProperty(globalThis, 'crypto', original))

    const reports = []
    const tracker = createPlayReportTracker((report) => reports.push(report))
    tracker.resume(17, 0)
    tracker.sample(30, 120)

    assert.equal(reports[0]?.eventId, 'ffffffff-ffff-4fff-bfff-ffffffffffff')
})
