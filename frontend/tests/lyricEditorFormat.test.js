import assert from 'node:assert/strict'
import { test } from 'node:test'

import { lyricPreviewRange, parseEditableLyrics, renderEditableLyrics } from '../src/utils/lyricEditorFormat.js'

test('editing text and milliseconds preserves existing LRC metadata', () => {
    const lines = parseEditableLyrics('[ar:Fixture]\n[00:01.25]Old words\n[00:04]Next line')
    assert.equal(lines[1].timestampMs, 1250)
    lines[1].timestampMs = 1375
    lines[1].text = 'New words'

    assert.equal(renderEditableLyrics(lines), '[ar:Fixture]\n[00:01.375]New words\n[00:04.000]Next line')
})

test('line preview uses the next chronological timestamp and the draft offset', () => {
    const lines = parseEditableLyrics('[00:09]Last\n[00:01.25]First\n[00:04]Second')
    assert.deepEqual(lyricPreviewRange(1250, lines, 0.25), { start: 1.5, end: 4.25 })
    assert.deepEqual(lyricPreviewRange(9000, lines, 0.25), { start: 9.25, end: 13.25 })
})

test('line preview clamps negative start and rejects a cleared timestamp', () => {
    const lines = parseEditableLyrics('[00:01]First\n[00:02]Second\n[00:04]Third')
    assert.equal(lyricPreviewRange(1000, lines, -3), null)
    assert.deepEqual(lyricPreviewRange(2000, lines, -3), { start: 0, end: 1 })
    assert.equal(lyricPreviewRange(null, lines, 0), null)
})
