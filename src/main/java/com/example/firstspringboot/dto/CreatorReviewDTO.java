package com.example.firstspringboot.dto;

import com.example.firstspringboot.enums.CreatorApplicationStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record CreatorReviewDTO(
        @NotNull(message = "申请ID不能为空")
        @Positive(message = "申请ID须大于0")
        Long applicationId,
        @NotNull(message = "审批结果不能为空")
        CreatorApplicationStatus status,
        @Size(max = 1000, message = "审核备注不能超过1000个字符")
        String reviewRemark
) {
}
