package com.example.firstspringboot.entity;

import lombok.Data;

@Data
public class SongLyricJob {
    private Long id;
    private Long songId;
    private String audioVersion;
    private String status;
    private int attempts;
    private String referenceText;
    private String lrcContent;
    private String failureReason;
}
