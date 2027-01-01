package com.example.firstspringboot.vo;

import com.example.firstspringboot.entity.CreatorApplication;
import com.example.firstspringboot.enums.CreatorApplicationStatus;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 当前用户的创作者入驻申请及审核结果
 */
@Data
public class CreatorApplicationVO {

    private Long id;

    private String artistName;

    private String bio;

    private String portfolioUrl;

    private CreatorApplicationStatus status;

    private String reviewRemark;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    public static CreatorApplicationVO from(CreatorApplication application) {
        CreatorApplicationVO vo = new CreatorApplicationVO();
        vo.setId(application.getId());
        vo.setArtistName(application.getArtistName());
        vo.setBio(application.getBio());
        vo.setPortfolioUrl(application.getPortfolioUrl());
        vo.setStatus(application.getStatus());
        vo.setReviewRemark(application.getReviewRemark());
        vo.setCreatedAt(application.getCreatedAt());
        vo.setUpdatedAt(application.getUpdatedAt());
        return vo;
    }
}
