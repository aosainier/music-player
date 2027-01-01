package com.example.firstspringboot.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class RollbackReportVO {

    private int totalEntries;
    private int restored;
    private int skipped;
    private List<String> errors;
}
