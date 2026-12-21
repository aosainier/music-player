package com.example.firstspringboot.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public final class LyricEditorialDTO {
    private LyricEditorialDTO() {
    }

    public record Correction(
            @NotNull @Positive Long songId,
            @NotNull @PositiveOrZero @Max(59_999_999) Long timestampMs,
            @NotBlank @Size(max = 1000) String originalText,
            @NotBlank @Size(max = 1000) String suggestedText) {
    }

    public record Edit(
            @NotBlank @Size(max = 64) String revision,
            @NotBlank @Size(max = 150_000) String lrcContent,
            @NotNull Double lyricOffset) {
    }

    public record Review(
            @NotNull Boolean approve,
            @NotBlank @Size(max = 64) String revision) {
    }

    public record Rollback(@NotBlank @Size(max = 64) String revision) {
    }
}
