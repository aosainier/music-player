package com.example.firstspringboot.vo;

import lombok.Data;

/**
 * 歌曲喜欢状态与总数，未登录时 liked 恒为 false。
 */
@Data
public class SongLikeVO {

    private boolean liked;

    private Long likeCount;
}
