package com.example.firstspringboot.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.firstspringboot.entity.FileUploadRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface FileUploadRecordMapper extends BaseMapper<FileUploadRecord> {

    @Select("SELECT * FROM file_upload_record WHERE bucket = #{bucket} AND object_key = #{objectKey} FOR UPDATE")
    FileUploadRecord selectByBucketAndKeyForUpdate(@Param("bucket") String bucket,
                                                   @Param("objectKey") String objectKey);

    @Select("SELECT * FROM file_upload_record WHERE id = #{id} FOR UPDATE")
    FileUploadRecord selectByIdForUpdate(@Param("id") Long id);
}
