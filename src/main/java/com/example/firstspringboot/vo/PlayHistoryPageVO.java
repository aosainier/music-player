package com.example.firstspringboot.vo;

import java.util.List;

public record PlayHistoryPageVO(int page, int pageSize, long total, List<PlayHistoryItemVO> items) {
}
