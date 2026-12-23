import { shallowRef } from 'vue'

// The room is the source of truth while connected, including for playback controls outside its page.
export const roomPlayback = shallowRef(null)

export function acceptsRoomSnapshot(current, incoming) {
    return Boolean(
        incoming?.code &&
        Array.isArray(incoming.queue) &&
        Array.isArray(incoming.members) &&
        Number.isFinite(incoming.revision) &&
        (!current || (incoming.code === current.code && incoming.revision >= current.revision))
    )
}

export function roomPosition(snapshot, serverNow) {
    const elapsed =
        snapshot.playing && Number.isFinite(snapshot.updatedAt)
            ? Math.max(0, serverNow - snapshot.updatedAt) / 1000
            : 0
    return Math.max(0, Number(snapshot.position) || 0) + elapsed
}

export function shouldSyncRoomPosition(current, target, immediate = false) {
    return Math.abs(current - target) > (immediate ? 0.08 : 1.25)
}

export function roomClockOffset(serverTime, sentAt, receivedAt) {
    if (![serverTime, sentAt, receivedAt].every(Number.isFinite) || receivedAt < sentAt) {
        return null
    }
    return serverTime - (sentAt + receivedAt) / 2
}

export function nextRoomSong(snapshot, direction) {
    const index = snapshot.queue.findIndex((song) => String(song.id) === String(snapshot.songId))
    return snapshot.queue[index + direction] ?? null
}
