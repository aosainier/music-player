package com.example.firstspringboot.vo;

import java.util.List;

public record AnnualPortrait(boolean sufficientData, List<Tag> tags, String message, Source source) {
    public enum Source { TEMPLATE, AI }

    /** 比例分子、分母保留原始精度，便于展示和核验。 */
    public record Tag(String dimension, String label, long numerator, long denominator, String reason) {}
}
