package com.example.firstspringboot.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ValidatedAudioDTO {

    private String extension;

    private String contentType;

    private String objectKey;
}
