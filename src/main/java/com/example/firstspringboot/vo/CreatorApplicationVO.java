package com.example.firstspringboot.vo;

import com.example.firstspringboot.entity.CreatorApplication;
import com.example.firstspringboot.enums.CreatorApplicationStatus;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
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
        return new CreatorApplicationVO(
                application.getId(), application.getArtistName(), application.getBio(),
                application.getPortfolioUrl(), application.getStatus(), application.getReviewRemark(),
                application.getCreatedAt(), application.getUpdatedAt()
        );
    }
}
