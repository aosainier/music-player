package com.example.firstspringboot.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class LyricEditDTO {

    @NotBlank
    @Size(max = 64)
    private String revision;

    @NotBlank
    @Size(max = 150_000)
    private String lrcContent;

    @NotNull
    private Double lyricOffset;
}
