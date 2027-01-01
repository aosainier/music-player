package com.example.firstspringboot.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 一起听房间的 WebSocket 操作，成员身份由连接提供。 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RoomCommandDTO {

    /** 操作类型，如 ADD、PLAYBACK、CHAT。 */
    private String type;

    private Long songId;

    private Boolean playing;

    /** 播放位置，单位为秒。 */
    private Double position;

    private String text;
}
