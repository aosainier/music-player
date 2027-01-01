package com.example.firstspringboot.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ValidatedImageDTO {

    private byte[] bytes;

    private String extension;

    private String contentType;

    private String objectKey;
}
