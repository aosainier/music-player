package com.example.firstspringboot.room;

import com.fasterxml.jackson.annotation.JsonAutoDetect;

import java.util.ArrayList;
import java.util.List;

@JsonAutoDetect(fieldVisibility = JsonAutoDetect.Visibility.ANY)
final class RoomState {
    String code;
    long hostId;
    long revision;
    Long songId;
    boolean playing;
    double position;
    long updatedAt;
    List<Member> members = new ArrayList<>();
    List<Long> queue = new ArrayList<>();
    List<RoomSnapshot.Message> messages = new ArrayList<>();

    record Member(long userId, long lastSeen, long lastChat) {}

    void expireMembers(long now, long timeout) {
        if (members.removeIf(member -> now - member.lastSeen() >= timeout)) {
            revision++;
            selectHost(now);
        }
    }

    void selectHost(long now) {
        if (members.stream().anyMatch(member -> member.userId() == hostId)) return;
        hostId = members.isEmpty() ? 0 : members.get(0).userId();
        if (hostId == 0 && playing) {
            position += Math.max(0, now - updatedAt) / 1000.0;
            playing = false;
            updatedAt = now;
        }
    }

    void playback(Long songId, boolean playing, double position, long now) {
        this.songId = songId;
        this.playing = playing;
        this.position = position;
        this.updatedAt = now;
        revision++;
    }
}
