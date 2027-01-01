package com.example.firstspringboot.dto;

import lombok.Data;

@Data
public class RecentPlayDTO {

    private long songId;

    private int plays;

    private int daysAgo;
}
