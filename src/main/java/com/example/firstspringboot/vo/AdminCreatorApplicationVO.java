package com.example.firstspringboot.vo;

import com.example.firstspringboot.entity.CreatorApplication;
import com.example.firstspringboot.entity.User;
import com.example.firstspringboot.enums.CreatorApplicationStatus;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 管理员端创作者入驻申请视图，附带申请人基础信息。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AdminCreatorApplicationVO {

    private Long id;
    private Long userId;
    private String username;
    private String nickname;
    private String avatar;
    private String artistName;
    private String bio;
    private String portfolioUrl;
    private CreatorApplicationStatus status;
    private String reviewRemark;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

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
