package com.example.firstspringboot.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class RankRebuildResultDTO {

    private Long updatedAt;

    private Long attemptedAt;

    private String status;
}
