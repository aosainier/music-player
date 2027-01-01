package com.example.firstspringboot.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class LyricWorkerRequestDTO {

    private String audio;

    private String reference;

    private String embedded;

    private String model;
}
