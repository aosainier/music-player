package com.example.firstspringboot.vo;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.LocalDateTime;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
public class AnnualReportSnapshotVO {

    private int year;
    private int version;
    private Mode mode;
    private LocalDateTime generatedAt;
    private boolean empty;
    private AnnualListeningStatsVO stats;

    @JsonCreator
    public AnnualReportSnapshotVO(
            @JsonProperty("year") int year,
            @JsonProperty("version") int version,
            @JsonProperty("mode") Mode mode,
            @JsonProperty("generatedAt") LocalDateTime generatedAt,
            @JsonProperty("empty") boolean empty,
            @JsonProperty("stats") AnnualListeningStatsVO stats) {
        this.year = year;
        this.version = version;
        this.mode = mode;
        this.generatedAt = generatedAt;
        this.empty = empty;
        this.stats = stats;
    }

    public enum Mode { PREVIEW, SNAPSHOT }
}
