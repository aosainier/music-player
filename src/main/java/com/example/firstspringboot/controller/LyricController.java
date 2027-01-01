package com.example.firstspringboot.controller;

import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.dto.LyricCorrectionDTO;
import com.example.firstspringboot.service.LyricEditorialService;
import com.example.firstspringboot.service.LyricService;
import com.example.firstspringboot.vo.LyricCorrectionVO;
import com.example.firstspringboot.vo.LyricVO;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 公开歌词查询、刷新及用户纠错建议。
 */
@RestController
public class LyricController {

    @Resource
    private LyricService lyricService;

    @Resource
    private LyricEditorialService editorialService;

    @GetMapping("/songs/{id}/lyric")
    public Result<LyricVO> getLyric(@PathVariable("id") Long id) {
        return Result.success(lyricService.getPublicLyric(id));
    }

    /** 按歌名/歌手兜底查询歌词（契约见 LyricService#getLyricByName） */
    @GetMapping("/songs/lyric/by-name")
    public Result<LyricVO> getLyricByName(@RequestParam("name") String name,
                                          @RequestParam(value = "artist", required = false) String artist) {
        return Result.success(lyricService.getLyricByName(name, artist));
    }

    /** 手动刷新歌词（force 语义见 LyricService#refreshLyric） */
    @PostMapping("/songs/{id}/lyric/refresh")
    public Result<LyricVO> refreshLyric(@PathVariable("id") Long id,
                                        @RequestParam(value = "force", required = false, defaultValue = "false") boolean force) {
        return Result.success(lyricService.refreshPublicLyric(id, force));
    }

    /** 旧客户端兼容别名：行为等同 GET /{id}/lyric（查询，缺失时入队后台任务）。 */
    @PostMapping("/songs/{id}/lyric/align")
    public Result<LyricVO> alignLyric(@PathVariable("id") Long id) {
        return Result.success(lyricService.getPublicLyric(id));
    }

    /** 旧客户端兼容别名：返回 GET /{id}/lyric 结果中的 status 字段（任务状态）。 */
    @GetMapping("/songs/{id}/lyric/align-status")
    public Result<String> alignStatus(@PathVariable("id") Long id) {
        return Result.success(lyricService.getPublicLyric(id).getStatus());
    }

    @PostMapping("/lyric-corrections")
    @PreAuthorize("isAuthenticated()")
    public Result<LyricCorrectionVO> suggest(@Valid @RequestBody LyricCorrectionDTO request) {
        return Result.success(editorialService.suggest(request));
    }
}
