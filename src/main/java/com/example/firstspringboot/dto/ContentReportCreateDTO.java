package com.example.firstspringboot.dto;

import com.example.firstspringboot.enums.ContentReportTargetType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 普通用户提交举报请求。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ContentReportCreateDTO {

    @NotNull(message = "举报目标类型不能为空")
    private ContentReportTargetType targetType;

    @NotNull(message = "举报目标ID不能为空")
    @Positive(message = "举报目标ID须大于0")
    private Long targetId;

    @NotBlank(message = "举报原因不能为空")
    @Size(max = 1000, message = "举报原因不能超过1000个字符")
    private String reason;
}
