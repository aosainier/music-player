package com.example.firstspringboot.controller;

import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.dto.CreatorApplyDTO;
import com.example.firstspringboot.service.CreatorApplicationService;
import com.example.firstspringboot.vo.CreatorApplicationVO;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/creator/apply")
public class CreatorApplicationController {
    @Resource
    private CreatorApplicationService creatorApplicationService;

    @PostMapping
    public Result<CreatorApplicationVO> apply(@Valid @RequestBody CreatorApplyDTO request) {
        return Result.success(creatorApplicationService.apply(request));
    }

    @GetMapping("/status")
    public Result<CreatorApplicationVO> status() {
        return Result.success(creatorApplicationService.status());
    }
}
