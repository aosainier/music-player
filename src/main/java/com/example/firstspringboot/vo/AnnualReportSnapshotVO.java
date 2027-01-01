package com.example.firstspringboot.vo;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 年度报告快照，预览与已保存的报告共用同一结构
 */
@Data
@NoArgsConstructor
public class AnnualReportSnapshotVO {

    private int year;

    private int version;

    private Mode mode;

    private LocalDateTime generatedAt;

    private boolean empty;

    private AnnualListeningStatsVO stats;

    // 保留构造参数映射，让读取快照时能识别缺失字段并触发重建。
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
