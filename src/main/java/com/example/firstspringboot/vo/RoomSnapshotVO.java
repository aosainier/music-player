package com.example.firstspringboot.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 一起听房间快照，供 HTTP 查询和 WebSocket 广播共用。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RoomSnapshotVO {

    private String code;

    private long hostId;

    private List<Member> members;

    private List<SongVO> queue;

    private Long songId;

    private boolean playing;

    /**
     * 在 updatedAt 时刻的播放位置，单位为秒。
     */
    private double position;

    /**
     * 播放状态最后变更的毫秒时间戳。
     */
    private long updatedAt;

    /**
     * 客户端用来识别重复和过期快照的版本号。
     */
    private long revision;

    private List<Message> messages;

    /**
     * 服务端生成快照时的毫秒时间戳。
     */
    private long serverTime;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Member {

        private long userId;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Message {

        private long userId;

        private String text;

        /**
         * 消息发送时间（毫秒时间戳）
         */
        private long sentAt;
    }
}
