/**
 * 生成歌曲唯一标识
 * 不同列表（热门歌曲 / 新歌推荐）可能出现相同 id，需用完整字段区分
 */
export const getSongKey = (song) => {
    if (!song) return ''
    return `${song.id || ''}_${song.name || ''}_${song.artist || ''}_${song.url || ''}`
}
