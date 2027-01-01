package com.example.firstspringboot.mapper;

import com.example.firstspringboot.dto.LyricExcerptDTO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Collection;
import java.util.List;

@Mapper
public interface ThemeSongMapper {
    @Select("""
            <script>
            SELECT song_id AS songId, LEFT(raw_content, 512) AS excerpt
            FROM song_lyric
            WHERE source = 'manual' AND song_id IN
            <foreach collection="songIds" item="songId" open="(" separator="," close=")">#{songId}</foreach>
            </script>
            """)
    List<LyricExcerptDTO> manualLyricExcerpts(@Param("songIds") Collection<Long> songIds);
}
