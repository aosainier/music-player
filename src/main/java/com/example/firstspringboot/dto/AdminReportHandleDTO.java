package com.example.firstspringboot.dto;

import com.example.firstspringboot.enums.ContentReportStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 管理员处理用户举报请求。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AdminReportHandleDTO {

    @NotNull(message = "处理状态不能为空")
    private ContentReportStatus status;

    @Size(max = 1000, message = "处理备注不能超过1000个字符")
    private String remark;

    private Boolean offlineSong;
}
