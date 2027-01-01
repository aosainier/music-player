package com.example.firstspringboot.vo;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AnnualPortraitVO {

    private boolean sufficientData;
    private List<Tag> tags;
    private String message;
    private Source source;

    public enum Source { TEMPLATE, AI }

    /** 比例分子、分母保留原始精度，便于展示和核验。 */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Tag {

        private String dimension;
        private String label;
        private long numerator;
        private long denominator;
        private String reason;
    }
}
