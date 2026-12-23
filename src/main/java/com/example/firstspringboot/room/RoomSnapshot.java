package com.example.firstspringboot.room;

import com.example.firstspringboot.vo.SongVO;

import java.util.List;

/** Room state with playback coordinates anchored at updatedAt in epoch milliseconds. */
public record RoomSnapshot(String code, long hostId, List<Member> members, List<SongVO> queue,
                           Long songId, boolean playing, double position, long updatedAt, long revision,
                           List<Message> messages, long serverTime) {
    public record Member(long userId) {}
    public record Message(long userId, String text, long sentAt) {}
}
