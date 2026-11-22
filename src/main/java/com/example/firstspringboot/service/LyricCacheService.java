package com.example.firstspringboot.service;

import java.util.concurrent.TimeUnit;

/** 可降级的歌词缓存，任何 Redis 故障都视为缓存未命中，由调用方回源数据库。 */
public interface LyricCacheService {

    String get(String key);

    void put(String key, String value, long timeout, TimeUnit unit);

    void evict(String key);
}
