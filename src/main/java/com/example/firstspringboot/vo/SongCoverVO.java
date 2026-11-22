package com.example.firstspringboot.vo;

import lombok.Data;

/** 封面获取结果；redirectUrl 非空时跳转，data 非空时返回图片，无结果时返回 null。 */
@Data
public class SongCoverVO {
    private String redirectUrl;
    private byte[] data;
    private String extension;
}
