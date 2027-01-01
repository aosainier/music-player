package com.example.firstspringboot.service;

import com.example.firstspringboot.dto.RoomCommandDTO;
import com.example.firstspringboot.vo.RoomSnapshotVO;

/** 一起听房间的成员管理与播放同步。 */
public interface RoomService {

    RoomSnapshotVO create(long userId);

    RoomSnapshotVO join(String code, long userId);

    RoomSnapshotVO snapshot(String code, long userId);

    /** 校验成员身份后签发一次性 WebSocket 连接票据。 */
    String issueTicket(String code, long userId);

    /** 清理超时成员，房间不存在或版本未更新时返回 null。 */
    RoomSnapshotVO sweep(String code, long knownRevision);

    /** 刷新成员在线时间，版本未更新时返回 null。 */
    RoomSnapshotVO heartbeat(String code, long userId, long knownRevision);

    RoomSnapshotVO command(String code, long userId, RoomCommandDTO command);
}
