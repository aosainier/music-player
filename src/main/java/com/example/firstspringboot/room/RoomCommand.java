package com.example.firstspringboot.room;

/** Commands submitted by an authenticated room member. Position is in seconds. */
public record RoomCommand(String type, Long songId, Boolean playing, Double position, String text) {
}
