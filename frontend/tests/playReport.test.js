import test from 'node:test'
import assert from 'node:assert/strict'
import { createPlayReportTracker } from '../src/utils/playReport.js'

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
