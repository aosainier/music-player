package com.example.firstspringboot.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class MigrationMappingEntryDTO {

    private String entityType;

    private Long entityId;

    private String oldRef;

    private String newRef;

    private String bucket;

    private String objectKey;

    private long size;

    private String sha256;

    private Instant migratedAt;
}
