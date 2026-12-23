package com.example.firstspringboot.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.firstspringboot.common.SongVisibility;
import com.example.firstspringboot.dto.UserThemePlaylistCreateDTO;
import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.entity.UserThemePlaylist;
import com.example.firstspringboot.entity.UserThemePlaylistSong;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.mapper.SongMapper;
import com.example.firstspringboot.mapper.UserThemePlaylistMapper;
import com.example.firstspringboot.mapper.UserThemePlaylistSongMapper;
import com.example.firstspringboot.security.LoginUserContext;
import com.example.firstspringboot.vo.SongVO;
import com.example.firstspringboot.vo.UserThemePlaylistDetailVO;
import com.example.firstspringboot.vo.UserThemePlaylistVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class UserThemePlaylistService {
    private final UserThemePlaylistMapper playlists;
    private final UserThemePlaylistSongMapper relations;
    private final SongMapper songs;

    @Transactional
    public UserThemePlaylistDetailVO create(UserThemePlaylistCreateDTO request) {
        Long userId = LoginUserContext.requireLoginId("请先登录");

        List<Long> songIds = request.songIds().stream().distinct().toList();
        // 固定加锁顺序。歌曲在提交前须仍可公开播放。
        Map<Long, Song> songMap = loadSongs(songIds, true);
        if (songMap.size() != songIds.size()) {
            throw new BusinessException("部分歌曲已不可播放，请刷新推荐结果后重试");
        }

        UserThemePlaylist playlist = new UserThemePlaylist();
        playlist.setUserId(userId);
        playlist.setTitle(request.title().strip());
        playlist.setQueryText(request.query().strip());
        playlist.setCreatedAt(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS));
        playlists.insert(playlist);

        for (int i = 0; i < songIds.size(); i++) {
            UserThemePlaylistSong relation = new UserThemePlaylistSong();
            relation.setPlaylistId(playlist.getId());
            relation.setSongId(songIds.get(i));
            relation.setSort(i);
            relations.insert(relation);
        }
        return toDetail(playlist, songIds, songMap);
    }

    public List<UserThemePlaylistVO> list() {
        return playlists.listOwned(LoginUserContext.requireLoginId("请先登录"));
    }

    @Transactional(readOnly = true)
    public UserThemePlaylistDetailVO detail(Long id) {
        Long userId = LoginUserContext.requireLoginId("请先登录");
        UserThemePlaylist playlist = playlists.selectOne(new LambdaQueryWrapper<UserThemePlaylist>()
                .eq(UserThemePlaylist::getUserId, userId)
                .eq(UserThemePlaylist::getId, id));
        if (playlist == null) {
            throw new BusinessException("歌单不存在");
        }

        List<Long> songIds = relations.selectList(new LambdaQueryWrapper<UserThemePlaylistSong>()
                        .eq(UserThemePlaylistSong::getPlaylistId, id)
                        .orderByAsc(UserThemePlaylistSong::getSort))
                .stream().map(UserThemePlaylistSong::getSongId).toList();
        return toDetail(playlist, songIds, loadSongs(songIds, false));
    }

    private Map<Long, Song> loadSongs(List<Long> songIds, boolean lock) {
        if (songIds.isEmpty()) {
            return Map.of();
        }
        var query = SongVisibility.publicQuery().in(Song::getId, songIds);
        if (lock) {
            query.orderByAsc(Song::getId).last("FOR UPDATE");
        }
        return songs.selectList(query).stream()
                .filter(SongVisibility::isPubliclyVisible)
                .collect(Collectors.toMap(Song::getId, Function.identity()));
    }

    private UserThemePlaylistDetailVO toDetail(UserThemePlaylist playlist, List<Long> songIds,
                                                Map<Long, Song> songMap) {
        List<SongVO> visible = songIds.stream().filter(songMap::containsKey)
                .map(songMap::get).map(SongVO::from).toList();
        return new UserThemePlaylistDetailVO(playlist.getId(), playlist.getTitle(),
                playlist.getQueryText(), visible.size(), playlist.getCreatedAt(), visible);
    }
}
