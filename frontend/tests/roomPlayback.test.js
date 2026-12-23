import assert from 'node:assert/strict'
import test from 'node:test'
import {
    acceptsRoomSnapshot,
    nextRoomSong,
    roomClockOffset,
    roomPosition,
    shouldSyncRoomPosition
} from '../src/utils/roomPlayback.js'

test('uses half the measured round trip to align the server clock and compensate playback', () => {
    const serverOffset = roomClockOffset(10_650, 10_000, 10_300)
    assert.equal(serverOffset, 500)
    const snapshot = { playing: true, position: 15, updatedAt: 10_550 }
    assert.equal(roomPosition(snapshot, 10_300 + serverOffset), 15.25)
    assert.equal(roomPosition({ ...snapshot, playing: false }, 16_000), 15)
    assert.equal(roomPosition(snapshot, 10_000), 15)
    assert.equal(roomClockOffset(10_650, 10_300, 10_000), null)
})

test('accepts updated snapshots and ignores out-of-order or other-room broadcasts', () => {
    const current = { code: 'ABCD2345', revision: 2, queue: [], members: [] }
    assert.equal(acceptsRoomSnapshot(null, current), true)
    assert.equal(acceptsRoomSnapshot(current, { ...current, revision: 3 }), true)
    assert.equal(acceptsRoomSnapshot(current, { ...current, revision: 1 }), false)
    assert.equal(acceptsRoomSnapshot(current, { ...current, code: 'ABCD2346' }), false)
    assert.equal(acceptsRoomSnapshot(current, { ...current, queue: null }), false)
})

test('corrects an explicit seek sooner than normal playback drift', () => {
    assert.equal(shouldSyncRoomPosition(30, 30.5), false)
    assert.equal(shouldSyncRoomPosition(30, 30.5, true), true)
    assert.equal(shouldSyncRoomPosition(30, 32), true)
})

test('continues in server queue order and stops at each end', () => {
    const queue = [{ id: 1 }, { id: 2 }]
    assert.deepEqual(nextRoomSong({ queue, songId: '1' }, 1), queue[1])
    assert.equal(nextRoomSong({ queue, songId: 1 }, -1), null)
    assert.equal(nextRoomSong({ queue, songId: 2 }, 1), null)
})
