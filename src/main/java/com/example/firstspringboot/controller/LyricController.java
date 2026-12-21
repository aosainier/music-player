package com.example.firstspringboot.controller;

import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.common.SongVisibility;
import com.example.firstspringboot.mapper.SongMapper;
import com.example.firstspringboot.service.LyricService;
import com.example.firstspringboot.vo.LyricVO;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 歌词接口（挂在 /songs 前缀下，与歌曲接口路径不重叠）
 */
@RestController
@RequestMapping("/songs")
public class LyricController {

    @Resource
    private LyricService lyricService;

    @Resource
    private SongMapper songMapper;

    @GetMapping("/{id}/lyric")
    public Result<LyricVO> getLyric(@PathVariable("id") Long id) {
        return Result.success(publicLyric(id));
    }

    /** 按歌名/歌手兜底查询歌词（契约见 LyricService#getLyricByName） */
    @GetMapping("/lyric/by-name")
    public Result<LyricVO> getLyricByName(@RequestParam("name") String name,
                                          @RequestParam(value = "artist", required = false) String artist) {
        return Result.success(lyricService.getLyricByName(name, artist));
    }

    /** 手动刷新歌词（force 语义见 LyricService#refreshLyric） */
    @PostMapping("/{id}/lyric/refresh")
    public Result<LyricVO> refreshLyric(@PathVariable("id") Long id,
                                        @RequestParam(value = "force", required = false, defaultValue = "false") boolean force) {
        return Result.success(isPublic(id) ? lyricService.refreshLyric(id, force) : new LyricVO(id, ""));
    }

    /** 旧客户端兼容别名：行为等同 GET /{id}/lyric（查询，缺失时入队后台任务）。 */
    @PostMapping("/{id}/lyric/align")
    public Result<LyricVO> alignLyric(@PathVariable("id") Long id) {
        return Result.success(publicLyric(id));
    }

    /** 旧客户端兼容别名：返回 GET /{id}/lyric 结果中的 status 字段（任务状态）。 */
    @GetMapping("/{id}/lyric/align-status")
    public Result<String> alignStatus(@PathVariable("id") Long id) {
        return Result.success(publicLyric(id).getStatus());
    }

    private LyricVO publicLyric(Long songId) {
        return isPublic(songId) ? lyricService.getLyricBySongId(songId) : new LyricVO(songId, "");
    }

    private boolean isPublic(Long songId) {
        return SongVisibility.isPubliclyVisible(songMapper.selectById(songId));
    }
}
