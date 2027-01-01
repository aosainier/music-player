package com.example.firstspringboot.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class FileUploadCleanupVO {

    private int markedExpired;
    private int cleaned;
    private int failed;
    private List<String> failureReasons;
}
