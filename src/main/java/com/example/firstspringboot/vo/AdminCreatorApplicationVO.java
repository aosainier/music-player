package com.example.firstspringboot.vo;

import com.example.firstspringboot.entity.CreatorApplication;
import com.example.firstspringboot.entity.User;
import com.example.firstspringboot.enums.CreatorApplicationStatus;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 管理员端创作者入驻申请视图，附带申请人基础信息。
 */
@Data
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
        AdminCreatorApplicationVO vo = new AdminCreatorApplicationVO();
        vo.setId(app.getId());
        vo.setUserId(app.getUserId());
        vo.setUsername(applicant == null ? null : applicant.getUsername());
        vo.setNickname(applicant == null ? null : applicant.getNickname());
        vo.setAvatar(applicant == null ? null : applicant.getAvatar());
        vo.setArtistName(app.getArtistName());
        vo.setBio(app.getBio());
        vo.setPortfolioUrl(app.getPortfolioUrl());
        vo.setStatus(app.getStatus());
        vo.setReviewRemark(app.getReviewRemark());
        vo.setCreatedAt(app.getCreatedAt());
        vo.setUpdatedAt(app.getUpdatedAt());
        return vo;
    }
}
