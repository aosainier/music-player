package com.example.firstspringboot.utils;

/**
 * 页码分页参数校验
 */
public final class PageUtil {

    private static final int MAX_PAGE_SIZE = 100;

    private PageUtil() {
    }

    public static void validate(int page, int pageSize) {
        if (page < 1) {
            throw new IllegalArgumentException("页码必须大于等于1");
        }
        if (pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("每页数量须在1至" + MAX_PAGE_SIZE + "之间");
        }
    }
}
