package com.example.firstspringboot.controller;

import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.dto.AdminSongAuditDTO;
import com.example.firstspringboot.dto.AdminSongBanDTO;
import com.example.firstspringboot.dto.AdminSongUnbanDTO;
import com.example.firstspringboot.service.AdminSongAuditService;
import com.example.firstspringboot.vo.AdminBannedSongVO;
import com.example.firstspringboot.vo.AdminPendingSongVO;
import com.example.firstspringboot.vo.AdminSongAuditVO;
import com.example.firstspringboot.vo.AuditLogVO;
import com.example.firstspringboot.vo.PageVO;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 管理员新歌上架审核接口（前端经 /api 代理访问 /api/admin/songs/**）。
 */
@RestController
@RequestMapping("/admin/songs")
@PreAuthorize("hasRole('ADMIN')")
public class AdminSongController {

    @Resource
    private AdminSongAuditService adminSongAuditService;

    @GetMapping("/pending")
    public Result<PageVO<AdminPendingSongVO>> listPending(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize) {
        return Result.success(adminSongAuditService.listPendingSongs(page, pageSize));
    }

    @PostMapping("/{id}/audit")
    public Result<AdminSongAuditVO> audit(
            @PathVariable("id") Long id,
            @Valid @RequestBody AdminSongAuditDTO request) {
        return Result.success(adminSongAuditService.auditSong(id, request));
    }

    @PostMapping("/{id}/ban")
    public Result<AdminSongAuditVO> ban(
            @PathVariable("id") Long id,
            @Valid @RequestBody AdminSongBanDTO request) {
        return Result.success(adminSongAuditService.banSong(id, request));
    }

    @PostMapping("/{id}/unban")
    public Result<AdminSongAuditVO> unban(
            @PathVariable("id") Long id,
            @RequestBody(required = false) AdminSongUnbanDTO request) {
        return Result.success(adminSongAuditService.unbanSong(id, request));
    }

    @GetMapping("/banned")
    public Result<PageVO<AdminBannedSongVO>> listBanned(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize) {
        return Result.success(adminSongAuditService.listBannedSongs(page, pageSize));
    }

    @GetMapping("/{id}/audit-logs")
    public Result<List<AuditLogVO>> auditLogs(
            @PathVariable("id") Long id,
            @RequestParam(defaultValue = "50") int limit) {
        return Result.success(adminSongAuditService.listSongAuditLogs(id, limit));
    }

    @GetMapping("/{id}/moderation")
    public Result<AdminSongAuditVO> moderation(@PathVariable("id") Long id) {
        return Result.success(adminSongAuditService.getModerationDetails(id));
    }
}
