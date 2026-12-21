package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.exception.BusinessException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.firstspringboot.common.SongVisibility;
import com.example.firstspringboot.service.PlaylistService;
import org.springframework.stereotype.Service;
import com.example.firstspringboot.entity.Playlist;
import com.example.firstspringboot.entity.PlaylistSong;
import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.mapper.PlaylistMapper;
import com.example.firstspringboot.mapper.PlaylistSongMapper;
import com.example.firstspringboot.mapper.SongMapper;
import com.example.firstspringboot.vo.PlaylistDetailVO;
import com.example.firstspringboot.vo.PlaylistVO;
import com.example.firstspringboot.vo.SongVO;
import jakarta.annotation.Resource;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 歌单接口（系统歌单，匿名可访问）
 */
@Service
public class PlaylistServiceImpl implements PlaylistService {

    @Resource
    private PlaylistMapper playlistMapper;

    @Resource
    private PlaylistSongMapper playlistSongMapper;

    @Resource
    private SongMapper songMapper;

    /** 歌单列表，按 sort 正序，附歌曲数（歌单少，逐个 count 不写 group by） */
    @Override
    public List<PlaylistVO> list() {
        List<Playlist> playlists = playlistMapper.selectList(
                new LambdaQueryWrapper<Playlist>().orderByAsc(Playlist::getSort)
        );
        List<PlaylistVO> vos = playlists.stream().map(p -> {
            PlaylistVO vo = new PlaylistVO();
            vo.setId(p.getId());
            vo.setName(p.getName());
            vo.setCover(p.getCover());
            vo.setDescription(p.getDescription());
            List<Long> songIds = playlistSongMapper.selectList(
                    new LambdaQueryWrapper<PlaylistSong>()
                            .select(PlaylistSong::getSongId)
                            .eq(PlaylistSong::getPlaylistId, p.getId())
            ).stream().map(PlaylistSong::getSongId).toList();
            long visibleCount = songIds.isEmpty() ? 0L
                    : songMapper.selectCount(SongVisibility.publicQuery().in(Song::getId, songIds));
            vo.setSongCount(visibleCount);
            return vo;
        }).toList();
        return vos;
    }

    /** 歌单详情，歌曲按歌单内 sort 排序 */
    @Override
    public PlaylistDetailVO detail(Long id) {
        Playlist playlist = playlistMapper.selectById(id);
        if (playlist == null) {
            throw new BusinessException("歌单不存在");
        }

        // 关系表按 sort 取歌曲 id 序列，再批量查歌曲，按原顺序重排
        List<PlaylistSong> relations = playlistSongMapper.selectList(
                new LambdaQueryWrapper<PlaylistSong>()
                        .eq(PlaylistSong::getPlaylistId, id)
                        .orderByAsc(PlaylistSong::getSort)
        );
        List<Long> songIds = relations.stream().map(PlaylistSong::getSongId).toList();
        Map<Long, Song> songMap = songIds.isEmpty() ? Map.of()
                : songMapper.selectBatchIds(songIds).stream()
                        .collect(Collectors.toMap(Song::getId, Function.identity()));

        PlaylistDetailVO vo = new PlaylistDetailVO();
        vo.setId(playlist.getId());
        vo.setName(playlist.getName());
        vo.setCover(playlist.getCover());
        vo.setDescription(playlist.getDescription());
        vo.setSongs(songIds.stream().map(songMap::get).filter(SongVisibility::isPubliclyVisible).map(SongVO::from).toList());
        return vo;
    }
}
