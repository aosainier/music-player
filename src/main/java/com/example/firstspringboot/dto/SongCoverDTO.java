package com.example.firstspringboot.dto;

import lombok.Data;
import lombok.ToString;

/**
 * 歌曲封面获取结果，支持地址跳转或直接返回图片
 */
@Data
public class SongCoverDTO {

    private String redirectUrl;

    @ToString.Exclude
    private byte[] data;

    private String extension;
}
