package com.example.firstspringboot.dto;

import com.example.firstspringboot.enums.CreatorApplicationStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CreatorReviewDTO {

    @NotNull(message = "申请ID不能为空")
    @Positive(message = "申请ID须大于0")
    private Long applicationId;

    @NotNull(message = "审批结果不能为空")
    private CreatorApplicationStatus status;

    @Size(max = 1000, message = "审核备注不能超过1000个字符")
    private String reviewRemark;
}
