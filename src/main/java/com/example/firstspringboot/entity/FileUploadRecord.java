package com.example.firstspringboot.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.example.firstspringboot.enums.FileUploadStatus;
import com.example.firstspringboot.enums.FileUploadType;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("file_upload_record")
public class FileUploadRecord {
    @TableId(type = IdType.AUTO)
    private Long id;

    private Long uploaderId;
    private String bucket;
    private String objectKey;
    private String finalObjectKey;
    private FileUploadType fileType;
    private String contentType;
    private Long declaredSize;
    private Long actualSize;
    private String objectEtag;
    private FileUploadStatus status;
    private Long boundTargetId;
    private LocalDateTime createdAt;
    private LocalDateTime expiresAt;
    private LocalDateTime tempCleanedAt;

    /** 由数据库在记录更新时维护。 */
    @TableField(updateStrategy = FieldStrategy.NEVER)
    private LocalDateTime updatedAt;
}
