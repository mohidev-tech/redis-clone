package com.redisclone.store;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RedisValue implements Serializable {

    private static final long serialVersionUID = 1L;

    private Object value;
    private ValueType type;
    private long expirationTime; // epoch millis, or -1 = no expiry
    private long createdAt;
    private long lastAccessedAt;
    private long accessCount;

    public enum ValueType {
        STRING, LIST, SET, HASH, ZSET
    }

    public boolean isExpired() {
        if (expirationTime == -1) return false;
        return System.currentTimeMillis() > expirationTime;
    }

    public void recordAccess() {
        this.lastAccessedAt = System.currentTimeMillis();
        this.accessCount++;
    }

    public long getTTL() {
        if (expirationTime == -1) return -1;
        long ttl = expirationTime - System.currentTimeMillis();
        return ttl > 0 ? ttl : 0;
    }
}
