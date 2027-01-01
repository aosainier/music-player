package com.example.firstspringboot.controller;

import com.example.firstspringboot.common.LyricConstants;
import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.dto.LyricEditDTO;
import com.example.firstspringboot.dto.LyricReviewDTO;
import com.example.firstspringboot.dto.LyricRollbackDTO;
import com.example.firstspringboot.service.LyricEditorialService;
import com.example.firstspringboot.vo.LyricCorrectionVO;
import com.example.firstspringboot.vo.LyricEditorVO;
import com.example.firstspringboot.vo.LyricVersionVO;
import com.example.firstspringboot.vo.PageVO;
import jakarta.validation.Valid;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaTypeFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(LyricConstants.EDITOR_ROUTE)
@PreAuthorize("hasAnyRole('CREATOR', 'ADMIN')")
public class LyricEditorialController {

    @jakarta.annotation.Resource
    private LyricEditorialService lyricEditorialService;

    @GetMapping
    public Result<LyricEditorVO> editor(@PathVariable Long songId) {
        return Result.success(lyricEditorialService.editor(songId));
    }

    @GetMapping("/audio")
    public ResponseEntity<Resource> preview(@PathVariable Long songId) {
        return lyricEditorialService.previewLocalAudio(songId).map(resource -> {
            var response = ResponseEntity.ok().cacheControl(CacheControl.noStore());
            MediaTypeFactory.getMediaType(resource).ifPresent(response::contentType);
            return response.body(resource);
        }).orElseGet(() -> ResponseEntity.notFound().cacheControl(CacheControl.noStore()).build());
    }

    @PutMapping
    public Result<LyricEditorVO> save(@PathVariable Long songId,
                                                @Valid @RequestBody LyricEditDTO request) {
        return Result.success(lyricEditorialService.save(songId, request));
    }

    @GetMapping("/corrections")
    public Result<PageVO<LyricCorrectionVO>> corrections(
            @PathVariable Long songId, @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize) {
        return Result.success(lyricEditorialService.corrections(songId, page, pageSize));
    }

    @PostMapping("/corrections/{id}/review")
    public Result<LyricEditorVO> review(@PathVariable Long songId, @PathVariable Long id,
                                                  @Valid @RequestBody LyricReviewDTO request) {
        return Result.success(lyricEditorialService.review(songId, id, request));
    }

    @GetMapping("/versions")
    public Result<PageVO<LyricVersionVO>> versions(
            @PathVariable Long songId, @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize) {
        return Result.success(lyricEditorialService.versions(songId, page, pageSize));
    }

    @PostMapping("/versions/{id}/rollback")
    public Result<LyricEditorVO> rollback(@PathVariable Long songId, @PathVariable Long id,
                                                    @Valid @RequestBody LyricRollbackDTO request) {
        return Result.success(lyricEditorialService.rollback(songId, id, request));
    }
}
