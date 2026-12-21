package com.example.firstspringboot.service;

import com.example.firstspringboot.dto.AudioPresignDTO;
import com.example.firstspringboot.enums.ImageCategory;
import com.example.firstspringboot.vo.FileUploadVO;
import com.example.firstspringboot.vo.PresignUploadVO;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Path;

/**
 * 统一文件存储服务：封装头像/封面图片上传以及大音频预签名直传。
 */
public interface StorageService {

    /** 校验并上传图片（仅限 jpg/png/webp 且 <= 5MB），返回可访问地址。 */
    FileUploadVO uploadImage(MultipartFile file, ImageCategory category);

    /** 校验音频格式与大小上限（仅限 mp3/flac/wav 且 <= 50MB），生成预签名 PUT 直传地址。 */
    PresignUploadVO presignAudioUpload(AudioPresignDTO request);

    /** 为私有音频桶中的对象生成临时可读的预签名 GET 试听地址。 */
    String presignAudioRead(String bucket, String objectKey);

    /** 按指定有效期（秒）为私有音频桶对象生成预签名 GET 地址。 */
    default String presignAudioRead(String bucket, String objectKey, int expireSeconds) {
        return presignAudioRead(bucket, objectKey);
    }

    /** 将对象存储中的文件下载至临时文件，供后台歌词识别等任务处理（调用方负责删除）。 */
    Path downloadToTempFile(String bucket, String objectKey) throws IOException;

    /** 下载与校验元数据相符的对象快照。对象已变化时拒绝下载。 */
    default Path downloadToTempFile(String bucket, String objectKey, String expectedEtag) throws IOException {
        throw new UnsupportedOperationException("当前存储实现不支持按 ETag 下载");
    }

    /** 获取对象元数据（不存在返回 null）。 */
    default StorageObjectStat statObject(String bucket, String objectKey) {
        throw new UnsupportedOperationException("当前存储实现不支持 statObject");
    }

    /** 读取对象前 maxBytes 字节，用于文件头魔数校验。 */
    default byte[] readObjectHead(String bucket, String objectKey, int maxBytes) throws IOException {
        throw new UnsupportedOperationException("当前存储实现不支持 readObjectHead");
    }

    /** 将对象从源位置复制到目标位置（用于临时上传键隔离固化到正式对象键）。 */
    default void copyObject(String sourceBucket, String sourceKey, String targetBucket, String targetKey) {
        throw new UnsupportedOperationException("当前存储实现不支持 copyObject");
    }

    /** 在对象存储端匹配源 ETag 后再复制，避免固化校验后的其他版本。 */
    default void copyObject(String sourceBucket, String sourceKey, String targetBucket, String targetKey,
                            String expectedSourceEtag) {
        throw new UnsupportedOperationException("当前存储实现不支持按 ETag 复制");
    }

    /** 删除指定对象。 */
    default void deleteObject(String bucket, String objectKey) {
        throw new UnsupportedOperationException("当前存储实现不支持 deleteObject");
    }

    /** 上传本地文件至指定桶与对象键（用于历史文件分批迁移）。 */
    default void putLocalFile(String bucket, String objectKey, Path localFile, String contentType) throws IOException {
        throw new UnsupportedOperationException("当前存储实现不支持 putLocalFile");
    }

    /** 构造公开读对象访问地址。 */
    default String buildPublicUrl(String bucket, String objectKey) {
        throw new UnsupportedOperationException("当前存储实现不支持 buildPublicUrl");
    }

    record StorageObjectStat(long size, String etag, String contentType) {
    }
}
