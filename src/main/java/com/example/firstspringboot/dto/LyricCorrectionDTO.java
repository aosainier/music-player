package com.example.firstspringboot.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class LyricCorrectionDTO {

    @NotNull
    @Positive
    private Long songId;

    @NotNull
    @PositiveOrZero
    @Max(59_999_999)
    private Long timestampMs;

    @NotBlank
    @Size(max = 1000)
    private String originalText;

    @NotBlank
    @Size(max = 1000)
    private String suggestedText;
}
