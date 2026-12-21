package com.example.firstspringboot.vo;

import com.example.firstspringboot.entity.CreatorApplication;
import com.example.firstspringboot.entity.User;
import com.example.firstspringboot.enums.CreatorApplicationStatus;

import java.time.LocalDateTime;

/**
 * 管理员端创作者入驻申请视图，附带申请人基础信息。
 */
public record AdminCreatorApplicationVO(
        Long id,
        Long userId,
        String username,
        String nickname,
        String avatar,
        String artistName,
        String bio,
        String portfolioUrl,
        CreatorApplicationStatus status,
        String reviewRemark,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    public static AdminCreatorApplicationVO from(CreatorApplication app, User applicant) {
        return new AdminCreatorApplicationVO(
                app.getId(),
                app.getUserId(),
                applicant == null ? null : applicant.getUsername(),
                applicant == null ? null : applicant.getNickname(),
                applicant == null ? null : applicant.getAvatar(),
                app.getArtistName(),
                app.getBio(),
                app.getPortfolioUrl(),
                app.getStatus(),
                app.getReviewRemark(),
                app.getCreatedAt(),
                app.getUpdatedAt()
        );
    }
}
