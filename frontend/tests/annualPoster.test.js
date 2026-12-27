import test from 'node:test'
import assert from 'node:assert/strict'
import { posterData, posterOptions } from '../src/utils/annualPoster.js'
import { personaTitle } from '../src/utils/annualStory.js'

const report = {
    year: 2024,
    mode: 'SNAPSHOT',
    userId: 999111,
    username: 'private-account',
    stats: {
        listeningDays: 198,
        totalDurationSeconds: 173040,
        totalPlayCount: 962,
        latestNightPlay: { lastPlayedAt: '2024-12-05T04:21:31' },
        favoriteArtist: { artist: '林溪' },
        topSongs: [{ name: '蓝色的风', songId: 987123 }]
    },
    portrait: {
        tags: [{ dimension: 'NIGHT', label: '非深夜为主', reason: '私有统计' }],
        message: '2024 年，你有 198 天在听歌，有效播放 962 次。愿音乐常伴你左右。'
    }
}

test('poster projects only selected fields for all 128 combinations', () => {
    const keys = posterOptions(report).map(item => item.key)
    const values = ['198', '48小时4分钟', '962', '林溪', '蓝色的风', '非深夜为主', '愿音乐常伴你左右。']
    assert.equal(keys.length, 7)
    for (let mask = 0; mask < 128; mask++) {
        const selected = keys.filter((_, i) => mask & (1 << i))
        const data = JSON.stringify(posterData(report, [...selected, 'userId', 'latestNightPlay']))
        assert.doesNotMatch(data, /999111|987123|private-account|04:21|私有统计/)
        values.forEach((value, i) => assert.equal(data.includes(value), selected.includes(keys[i])))
    }
})

test('missing artist, song and persona are omitted and sparse listening hints remain private', () => {
    const sparse = {
        ...report,
        stats: { ...report.stats, favoriteArtist: null, topSongs: [{ name: null }] },
        portrait: { tags: [], message: '2024 年，你有 2 天在听歌，有效播放 7 次。' }
    }
    const fields = posterOptions(sparse).map(item => item.key)
    assert.deepEqual(fields, ['days', 'duration', 'plays', 'message'])
    assert.doesNotMatch(posterData(sparse, ['message']).message, /\d/)
    assert.equal(posterData(sparse, []).message, '')
})

test('negative NIGHT label does not produce a night persona on the poster', () => {
    assert.equal(personaTitle(report.portrait), '时光旋律旅人')
})
