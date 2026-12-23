package com.example.firstspringboot.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.firstspringboot.entity.UserThemePlaylist;
import com.example.firstspringboot.vo.UserThemePlaylistVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface UserThemePlaylistMapper extends BaseMapper<UserThemePlaylist> {

    @Select("""
            SELECT p.id, p.title, p.query_text AS query, COUNT(s.id) AS songCount, p.created_at AS createdAt
            FROM user_theme_playlist p
            LEFT JOIN user_theme_playlist_song r ON r.playlist_id = p.id
            LEFT JOIN song s ON s.id = r.song_id AND s.audit_status = 'APPROVED'
                 AND s.publish_status = 'ONLINE' AND s.moderation_status = 'NORMAL'
            WHERE p.user_id = #{userId}
            GROUP BY p.id, p.title, p.query_text, p.created_at
            ORDER BY p.id DESC
            """)
    List<UserThemePlaylistVO> listOwned(long userId);
}
