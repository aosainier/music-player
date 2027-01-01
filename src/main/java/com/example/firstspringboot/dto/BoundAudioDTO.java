package com.example.firstspringboot.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class BoundAudioDTO {

    private boolean alreadyBound;

    private Long existingSongId;

    private Long recordId;

    private String bucket;

    private String tempKey;

    private String finalKey;
}
