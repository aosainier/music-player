package com.example.firstspringboot.common;

import java.time.LocalDate;

/**
 * 有效播放记录入库后发布的事件，事务提交成功后由排行榜服务异步处理。
 *
 * @param songId 歌曲ID
 * @param day    按业务时区确定的播放日期，避免异步处理跨日时计入次日榜单
 */
public record SongPlayRecorded(Long songId, LocalDate day) {
}
