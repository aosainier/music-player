package com.example.firstspringboot.enums;

/**
 * 审计日志记录的操作类型
 */
public enum AuditAction {

    SONG_AUDIT_APPROVE,

    SONG_AUDIT_REJECT,

    SONG_BAN,

    SONG_UNBAN,

    SONG_PUBLISH_CHANGE,

    SONG_RESUBMIT,

    REPORT_RESOLVE,

    REPORT_DISMISS,

    CREATOR_REVIEW_APPROVE,

    CREATOR_REVIEW_REJECT,

    LYRIC_APPROVE
}
