package com.example.firstspringboot.controller;

import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.dto.ThemeSearchDTO;
import com.example.firstspringboot.security.LoginUserContext;
import com.example.firstspringboot.service.ThemeSearchService;
import com.example.firstspringboot.vo.ThemeSearchVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/recommendations/theme")
@RequiredArgsConstructor
public class ThemeSearchController {
    private final ThemeSearchService themeSearch;

    @PostMapping
    public Result<ThemeSearchVO> search(@Valid @RequestBody ThemeSearchDTO request) {
        LoginUserContext.requireLoginId("请先登录");
        return Result.success(themeSearch.search(request.query(), request.limit() == null ? 12 : request.limit()));
    }
}
