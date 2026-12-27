import test from 'node:test'
import assert from 'node:assert/strict'
import {
    chapters,
    durationHero,
    formatDuration,
    genreBreakdown,
    genreRows,
    peakSeasonName,
    personaTitle,
    seasonRows,
    swipeStep,
    topTracks
} from '../src/utils/annualStory.js'

test('complete reports follow the ten-page story order', () => {
    const stats = {
        totalDurationSeconds: 60,
        totalPlayCount: 2,
        favoriteArtist: { artist: '歌手' },
        topSongs: [{ name: '单曲', playCount: 2 }],
        latestNightPlay: { lastPlayedAt: '2025-02-15T02:15:00' },
        genres: { 民谣: { seconds: 60 } },
        seasonal: { 冬: { seconds: 60 } }
    }
    assert.deepEqual(chapters({ stats, portrait: { message: '年度寄语' } }), [
        'cover',
        'overview',
        'artist',
        'song',
        'top',
        'night',
        'genres',
        'seasons',
        'portrait',
        'share'
    ])
})

test('empty data stops at cover, short listens retain their template message', () => {
    const portrait = { sufficientData: false, message: '模板寄语' }
    assert.deepEqual(chapters(null), ['cover'])
    assert.deepEqual(chapters({ empty: true, stats: {}, portrait }), ['cover'])
    const stats = { totalDurationSeconds: 5, genres: { 未标注: { seconds: 5 } } }
    assert.deepEqual(chapters({ stats, portrait }), ['cover', 'overview', 'portrait', 'share'])
})

test('missing track names are skipped without replacing the top single', () => {
    const track = { name: '仍有歌名', playCount: 1 }
    const stats = {
        totalPlayCount: 3,
        topSongs: [{ name: null, playCount: 2 }, track, { name: '短听', playCount: 0 }]
    }
    assert.deepEqual(chapters({ stats }), ['cover', 'overview', 'top', 'share'])
    assert.deepEqual(topTracks(stats), [track])
    assert.equal(stats.topSongs[0].name, null)
})

test('genre ranking omits missing labels and season order ignores stored key order', () => {
    const genres = Object.fromEntries(
        ['A', 'C', 'D', 'B', 'F', 'E'].map((name, i) => [name, { seconds: i + 1 }])
    )
    genres.未标注 = { seconds: 80 }
    assert.deepEqual(
        genreRows({ genres }).map((row) => row.name),
        ['E', 'F', 'B', 'D', 'C']
    )
    assert.deepEqual(seasonRows({ seasonal: { 冬: { seconds: 9 }, 春: { seconds: 3 } } }), [
        { name: '春', seconds: 3 },
        { name: '夏', seconds: 0 },
        { name: '秋', seconds: 0 },
        { name: '冬', seconds: 9 }
    ])
})

test('duration displays two meaningful units at most', () => {
    assert.deepEqual([0, 5, 60, 65, 3600, 3661].map(formatDuration), [
        '0秒',
        '5秒',
        '1分钟',
        '1分钟5秒',
        '1小时',
        '1小时1分钟'
    ])
})

test('only deliberate horizontal swipes turn pages', () => {
    assert.equal(swipeStep(-52, 20), 1)
    assert.equal(swipeStep(90, -10), -1)
    assert.equal(swipeStep(45, 0), 0)
    assert.equal(swipeStep(-55, 60), 0)
})

test('durationHero splits hours, minutes and seconds cleanly', () => {
    assert.deepEqual(durationHero(0), { value: '0', unit: '秒', detail: '' })
    assert.deepEqual(durationHero(45), { value: '45', unit: '秒', detail: '' })
    assert.deepEqual(durationHero(125), { value: '2', unit: '分钟', detail: '5秒' })
    assert.deepEqual(durationHero(3661), { value: '1', unit: '小时', detail: '1分钟' })
    assert.deepEqual(durationHero(360000), { value: '100', unit: '小时', detail: '' })
})

test('genreBreakdown computes rounded percentages and keeps minimum 1%', () => {
    const result = genreBreakdown({
        genres: {
            民谣: { seconds: 99 },
            古典: { seconds: 1 },
            未标注: { seconds: 50 }
        }
    })
    assert.deepEqual(result, [
        { name: '民谣', seconds: 99, percent: 99 },
        { name: '古典', seconds: 1, percent: 1 }
    ])
    assert.deepEqual(genreBreakdown({ genres: {} }), [])
})

test('peakSeasonName returns strongest non-zero season or empty string', () => {
    assert.equal(
        peakSeasonName([
            { name: '春', seconds: 10 },
            { name: '秋', seconds: 42 },
            { name: '冬', seconds: 15 }
        ]),
        '秋'
    )
    assert.equal(peakSeasonName([{ name: '春', seconds: 0 }]), '')
})

test('personaTitle maps portrait tags to poetic Chinese titles', () => {
    assert.equal(
        personaTitle({
            tags: [
                { dimension: 'night', label: '深夜听众' },
                { dimension: 'genre', label: '偏爱民谣' }
            ]
        }),
        '星夜民谣漫游者'
    )
    assert.equal(
        personaTitle({
            tags: [
                { dimension: 'night', label: '深夜听众' },
                { dimension: 'repeat', label: '循环听众' }
            ]
        }),
        '深夜循环收藏家'
    )
    assert.equal(personaTitle({ tags: [] }), '时光旋律旅人')
})
