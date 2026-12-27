package com.example.firstspringboot.vo;

import java.time.LocalDateTime;

public record AnnualReport(int year, int version, Mode mode, LocalDateTime generatedAt,
                           boolean empty, AnnualListeningStats stats) {
    public enum Mode { PREVIEW, SNAPSHOT }
}
