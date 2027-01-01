package com.example.firstspringboot.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.firstspringboot.utils.SongVisibilityUtil;
import com.example.firstspringboot.dto.AdminSongAuditDTO;
import com.example.firstspringboot.dto.AdminSongBanDTO;
import com.example.firstspringboot.dto.AdminSongUnbanDTO;
import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.entity.User;
import com.example.firstspringboot.enums.AuditAction;
import com.example.firstspringboot.enums.AuditTargetType;
import com.example.firstspringboot.enums.SongAuditStatus;
import com.example.firstspringboot.enums.SongModerationStatus;
import com.example.firstspringboot.enums.SongPublishStatus;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.mapper.SongMapper;
import com.example.firstspringboot.mapper.UserMapper;
import com.example.firstspringboot.security.LoginUserContext;
import com.example.firstspringboot.service.AdminSongAuditService;
import com.example.firstspringboot.service.AuditLogService;
import com.example.firstspringboot.vo.AdminBannedSongVO;
import com.example.firstspringboot.vo.AdminPendingSongVO;
import com.example.firstspringboot.vo.AdminSongAuditVO;
import com.example.firstspringboot.vo.AuditLogVO;
import com.example.firstspringboot.vo.PageVO;
import jakarta.annotation.Resource;
import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 管理员新歌上架审核服务：分页查询待审核作品并执行通过/驳回审核。
 */
@Service("adminSongAuditService")
@NoArgsConstructor
@AllArgsConstructor
public class AdminSongAuditServiceImpl implements AdminSongAuditService {

    private static final int MAX_PAGE_SIZE = 100;

    @Resource
    private SongMapper songMapper;

    @Resource
    private UserMapper userMapper;

    @Resource
    private AudioPreviewUrlResolver audioPreviewUrlResolver;

    @Resource
    private AuditLogService auditLogService;

    @Override
    public PageVO<AdminPendingSongVO> listPendingSongs(int page, int pageSize) {
        if (page < 1) {
            throw new IllegalArgumentException("页码必须大于等于1");
        }
        if (pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("每页数量须在1至100之间");
        }

        long total = songMapper.selectCount(new LambdaQueryWrapper<Song>()
                .eq(Song::getAuditStatus, SongAuditStatus.PENDING)
                .eq(Song::getModerationStatus, SongModerationStatus.NORMAL));
        long offset = (long) (page - 1) * pageSize;
        if (total == 0 || offset >= total) {
            return new PageVO<>(page, pageSize, total, List.of());
        }

        List<Song> songs = songMapper.selectList(new LambdaQueryWrapper<Song>()
                .eq(Song::getAuditStatus, SongAuditStatus.PENDING)
                .eq(Song::getModerationStatus, SongModerationStatus.NORMAL)
                .orderByAsc(Song::getCreateTime, Song::getId)
                .last("LIMIT " + offset + ", " + pageSize));

        List<Long> creatorIds = songs.stream()
                .map(Song::getCreatorId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, User> creators = creatorIds.isEmpty()
                ? Map.of()
                : userMapper.selectBatchIds(creatorIds).stream()
                        .filter(Objects::nonNull)
                        .collect(Collectors.toMap(User::getId, Function.identity(), (a, b) -> a));

        List<AdminPendingSongVO> items = songs.stream()
                .map(song -> AdminPendingSongVO.from(
                        song,
                        creators.get(song.getCreatorId()),
                        audioPreviewUrlResolver.resolve(song.getId(), song.getUrl())))
                .toList();
        return new PageVO<>(page, pageSize, total, items);
    }

    @Transactional
    @Override
    public AdminSongAuditVO auditSong(Long songId, AdminSongAuditDTO request) {
        Long adminId = LoginUserContext.requireLoginId("请先登录");
        if (songId == null || songId <= 0) {
            throw new IllegalArgumentException("歌曲ID必须大于0");
        }
        if (request == null || request.getApproved() == null) {
            throw new IllegalArgumentException("审核结果不能为空");
        }

        boolean approved = Boolean.TRUE.equals(request.getApproved());
        String remark = StringUtils.hasText(request.getRemark()) ? request.getRemark().strip() : null;
        if (!approved && remark == null) {
            throw new IllegalArgumentException("驳回歌曲须填写原因");
        }

        Song song = songMapper.selectByIdForUpdate(songId);
        if (song == null) {
            throw new BusinessException("歌曲不存在");
        }
        if (song.getModerationStatus() == SongModerationStatus.BANNED) {
            throw new BusinessException("该歌曲处于违规封禁状态，请先解封后再审核");
        }
        if (song.getAuditStatus() != SongAuditStatus.PENDING) {
            throw new BusinessException("该歌曲已审核，请刷新后查看");
        }

        SongAuditStatus nextAudit = approved ? SongAuditStatus.APPROVED : SongAuditStatus.REJECTED;
        SongPublishStatus nextPublish = approved ? SongPublishStatus.ONLINE : SongPublishStatus.OFFLINE;

        int updated = songMapper.update(null, new LambdaUpdateWrapper<Song>()
                .eq(Song::getId, songId)
                .eq(Song::getAuditStatus, SongAuditStatus.PENDING)
                .eq(Song::getModerationStatus, SongModerationStatus.NORMAL)
                .set(Song::getAuditStatus, nextAudit)
                .set(Song::getPublishStatus, nextPublish)
                .set(Song::getAuditRemark, remark));
        if (updated != 1) {
            throw new BusinessException("歌曲状态已变化，请刷新后查看");
        }

        auditLogService.record(
                adminId,
                auditLogService.resolveCurrentOperatorRole(),
                AuditTargetType.SONG,
                songId,
                approved ? AuditAction.SONG_AUDIT_APPROVE : AuditAction.SONG_AUDIT_REJECT,
                SongVisibilityUtil.stateSnapshot(song),
                SongVisibilityUtil.stateSnapshot(nextAudit, nextPublish, SongModerationStatus.NORMAL),
                remark
        );

        Song latest = songMapper.selectById(songId);
        if (latest == null) {
            song.setAuditStatus(nextAudit);
            song.setPublishStatus(nextPublish);
            song.setAuditRemark(remark);
            latest = song;
        }
        return AdminSongAuditVO.from(latest);
    }

    @Transactional
    @Override
    public AdminSongAuditVO banSong(Long songId, AdminSongBanDTO request) {
        Long adminId = LoginUserContext.requireLoginId("请先登录");
        if (songId == null || songId <= 0) {
            throw new IllegalArgumentException("歌曲ID必须大于0");
        }
        String reason = request == null || !StringUtils.hasText(request.getReason()) ? null : request.getReason().strip();
        if (reason == null) {
            throw new IllegalArgumentException("封禁原因不能为空");
        }

        Song song = songMapper.selectByIdForUpdate(songId);
        if (song == null) {
            throw new BusinessException("歌曲不存在");
        }
        if (song.getModerationStatus() == SongModerationStatus.BANNED) {
            throw new BusinessException("该歌曲已处于封禁状态");
        }

        LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        int updated = songMapper.update(null, new LambdaUpdateWrapper<Song>()
                .eq(Song::getId, songId)
                .eq(Song::getModerationStatus, SongModerationStatus.NORMAL)
                .set(Song::getModerationStatus, SongModerationStatus.BANNED)
                .set(Song::getPublishStatus, SongPublishStatus.OFFLINE)
                .set(Song::getBanReason, reason)
                .set(Song::getBannedAt, now)
                .set(Song::getBannedBy, adminId));
        if (updated != 1) {
            throw new BusinessException("歌曲状态已变化，请刷新后查看");
        }

        auditLogService.record(
                adminId,
                auditLogService.resolveCurrentOperatorRole(),
                AuditTargetType.SONG,
                songId,
                AuditAction.SONG_BAN,
                SongVisibilityUtil.stateSnapshot(song),
                SongVisibilityUtil.stateSnapshot(song.getAuditStatus(), SongPublishStatus.OFFLINE, SongModerationStatus.BANNED),
                reason
        );

        Song latest = songMapper.selectById(songId);
        if (latest == null) {
            song.setModerationStatus(SongModerationStatus.BANNED);
            song.setPublishStatus(SongPublishStatus.OFFLINE);
            song.setBanReason(reason);
            song.setBannedAt(now);
            song.setBannedBy(adminId);
            latest = song;
        }
        return AdminSongAuditVO.from(latest);
    }

    @Transactional
    @Override
    public AdminSongAuditVO unbanSong(Long songId, AdminSongUnbanDTO request) {
        Long adminId = LoginUserContext.requireLoginId("请先登录");
        if (songId == null || songId <= 0) {
            throw new IllegalArgumentException("歌曲ID必须大于0");
        }
        String remark = request != null && StringUtils.hasText(request.getRemark()) ? request.getRemark().strip() : null;

        Song song = songMapper.selectByIdForUpdate(songId);
        if (song == null) {
            throw new BusinessException("歌曲不存在");
        }
        if (song.getModerationStatus() != SongModerationStatus.BANNED) {
            throw new BusinessException("该歌曲当前未被封禁");
        }

        int updated = songMapper.update(null, new LambdaUpdateWrapper<Song>()
                .eq(Song::getId, songId)
                .eq(Song::getModerationStatus, SongModerationStatus.BANNED)
                .set(Song::getModerationStatus, SongModerationStatus.NORMAL)
                .set(Song::getAuditStatus, SongAuditStatus.PENDING)
                .set(Song::getPublishStatus, SongPublishStatus.OFFLINE)
                .set(Song::getBanReason, null)
                .set(Song::getBannedAt, null)
                .set(Song::getBannedBy, null)
                .set(Song::getAuditRemark, remark));
        if (updated != 1) {
            throw new BusinessException("歌曲状态已变化，请刷新后查看");
        }

        auditLogService.record(
                adminId,
                auditLogService.resolveCurrentOperatorRole(),
                AuditTargetType.SONG,
                songId,
                AuditAction.SONG_UNBAN,
                SongVisibilityUtil.stateSnapshot(song),
                SongVisibilityUtil.stateSnapshot(SongAuditStatus.PENDING, SongPublishStatus.OFFLINE, SongModerationStatus.NORMAL),
                remark
        );

        Song latest = songMapper.selectById(songId);
        if (latest == null) {
            song.setModerationStatus(SongModerationStatus.NORMAL);
            song.setAuditStatus(SongAuditStatus.PENDING);
            song.setPublishStatus(SongPublishStatus.OFFLINE);
            song.setBanReason(null);
            song.setBannedAt(null);
            song.setBannedBy(null);
            song.setAuditRemark(remark);
            latest = song;
        }
        return AdminSongAuditVO.from(latest);
    }

    @Override
    public PageVO<AdminBannedSongVO> listBannedSongs(int page, int pageSize) {
        if (page < 1) {
            throw new IllegalArgumentException("页码必须大于等于1");
        }
        if (pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("每页数量须在1至100之间");
        }

        long total = songMapper.selectCount(new LambdaQueryWrapper<Song>()
                .eq(Song::getModerationStatus, SongModerationStatus.BANNED));
        long offset = (long) (page - 1) * pageSize;
        if (total == 0 || offset >= total) {
            return new PageVO<>(page, pageSize, total, List.of());
        }

        List<Song> songs = songMapper.selectList(new LambdaQueryWrapper<Song>()
                .eq(Song::getModerationStatus, SongModerationStatus.BANNED)
                .orderByDesc(Song::getBannedAt, Song::getId)
                .last("LIMIT " + offset + ", " + pageSize));

        List<Long> creatorIds = songs.stream()
                .map(Song::getCreatorId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, User> creators = creatorIds.isEmpty()
                ? Map.of()
                : userMapper.selectBatchIds(creatorIds).stream()
                        .filter(Objects::nonNull)
                        .collect(Collectors.toMap(User::getId, Function.identity(), (a, b) -> a));

        List<AdminBannedSongVO> items = songs.stream()
                .map(song -> AdminBannedSongVO.from(song, creators.get(song.getCreatorId())))
                .toList();
        return new PageVO<>(page, pageSize, total, items);
    }

    @Override
    public List<AuditLogVO> listSongAuditLogs(Long songId, int limit) {
        requireExistingSong(songId);
        return auditLogService.listByTarget(AuditTargetType.SONG, songId, limit);
    }

    @Override
    public AdminSongAuditVO getModerationDetails(Long songId) {
        return AdminSongAuditVO.from(requireExistingSong(songId));
    }

    private Song requireExistingSong(Long songId) {
        if (songId == null || songId <= 0) {
            throw new IllegalArgumentException("歌曲ID必须大于0");
        }
        Song song = songMapper.selectById(songId);
        if (song == null) {
            throw new BusinessException("歌曲不存在");
        }
        return song;
    }
}
