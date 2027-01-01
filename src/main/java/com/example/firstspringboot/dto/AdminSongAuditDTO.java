package com.example.firstspringboot.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 管理员歌曲上架审核请求。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AdminSongAuditDTO {

    @NotNull(message = "审核结果不能为空")
    private Boolean approved;

    @Size(max = 1000, message = "审核备注不能超过1000个字符")
    private String remark;
}
