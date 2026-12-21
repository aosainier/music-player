import assert from 'node:assert/strict'
import { test } from 'node:test'
import { createLyricLoader } from '../src/utils/lyricLoader.js'

function deferred() {
    let resolve
    let reject
    const promise = new Promise((res, rej) => {
        resolve = res
        reject = rej
    })
    return { promise, resolve, reject }
}

function harness({ song, visible = true, fetchLyric }) {
    const state = {
        song,
        visible,
        lyrics: [],
        offset: 0,
        status: '',
        error: '',
        loading: false,
        resets: 0,
        placeholders: 0,
        scheduled: []
    }
    const loader = createLyricLoader({
        fetchLyric,
        isVisible: () => state.visible,
        getSong: () => state.song,
        getSongKey: (s) => String(s?.id ?? s?.songId ?? s?.url ?? ''),
        onPlaceholder: () => {
            state.placeholders++
            state.lyrics = []
        },
        onReset: () => {
            state.resets++
            state.lyrics = []
            state.offset = 0
            state.error = ''
        },
        onLoadingChange: (loading) => {
            state.loading = loading
        },
        onLoaded: ({ lyrics, offset, status }) => {
            state.lyrics = lyrics
            state.offset = offset
            state.status = status || ''
            state.error = lyrics.length === 0 ? '暂时没有歌词' : ''
        },
        onPollResult: ({ lyrics, offset, status }) => {
            if (lyrics.length) {
                state.lyrics = lyrics
                state.offset = offset
                state.error = ''
            } else if (status === 'review') {
                state.error = '歌词待复核'
            }
        },
        onError: () => {
            state.error = '歌词加载失败'
        },
        schedulePoll: (fn) => {
            state.scheduled.push(fn)
            return state.scheduled.length
        },
        clearPoll: () => {}
    })
    return { state, loader }
}

test('in-place audio recovery reloads lyrics for the open song without reopening', async () => {
    const song1 = { id: 1, name: '测试歌曲', url: '/uploads/music/test.mp3' }
    let calls = 0
    const { state, loader } = harness({
        song: song1,
        visible: true,
        fetchLyric: async () => {
            calls++
            if (calls === 1) return { lyrics: [], offset: 0, status: '' }
            return {
                lyrics: [
                    { start: 1, text: '清晨的光落在窗台' },
                    { start: 5, text: '微风翻动旧书页' }
                ],
                offset: 0,
                status: 'ready'
            }
        }
    })

    await loader.load()
    assert.equal(state.lyrics.length, 0)
    assert.equal(state.error, '暂时没有歌词')

    await loader.handleAudioRecovered()
    assert.equal(calls, 2)
    assert.deepEqual(
        state.lyrics.map((l) => l.text),
        ['清晨的光落在窗台', '微风翻动旧书页']
    )
    assert.equal(state.error, '')
    assert.equal(state.loading, false)
})

test('audio recovery does not fetch when lyric panel is closed', async () => {
    let calls = 0
    const { loader } = harness({
        song: { id: 1, name: '测试歌曲', url: '/uploads/music/test.mp3' },
        visible: false,
        fetchLyric: async () => {
            calls++
            return { lyrics: [], offset: 0, status: '' }
        }
    })

    const ran = await loader.handleAudioRecovered()
    assert.equal(ran, false)
    assert.equal(calls, 0)
})

test('normal track switch loads lyrics for the new song', async () => {
    const song1 = { id: 1, name: 'Song 1', url: '/uploads/music/1.mp3' }
    const song2 = { id: 2, name: 'Song 2', url: '/uploads/music/2.mp3' }
    const { state, loader } = harness({
        song: song1,
        fetchLyric: async (s) => ({
            lyrics: [{ start: 1, text: `lyric-${s.id}` }],
            offset: s.id,
            status: 'ready'
        })
    })

    await loader.load()
    assert.deepEqual(
        state.lyrics.map((l) => l.text),
        ['lyric-1']
    )

    state.song = song2
    await loader.load()
    assert.deepEqual(
        state.lyrics.map((l) => l.text),
        ['lyric-2']
    )
    assert.equal(state.offset, 2)
})

test('late response from old song cannot overwrite newly switched song', async () => {
    const song1 = { id: 1, name: 'Song 1', url: '/uploads/music/1.mp3' }
    const song2 = { id: 2, name: 'Song 2', url: '/uploads/music/2.mp3' }
    const pending1 = deferred()
    const pending2 = deferred()
    const { state, loader } = harness({
        song: song1,
        fetchLyric: (s) => (s.id === 1 ? pending1.promise : pending2.promise)
    })

    const load1 = loader.load()
    state.song = song2
    const load2 = loader.load()

    pending2.resolve({
        lyrics: [{ start: 1, text: 'new-song-line' }],
        offset: 0.5,
        status: 'ready'
    })
    assert.equal(await load2, true)
    assert.deepEqual(
        state.lyrics.map((l) => l.text),
        ['new-song-line']
    )
    assert.equal(state.loading, false)

    pending1.resolve({
        lyrics: [{ start: 1, text: 'stale-old-song-line' }],
        offset: 9,
        status: 'ready'
    })
    assert.equal(await load1, false)
    assert.deepEqual(
        state.lyrics.map((l) => l.text),
        ['new-song-line']
    )
    assert.equal(state.offset, 0.5)
    assert.equal(state.loading, false)
})

test('late rejection from old song cannot overwrite new song with an error', async () => {
    const song1 = { id: 1, name: 'Song 1', url: '/uploads/music/1.mp3' }
    const song2 = { id: 2, name: 'Song 2', url: '/uploads/music/2.mp3' }
    const pending1 = deferred()
    const pending2 = deferred()
    const { state, loader } = harness({
        song: song1,
        fetchLyric: (s) => (s.id === 1 ? pending1.promise : pending2.promise)
    })

    const load1 = loader.load()
    state.song = song2
    const load2 = loader.load()

    pending2.resolve({
        lyrics: [{ start: 1, text: 'new-song-line' }],
        offset: 0,
        status: 'ready'
    })
    await load2

    pending1.reject(new Error('network timeout'))
    assert.equal(await load1, false)
    assert.equal(state.error, '')
    assert.deepEqual(
        state.lyrics.map((l) => l.text),
        ['new-song-line']
    )
})

test('late response after closing lyric panel is discarded', async () => {
    const song1 = { id: 1, name: 'Song 1', url: '/uploads/music/1.mp3' }
    const pending = deferred()
    const { state, loader } = harness({
        song: song1,
        fetchLyric: () => pending.promise
    })

    const load1 = loader.load()
    state.visible = false
    loader.cancel()
    assert.equal(state.loading, false)

    pending.resolve({
        lyrics: [{ start: 1, text: 'stale-line' }],
        offset: 0,
        status: 'ready'
    })
    assert.equal(await load1, false)
    assert.deepEqual(state.lyrics, [])
})

test('in-flight poll for old song cannot overwrite newly switched song', async () => {
    const song1 = { id: 1, name: 'Song 1', url: '/uploads/music/1.mp3' }
    const song2 = { id: 2, name: 'Song 2', url: '/uploads/music/2.mp3' }
    const pollGate = deferred()
    let song1Calls = 0
    const { state, loader } = harness({
        song: song1,
        fetchLyric: (s) => {
            if (s.id === 1) {
                song1Calls++
                if (song1Calls === 1) return Promise.resolve({ lyrics: [], offset: 0, status: 'pending' })
                return pollGate.promise
            }
            return Promise.resolve({
                lyrics: [{ start: 1, text: 'song2-line' }],
                offset: 0,
                status: 'ready'
            })
        }
    })

    await loader.load()
    assert.equal(state.scheduled.length, 1)

    const pollRun = state.scheduled[0]()
    state.song = song2
    await loader.load()
    assert.deepEqual(
        state.lyrics.map((l) => l.text),
        ['song2-line']
    )

    pollGate.resolve({
        lyrics: [{ start: 1, text: 'stale-poll-song1' }],
        offset: 0,
        status: 'ready'
    })
    await pollRun
    assert.deepEqual(
        state.lyrics.map((l) => l.text),
        ['song2-line']
    )
})
