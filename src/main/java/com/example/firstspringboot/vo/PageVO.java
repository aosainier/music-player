package com.example.firstspringboot.vo;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 按页码查询的分页结果。 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PageVO<T> {

    private int page;
    private int pageSize;
    private long total;
    private List<T> items;
}
