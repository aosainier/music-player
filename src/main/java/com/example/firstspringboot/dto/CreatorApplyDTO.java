package com.example.firstspringboot.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CreatorApplyDTO {

    @NotBlank(message = "艺名不能为空")
    @Size(max = 100, message = "艺名不能超过100个字符")
    private String artistName;

    @Size(max = 10000, message = "简介不能超过10000个字符")
    private String bio;

    @Size(max = 1024, message = "作品集链接不能超过1024个字符")
    private String portfolioUrl;
}
