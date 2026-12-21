package com.example.firstspringboot.vo;

import java.util.List;

/**
 * 管理员端创作者入驻申请分页结果。
 */
public record AdminCreatorApplicationPageVO(
        int page,
        int pageSize,
        long total,
        List<AdminCreatorApplicationVO> items
) {
}
