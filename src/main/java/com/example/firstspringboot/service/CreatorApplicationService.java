package com.example.firstspringboot.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.firstspringboot.dto.CreatorApplyDTO;
import com.example.firstspringboot.dto.CreatorReviewDTO;
import com.example.firstspringboot.entity.CreatorApplication;
import com.example.firstspringboot.entity.User;
import com.example.firstspringboot.enums.AuditAction;
import com.example.firstspringboot.enums.AuditTargetType;
import com.example.firstspringboot.enums.CreatorApplicationStatus;
import com.example.firstspringboot.enums.UserRole;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.mapper.CreatorApplicationMapper;
import com.example.firstspringboot.mapper.UserMapper;
import com.example.firstspringboot.security.LoginUserContext;
import com.example.firstspringboot.vo.AdminCreatorApplicationPageVO;
import com.example.firstspringboot.vo.AdminCreatorApplicationVO;
import com.example.firstspringboot.vo.CreatorApplicationVO;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CreatorApplicationService {
    private static final int ACTIVE_USER_STATUS = 1;
    private static final int MAX_PAGE_SIZE = 100;

    private final CreatorApplicationMapper applicationMapper;
    private final UserMapper userMapper;

    @Autowired(required = false)
    private AuditLogService auditLogService;
    @Autowired(required = false)
    private AccountRoleCache accountRoleCache;

    @Transactional
    public CreatorApplicationVO apply(CreatorApplyDTO request) {
        Long userId = LoginUserContext.requireLoginId("请先登录");
        String artistName = request.artistName().strip();
        if (artistName.isEmpty()) {
            throw new IllegalArgumentException("艺名不能为空");
        }
        User applicant = lockActiveApplicant(userId);
        if (applicant.getRole() != UserRole.USER) {
            throw new BusinessException("当前账号已拥有创作者权限，无需申请");
        }
        if (applicationMapper.exists(new LambdaQueryWrapper<CreatorApplication>()
                .eq(CreatorApplication::getUserId, userId)
                .eq(CreatorApplication::getStatus, CreatorApplicationStatus.PENDING))) {
            throw new BusinessException("已有待审核的创作者申请");
        }

        CreatorApplication application = new CreatorApplication();
        application.setUserId(userId);
        application.setArtistName(artistName);
        application.setBio(request.bio());
        application.setPortfolioUrl(request.portfolioUrl());
        application.setStatus(CreatorApplicationStatus.PENDING);
        if (applicationMapper.insert(application) != 1) {
            throw new BusinessException("提交创作者申请失败");
        }
        return CreatorApplicationVO.from(applicationMapper.selectById(application.getId()));
    }

    public CreatorApplicationVO status() {
        Long userId = LoginUserContext.requireLoginId("请先登录");
        CreatorApplication application = applicationMapper.selectOne(new LambdaQueryWrapper<CreatorApplication>()
                .eq(CreatorApplication::getUserId, userId)
                .orderByDesc(CreatorApplication::getCreatedAt, CreatorApplication::getId)
                .last("LIMIT 1"));
        return application == null ? null : CreatorApplicationVO.from(application);
    }

    public AdminCreatorApplicationPageVO listApplications(CreatorApplicationStatus status, int page, int pageSize) {
        if (page < 1) {
            throw new IllegalArgumentException("页码必须大于等于1");
        }
        if (pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("每页数量须在1至100之间");
        }

        long total = applicationMapper.selectCount(new LambdaQueryWrapper<CreatorApplication>()
                .eq(status != null, CreatorApplication::getStatus, status));
        long offset = (long) (page - 1) * pageSize;
        if (total == 0 || offset >= total) {
            return new AdminCreatorApplicationPageVO(page, pageSize, total, List.of());
        }

        LambdaQueryWrapper<CreatorApplication> query = new LambdaQueryWrapper<CreatorApplication>()
                .eq(status != null, CreatorApplication::getStatus, status);
        if (status == CreatorApplicationStatus.PENDING) {
            query.orderByAsc(CreatorApplication::getCreatedAt, CreatorApplication::getId);
        } else {
            query.orderByDesc(CreatorApplication::getCreatedAt, CreatorApplication::getId);
        }
        List<CreatorApplication> apps = applicationMapper.selectList(query.last("LIMIT " + offset + ", " + pageSize));

        List<Long> userIds = apps.stream()
                .map(CreatorApplication::getUserId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, User> applicants = userIds.isEmpty()
                ? Map.of()
                : userMapper.selectBatchIds(userIds).stream()
                        .filter(Objects::nonNull)
                        .collect(Collectors.toMap(User::getId, Function.identity(), (a, b) -> a));

        List<AdminCreatorApplicationVO> items = apps.stream()
                .map(app -> AdminCreatorApplicationVO.from(app, applicants.get(app.getUserId())))
                .toList();
        return new AdminCreatorApplicationPageVO(page, pageSize, total, items);
    }

    @Transactional
    public void review(CreatorReviewDTO request) {
        Long reviewerId = LoginUserContext.requireLoginId("请先登录");
        CreatorApplicationStatus decision = request.status();
        if (decision != CreatorApplicationStatus.APPROVED && decision != CreatorApplicationStatus.REJECTED) {
            throw new IllegalArgumentException("审批结果须为 APPROVED 或 REJECTED");
        }
        if (decision == CreatorApplicationStatus.REJECTED && !StringUtils.hasText(request.reviewRemark())) {
            throw new IllegalArgumentException("驳回申请须填写原因");
        }

        CreatorApplication application = applicationMapper.selectById(request.applicationId());
        if (application == null) {
            throw new BusinessException("创作者申请不存在");
        }
        if (application.getStatus() != CreatorApplicationStatus.PENDING) {
            throw new BusinessException("该申请已处理，请刷新后查看");
        }
        Long userId = application.getUserId();
        User applicant = lockActiveApplicant(userId);
        if (decision == CreatorApplicationStatus.APPROVED && applicant.getRole() != UserRole.USER) {
            throw new BusinessException("申请人的角色已变更，请重新确认");
        }

        String remark = StringUtils.hasText(request.reviewRemark()) ? request.reviewRemark().strip() : null;
        int reviewed = applicationMapper.update(null, new LambdaUpdateWrapper<CreatorApplication>()
                .eq(CreatorApplication::getId, application.getId())
                .eq(CreatorApplication::getStatus, CreatorApplicationStatus.PENDING)
                .set(CreatorApplication::getStatus, decision)
                .set(CreatorApplication::getReviewerId, reviewerId)
                .set(CreatorApplication::getReviewRemark, remark));
        if (reviewed != 1) {
            throw new BusinessException("该申请已处理，请刷新后查看");
        }

        if (decision == CreatorApplicationStatus.APPROVED) {
            if (accountRoleCache != null) {
                accountRoleCache.fenceUntilTransactionEnds(userId);
            }
            int promoted = userMapper.update(null, new LambdaUpdateWrapper<User>()
                    .eq(User::getId, userId)
                    .eq(User::getRole, UserRole.USER)
                    .eq(User::getStatus, ACTIVE_USER_STATUS)
                    .set(User::getRole, UserRole.CREATOR));
            if (promoted != 1) {
                throw new BusinessException("升级创作者角色失败，审批已取消");
            }
        }

        if (auditLogService != null) {
            auditLogService.record(
                    reviewerId,
                    auditLogService.resolveCurrentOperatorRole(),
                    AuditTargetType.CREATOR_APPLICATION,
                    application.getId(),
                    decision == CreatorApplicationStatus.APPROVED
                            ? AuditAction.CREATOR_REVIEW_APPROVE
                            : AuditAction.CREATOR_REVIEW_REJECT,
                    "status=" + CreatorApplicationStatus.PENDING,
                    "status=" + decision,
                    remark
            );
        }
    }

    private User lockActiveApplicant(Long userId) {
        // 申请和审批先锁定用户，避免并发提交或审批时以不同顺序加锁。
        User user = userMapper.selectForSessionUpdate(userId);
        if (user == null || !Integer.valueOf(ACTIVE_USER_STATUS).equals(user.getStatus())) {
            throw new BusinessException("申请账号不存在或已停用");
        }
        return user;
    }
}
