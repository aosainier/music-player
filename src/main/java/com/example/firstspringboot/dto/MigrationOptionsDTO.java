package com.example.firstspringboot.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.nio.file.Path;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class MigrationOptionsDTO {

    private Path uploadsRoot;

    private int batchSize;

    private Path manifestOutputPath;
}
