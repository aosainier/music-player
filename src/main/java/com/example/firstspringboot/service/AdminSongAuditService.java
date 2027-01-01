package com.example.firstspringboot.service;

import com.example.firstspringboot.dto.AdminSongAuditDTO;
import com.example.firstspringboot.dto.AdminSongBanDTO;
import com.example.firstspringboot.dto.AdminSongUnbanDTO;
import com.example.firstspringboot.vo.AdminBannedSongVO;
import com.example.firstspringboot.vo.AdminPendingSongVO;
import com.example.firstspringboot.vo.AdminSongAuditVO;
import com.example.firstspringboot.vo.AuditLogVO;
import com.example.firstspringboot.vo.PageVO;

import java.util.List;

public interface AdminSongAuditService {

    PageVO<AdminPendingSongVO> listPendingSongs(int page, int pageSize);

    AdminSongAuditVO auditSong(Long songId, AdminSongAuditDTO request);

    AdminSongAuditVO banSong(Long songId, AdminSongBanDTO request);

    AdminSongAuditVO unbanSong(Long songId, AdminSongUnbanDTO request);

    PageVO<AdminBannedSongVO> listBannedSongs(int page, int pageSize);

    List<AuditLogVO> listSongAuditLogs(Long songId, int limit);

    AdminSongAuditVO getModerationDetails(Long songId);
}
