package com.example.firstspringboot.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.firstspringboot.dto.UserThemePlaylistCreateDTO;
import com.example.firstspringboot.entity.Playlist;
import com.example.firstspringboot.entity.PlaylistSong;
import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.entity.UserThemePlaylist;
import com.example.firstspringboot.entity.UserThemePlaylistSong;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.mapper.PlaylistMapper;
import com.example.firstspringboot.mapper.PlaylistSongMapper;
import com.example.firstspringboot.mapper.SongMapper;
import com.example.firstspringboot.mapper.UserThemePlaylistMapper;
import com.example.firstspringboot.mapper.UserThemePlaylistSongMapper;
import com.example.firstspringboot.security.LoginUserContext;
import com.example.firstspringboot.service.PlaylistService;
import com.example.firstspringboot.utils.SongVisibilityUtil;
import com.example.firstspringboot.vo.PlaylistDetailVO;
import com.example.firstspringboot.vo.PlaylistVO;
import com.example.firstspringboot.vo.SongVO;
import com.example.firstspringboot.vo.UserThemePlaylistDetailVO;
import com.example.firstspringboot.vo.UserThemePlaylistVO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 系统歌单可匿名访问，主题歌单仅当前用户可见。
 */
@Service
public class PlaylistServiceImpl implements PlaylistService {

    @Resource
    private PlaylistMapper playlistMapper;

    @Resource
    private PlaylistSongMapper playlistSongMapper;

    @Resource
    private SongMapper songMapper;

    @Resource
    private UserThemePlaylistMapper userThemePlaylistMapper;

    @Resource
    private UserThemePlaylistSongMapper userThemePlaylistSongMapper;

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
                    : songMapper.selectCount(SongVisibilityUtil.publicQuery().in(Song::getId, songIds));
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
        vo.setSongs(songIds.stream().map(songMap::get).filter(SongVisibilityUtil::isPubliclyVisible).map(SongVO::from).toList());
        return vo;
    }

    @Transactional
    @Override
    public UserThemePlaylistDetailVO createThemePlaylist(UserThemePlaylistCreateDTO request) {
        Long userId = LoginUserContext.requireLoginId("请先登录");

        List<Long> songIds = request.getSongIds().stream().distinct().toList();
        // 固定加锁顺序。歌曲在提交前须仍可公开播放。
        Map<Long, Song> songMap = loadSongs(songIds, true);
        if (songMap.size() != songIds.size()) {
            throw new BusinessException("部分歌曲已不可播放，请刷新推荐结果后重试");
        }

        UserThemePlaylist playlist = new UserThemePlaylist();
        playlist.setUserId(userId);
        playlist.setTitle(request.getTitle().strip());
        playlist.setQueryText(request.getQuery().strip());
        playlist.setCreatedAt(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS));
        userThemePlaylistMapper.insert(playlist);

        for (int i = 0; i < songIds.size(); i++) {
            UserThemePlaylistSong relation = new UserThemePlaylistSong();
            relation.setPlaylistId(playlist.getId());
            relation.setSongId(songIds.get(i));
            relation.setSort(i);
            userThemePlaylistSongMapper.insert(relation);
        }
        return toDetail(playlist, songIds, songMap);
    }

    @Override
    public List<UserThemePlaylistVO> listThemePlaylists() {
        return userThemePlaylistMapper.listOwned(LoginUserContext.requireLoginId("请先登录"));
    }

    @Transactional(readOnly = true)
    @Override
    public UserThemePlaylistDetailVO themePlaylistDetail(Long id) {
        Long userId = LoginUserContext.requireLoginId("请先登录");
        UserThemePlaylist playlist = userThemePlaylistMapper.selectOne(new LambdaQueryWrapper<UserThemePlaylist>()
                .eq(UserThemePlaylist::getUserId, userId)
                .eq(UserThemePlaylist::getId, id));
        if (playlist == null) {
            throw new BusinessException("歌单不存在");
        }

        List<Long> songIds = userThemePlaylistSongMapper.selectList(new LambdaQueryWrapper<UserThemePlaylistSong>()
                        .eq(UserThemePlaylistSong::getPlaylistId, id)
                        .orderByAsc(UserThemePlaylistSong::getSort))
                .stream().map(UserThemePlaylistSong::getSongId).toList();
        return toDetail(playlist, songIds, loadSongs(songIds, false));
    }

    private Map<Long, Song> loadSongs(List<Long> songIds, boolean lock) {
        if (songIds.isEmpty()) {
            return Map.of();
        }
        var query = SongVisibilityUtil.publicQuery().in(Song::getId, songIds);
        if (lock) {
            query.orderByAsc(Song::getId).last("FOR UPDATE");
        }
        return songMapper.selectList(query).stream()
                .filter(SongVisibilityUtil::isPubliclyVisible)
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
