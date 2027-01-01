package com.example.firstspringboot.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 用户主题歌单
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class UserThemePlaylistVO {

    private Long id;

    private String title;

    /** 生成歌单时的搜索内容 */
    private String query;

    /** 当前可见的歌曲数量 */
    private long songCount;

    private LocalDateTime createdAt;

    /** 创建和详情接口返回可见歌曲，列表接口省略此字段 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private List<SongVO> songs;
}
