package com.example.firstspringboot.vo;

import com.example.firstspringboot.entity.CreatorApplication;
import com.example.firstspringboot.enums.CreatorApplicationStatus;
import java.time.LocalDateTime;

public record CreatorApplicationVO(
        Long id,
        String artistName,
        String bio,
        String portfolioUrl,
        CreatorApplicationStatus status,
        String reviewRemark,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    public static CreatorApplicationVO from(CreatorApplication application) {
        return new CreatorApplicationVO(
                application.getId(), application.getArtistName(), application.getBio(),
                application.getPortfolioUrl(), application.getStatus(), application.getReviewRemark(),
                application.getCreatedAt(), application.getUpdatedAt()
        );
    }
}
