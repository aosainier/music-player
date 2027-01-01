package com.example.firstspringboot.dto;

import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class DailyPlayStatDTO {

    private LocalDate statDate;
    private Long playCount;
}
