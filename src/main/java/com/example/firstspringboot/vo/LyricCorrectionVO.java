package com.example.firstspringboot.vo;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class LyricCorrectionVO {

    private Long id;
    private Long timestampMs;
    private String originalText;
    private String suggestedText;
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime reviewedAt;
}
