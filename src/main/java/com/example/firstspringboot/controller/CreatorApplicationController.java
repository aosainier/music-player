package com.example.firstspringboot.controller;

import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.dto.CreatorApplyDTO;
import com.example.firstspringboot.service.CreatorApplicationService;
import com.example.firstspringboot.vo.CreatorApplicationVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/creator/apply")
@RequiredArgsConstructor
public class CreatorApplicationController {
    private final CreatorApplicationService applicationService;

    @PostMapping
    public Result<CreatorApplicationVO> apply(@Valid @RequestBody CreatorApplyDTO request) {
        return Result.success(applicationService.apply(request));
    }

    @GetMapping("/status")
    public Result<CreatorApplicationVO> status() {
        return Result.success(applicationService.status());
    }
}
