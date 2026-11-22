-- 评论模块表结构：仅补建缺失表，不删除或修改已有评论数据。
CREATE TABLE IF NOT EXISTS song_comment (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '评论ID',
    song_id BIGINT NOT NULL COMMENT '歌曲ID',
    user_id BIGINT DEFAULT NULL COMMENT '评论用户ID',
    parent_id BIGINT DEFAULT NULL COMMENT '顶层评论ID，NULL表示顶层评论',
    content VARCHAR(1000) NOT NULL COMMENT '正文或删除占位文字',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP COMMENT '发布时间',
    PRIMARY KEY (id),
    KEY idx_song (song_id, parent_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='歌曲评论和回复';

CREATE TABLE IF NOT EXISTS song_comment_like (
    comment_id BIGINT NOT NULL COMMENT '评论ID',
    user_id BIGINT NOT NULL COMMENT '点赞用户ID',
    PRIMARY KEY (comment_id, user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='评论点赞';
