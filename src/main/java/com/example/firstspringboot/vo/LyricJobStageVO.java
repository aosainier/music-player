package com.example.firstspringboot.vo;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class LyricJobStageVO {

    private long id;
    private int attempt;
    private String stage;
    private String failureReason;
    private LocalDateTime createdAt;
}
