package com.example.firstspringboot.controller;

import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.dto.SongLikeDTO;
import com.example.firstspringboot.service.SongService;
import com.example.firstspringboot.vo.SongCoverVO;
import com.example.firstspringboot.vo.SongLikeVO;
import com.example.firstspringboot.vo.SongPlayUrlVO;
import com.example.firstspringboot.vo.SongVO;
import jakarta.annotation.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.io.IOException;
import java.util.List;

/** 歌曲 HTTP 接口；数据查询、封面提取和缓存交由业务层。 */
@RestController
@RequestMapping("/songs")
public class SongController {
    @Resource
    private SongService songService;

    @GetMapping
    public Result<List<SongVO>> list() {
        return Result.success(songService.list());
    }

    @GetMapping("/search")
    public Result<List<SongVO>> search(@RequestParam("keyword") String keyword) {
        return Result.success(songService.search(keyword));
    }

    @GetMapping("/{id}")
    public Result<SongVO> detail(@PathVariable("id") Long id) {
        return Result.success(songService.detail(id));
    }

    /** 获取歌曲可播放地址（公开曲库仅对已审核且上架歌曲签发；私有 MinIO 对象返回 15 分钟预签名 GET URL）。 */
    @GetMapping("/{id}/play-url")
    public Result<SongPlayUrlVO> playUrl(@PathVariable("id") Long id) {
        return Result.success(songService.getPlayUrl(id));
    }

    /** 兼容只上报播放开始的旧客户端。有效播放统一由 PlayController 接收。 */
    @PostMapping("/{id}/play")
    public Result<Void> legacyPlay(@PathVariable("id") Long id) {
        return Result.success();
    }

    /** 喜欢状态与总数（匿名可读，未登录 liked=false） */
    @GetMapping("/{id}/like")
    public Result<SongLikeVO> like(@PathVariable("id") Long id) {
        return Result.success(songService.getLike(id));
    }

    /** 喜欢/取消喜欢（需登录），返回最新状态与总数 */
    @PutMapping("/{id}/like")
    public Result<SongLikeVO> setLike(@PathVariable("id") Long id,
                                      @RequestBody SongLikeDTO dto) {
        return Result.success(songService.setLiked(id, Boolean.TRUE.equals(dto.getLiked())));
    }

    /** 我喜欢的歌曲列表（按喜欢时间倒序，未登录为空） */
    @GetMapping("/likes")
    public Result<List<SongVO>> likes() {
        return Result.success(songService.myLikes());
    }

    @GetMapping("/ranking")
    public Result<List<SongVO>> ranking() {
        return Result.success(songService.ranking());
    }

    /** 只负责将封面结果转换成 302、图片或 404 HTTP 响应。 */
    @GetMapping("/{id}/cover")
    public ResponseEntity<byte[]> cover(@PathVariable("id") Long id) throws IOException {
        SongCoverVO cover = songService.getCover(id);
        if (cover == null) {
            return ResponseEntity.notFound().build();
        }
        if (cover.getRedirectUrl() != null) {
            return ResponseEntity.status(HttpStatus.FOUND)
                    .header(HttpHeaders.LOCATION, cover.getRedirectUrl())
                    .build();
        }
        MediaType type = "png".equals(cover.getExtension())
                ? MediaType.IMAGE_PNG : MediaType.IMAGE_JPEG;
        return ResponseEntity.ok()
                .contentType(type)
                .header(HttpHeaders.CACHE_CONTROL, "max-age=300")
                .body(cover.getData());
    }
}
