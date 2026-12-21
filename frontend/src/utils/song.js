/**
 * 生成歌曲唯一标识。
 * 有歌曲 ID 时统一按 ID 标识，避免临时签名 URL 与 minio:// 地址不一致导致状态不同步。
 */
export const getSongKey = (song) => {
    if (!song) return ''
    const id = song.id ?? song.songId
    if (id != null && id !== '') return String(id)
    return `${song.name || ''}_${song.artist || ''}_${song.url || ''}`
}
