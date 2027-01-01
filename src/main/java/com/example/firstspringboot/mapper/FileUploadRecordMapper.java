package com.example.firstspringboot.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.firstspringboot.entity.FileUploadRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface FileUploadRecordMapper extends BaseMapper<FileUploadRecord> {

    FileUploadRecord selectByBucketAndKeyForUpdate(
            @Param("bucket") String bucket,
            @Param("objectKey") String objectKey);

    FileUploadRecord selectByIdForUpdate(@Param("id") Long id);
}
