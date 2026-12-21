package com.example.firstspringboot.controller;

import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.dto.CreatorReviewDTO;
import com.example.firstspringboot.enums.CreatorApplicationStatus;
import com.example.firstspringboot.service.CreatorApplicationService;
import com.example.firstspringboot.vo.AdminCreatorApplicationPageVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/creator")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminCreatorController {
    private final CreatorApplicationService applicationService;

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/applications")
    public Result<AdminCreatorApplicationPageVO> listApplications(
            @RequestParam(required = false) CreatorApplicationStatus status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize) {
        return Result.success(applicationService.listApplications(status, page, pageSize));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/review")
    public Result<Void> review(@Valid @RequestBody CreatorReviewDTO request) {
        applicationService.review(request);
        return Result.success();
    }
}
