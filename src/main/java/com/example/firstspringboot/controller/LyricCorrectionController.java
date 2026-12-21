package com.example.firstspringboot.controller;

import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.dto.LyricEditorialDTO;
import com.example.firstspringboot.service.LyricEditorialService;
import com.example.firstspringboot.vo.LyricEditorialVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/lyric-corrections")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
public class LyricCorrectionController {
    private final LyricEditorialService editorialService;

    @PostMapping
    public Result<LyricEditorialVO.Correction> suggest(@Valid @RequestBody LyricEditorialDTO.Correction request) {
        return Result.success(editorialService.suggest(request));
    }
}
