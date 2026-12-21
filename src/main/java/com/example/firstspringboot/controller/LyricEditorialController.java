package com.example.firstspringboot.controller;

import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.dto.LyricEditorialDTO;
import com.example.firstspringboot.service.LyricEditorialService;
import com.example.firstspringboot.vo.LyricEditorialVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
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
@RequestMapping(LyricEditorialService.EDITOR_ROUTE)
@PreAuthorize("hasAnyRole('CREATOR', 'ADMIN')")
@RequiredArgsConstructor
public class LyricEditorialController {

    private final LyricEditorialService editorialService;

    @GetMapping
    public Result<LyricEditorialVO.Editor> editor(@PathVariable Long songId) {
        return Result.success(editorialService.editor(songId));
    }

    @GetMapping("/audio")
    public ResponseEntity<Resource> preview(@PathVariable Long songId) {
        return editorialService.previewLocalAudio(songId).map(resource -> {
            var response = ResponseEntity.ok().cacheControl(CacheControl.noStore());
            MediaTypeFactory.getMediaType(resource).ifPresent(response::contentType);
            return response.body(resource);
        }).orElseGet(() -> ResponseEntity.notFound().cacheControl(CacheControl.noStore()).build());
    }

    @PutMapping
    public Result<LyricEditorialVO.Editor> save(@PathVariable Long songId,
                                                @Valid @RequestBody LyricEditorialDTO.Edit request) {
        return Result.success(editorialService.save(songId, request));
    }

    @GetMapping("/corrections")
    public Result<LyricEditorialVO.Page<LyricEditorialVO.Correction>> corrections(
            @PathVariable Long songId, @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize) {
        return Result.success(editorialService.corrections(songId, page, pageSize));
    }

    @PostMapping("/corrections/{id}/review")
    public Result<LyricEditorialVO.Editor> review(@PathVariable Long songId, @PathVariable Long id,
                                                  @Valid @RequestBody LyricEditorialDTO.Review request) {
        return Result.success(editorialService.review(songId, id, request));
    }

    @GetMapping("/versions")
    public Result<LyricEditorialVO.Page<LyricEditorialVO.Version>> versions(
            @PathVariable Long songId, @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize) {
        return Result.success(editorialService.versions(songId, page, pageSize));
    }

    @PostMapping("/versions/{id}/rollback")
    public Result<LyricEditorialVO.Editor> rollback(@PathVariable Long songId, @PathVariable Long id,
                                                    @Valid @RequestBody LyricEditorialDTO.Rollback request) {
        return Result.success(editorialService.rollback(songId, id, request));
    }
}
