package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.exception.BusinessException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.firstspringboot.exception.UnauthorizedException;
import com.example.firstspringboot.security.LoginUserContext;
import com.example.firstspringboot.service.SongService;
import com.example.firstspringboot.vo.SongCoverVO;
import org.springframework.stereotype.Service;
import com.example.firstspringboot.config.LyricProperties;
import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.entity.SongLike;
import com.example.firstspringboot.mapper.SongLikeMapper;
import com.example.firstspringboot.mapper.SongMapper;
import com.example.firstspringboot.utils.Id3LyricParser;
import com.example.firstspringboot.vo.SongLikeVO;
import com.example.firstspringboot.vo.SongVO;
import jakarta.annotation.Resource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.annotation.Transactional;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 歌曲业务：查询、播放统计、喜欢与封面提取（歌词见 LyricController / LyricService）
 */
@Service
public class SongServiceImpl implements SongService {

    /** 封面提取后的落盘缓存目录 */
    private static final String COVER_DIR = "uploads/cover";

    @Resource
    private SongMapper songMapper;

    @Resource
    private SongLikeMapper songLikeMapper;

    @Resource
    private LyricProperties props;

    /** 全部歌曲，按 id 倒序（曲库小，不做分页） */
    @Override
    public List<SongVO> list() {
        List<Song> songs = songMapper.selectList(
                new LambdaQueryWrapper<Song>().orderByDesc(Song::getId)
        );
        return songs.stream().map(SongVO::from).toList();
    }

    /** 参数绑定查询本地曲库，限制返回数量，避免无界结果。 */
    @Override
    public List<SongVO> search(String keyword) {
        if (keyword == null || keyword.isBlank()) return List.of();
        String term = keyword.trim();
        if (term.length() > 100) throw new IllegalArgumentException("搜索内容最多100字");
        // 转义 LIKE 通配符，让 %/_ 按字面匹配（MySQL 默认以反斜杠为转义符）
        String literal = term.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return songMapper.selectList(new LambdaQueryWrapper<Song>()
                .and(query -> query.like(Song::getName, literal).or().like(Song::getArtist, literal))
                .orderByDesc(Song::getId).last("LIMIT 100"))
                .stream().map(SongVO::from).toList();
    }

    /** 单曲详情 */
    @Override
    public SongVO detail(Long id) {
        Song song = songMapper.selectById(id);
        if (song == null) {
            throw new BusinessException("歌曲不存在");
        }
        return SongVO.from(song);
    }

    /** 播放上报：原子自增，排行榜数据源 */
    @Override
    public void reportPlay(Long id) {
        if (songMapper.selectById(id) == null) {
            throw new BusinessException("歌曲不存在");
        }
        songMapper.update(null, new LambdaUpdateWrapper<Song>()
                .eq(Song::getId, id)
                .setSql("play_count = play_count + 1"));
    }

    /** 播放次数排行榜前 20（playCount 倒序，并列按 id 倒序稳定） */
    @Override
    public List<SongVO> ranking() {
        List<Song> songs = songMapper.selectList(
                new LambdaQueryWrapper<Song>()
                        .orderByDesc(Song::getPlayCount)
                        .orderByDesc(Song::getId)
                        .last("LIMIT 20")
        );
        return songs.stream().map(SongVO::from).toList();
    }

    /** 喜欢状态与总数；未登录 liked 恒为 false，登录时按关系表判断 */
    @Override
    public SongLikeVO getLike(Long songId) {
        Song song = requireSong(songId);
        SongLikeVO vo = new SongLikeVO();
        vo.setLikeCount(song.getLikeCount() == null ? 0L : song.getLikeCount());
        Long userId = LoginUserContext.getUserId();
        if (userId != null) {
            vo.setLiked(songLikeMapper.selectCount(
                    new LambdaQueryWrapper<SongLike>()
                            .eq(SongLike::getSongId, songId)
                            .eq(SongLike::getUserId, userId)
            ) > 0);
        }
        return vo;
    }

    /** 喜欢/取消喜欢：以关系表插入/删除是否生效为准幂等增减冗余计数，返回最新状态。
     *  事务保证关系表写入与 like_count 冗余计数同生共死，避免计数永久漂移。 */
    @Override
    @Transactional
    public SongLikeVO setLiked(Long songId, boolean liked) {
        requireSong(songId);
        Long userId = LoginUserContext.getUserId();
        if (userId == null) {
            throw new UnauthorizedException("请登录后操作");
        }
        if (liked) {
            SongLike row = new SongLike();
            row.setSongId(songId);
            row.setUserId(userId);
            try {
                songLikeMapper.insert(row);
                songMapper.update(null, new LambdaUpdateWrapper<Song>()
                        .eq(Song::getId, songId)
                        .setSql("like_count = like_count + 1"));
            } catch (DuplicateKeyException e) {
                // 已点过喜欢：联合主键冲突，按幂等处理，不重复计数
            }
        } else {
            int deleted = songLikeMapper.delete(new LambdaQueryWrapper<SongLike>()
                    .eq(SongLike::getSongId, songId)
                    .eq(SongLike::getUserId, userId));
            if (deleted > 0) {
                songMapper.update(null, new LambdaUpdateWrapper<Song>()
                        .eq(Song::getId, songId)
                        .setSql("like_count = GREATEST(like_count - 1, 0)"));
            }
        }
        return getLike(songId);
    }

    /** 歌曲必须存在 */
    private Song requireSong(Long id) {
        Song song = songMapper.selectById(id);
        if (song == null) {
            throw new BusinessException("歌曲不存在");
        }
        return song;
    }

    /** 我喜欢的歌曲（按喜欢时间倒序）；未登录返回空列表 */
    @Override
    public List<SongVO> myLikes() {
        Long userId = LoginUserContext.getUserId();
        if (userId == null) {
            return List.of();
        }
        List<SongLike> likes = songLikeMapper.selectList(
                new LambdaQueryWrapper<SongLike>()
                        .eq(SongLike::getUserId, userId)
                        .orderByDesc(SongLike::getCreateTime)
                        .orderByDesc(SongLike::getSongId)
        );
        if (likes.isEmpty()) {
            return List.of();
        }
        // 按喜欢顺序取歌曲后重排，保持"最新喜欢在前"
        List<Long> ids = likes.stream().map(SongLike::getSongId).toList();
        Map<Long, Song> songs = songMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(Song::getId, Function.identity()));
        return ids.stream().map(songs::get).filter(Objects::nonNull).map(SongVO::from).toList();
    }

    /**
     * 封面：手动配置的 cover 字段 302 优先 → 落盘缓存 → 读 mp3 内嵌 APIC 提取并缓存 → 404（前端回退默认图）
     */
    @Override
    public SongCoverVO getCover(Long id) throws IOException {
        Song song = songMapper.selectById(id);
        if (song == null) {
            return null;
        }
        if (song.getCover() != null && !song.getCover().isBlank()) {
            SongCoverVO result = new SongCoverVO();
            result.setRedirectUrl(song.getCover());
            return result;
        }
        File cached = findCachedCover(id);
        if (cached != null) {
            return imageResult(Files.readAllBytes(cached.toPath()), extOf(cached.getName()));
        }
        File audio = resolveAudio(song);
        if (audio != null) {
            Id3LyricParser.CoverImage cover = Id3LyricParser.readCover(audio);
            if (cover != null) {
                Files.createDirectories(Path.of(COVER_DIR));
                Files.write(Path.of(COVER_DIR, id + "." + cover.ext()), cover.data());
                return imageResult(cover.data(), cover.ext());
            }
        }
        return null;
    }

    private File findCachedCover(Long id) {
        for (String ext : new String[]{"jpg", "png"}) {
            File f = new File(COVER_DIR, id + "." + ext);
            if (f.exists()) {
                return f;
            }
        }
        return null;
    }

    /** 歌曲本地音频文件：url 取文件名，到配置的音乐目录下找 */
    private File resolveAudio(Song song) {
        if (song.getUrl() == null || song.getUrl().isBlank()) {
            return null;
        }
        File f = new File(props.getMusicDir(), song.getUrl().replaceAll("^.*[/\\\\]", ""));
        return f.exists() ? f : null;
    }

    private SongCoverVO imageResult(byte[] data, String extension) {
        SongCoverVO result = new SongCoverVO();
        result.setData(data);
        result.setExtension(extension);
        return result;
    }

    private String extOf(String fileName) {
        int i = fileName.lastIndexOf('.');
        return i < 0 ? "jpg" : fileName.substring(i + 1);
    }
}
