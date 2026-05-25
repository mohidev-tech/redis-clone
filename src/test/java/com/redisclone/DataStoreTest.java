package com.redisclone;

import com.redisclone.store.DataStore;
import com.redisclone.store.EvictionPolicy;
import com.redisclone.store.RedisValue;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DataStoreTest {

    @Test
    void setGetRoundtrip() {
        DataStore s = new DataStore(1_000_000, EvictionPolicy.LRU);
        s.set("k", RedisValue.builder()
                .value("v")
                .type(RedisValue.ValueType.STRING)
                .expirationTime(-1)
                .build());
        assertEquals("v", s.get("k").getValue());
        s.shutdown();
    }

    @Test
    void expiredKeyReturnsNullAndIsRemoved() throws Exception {
        DataStore s = new DataStore(1_000_000, EvictionPolicy.LRU);
        s.set("k", RedisValue.builder()
                .value("v")
                .type(RedisValue.ValueType.STRING)
                .expirationTime(System.currentTimeMillis() + 50)
                .build());
        Thread.sleep(80);
        assertNull(s.get("k"));
        assertFalse(s.exists("k"));
        s.shutdown();
    }

    @Test
    void ttlReturnsMinusTwoWhenMissing() {
        DataStore s = new DataStore(1_000_000, EvictionPolicy.LRU);
        assertEquals(-2L, s.ttl("nope"));
        s.shutdown();
    }

    @Test
    void keysGlob() {
        DataStore s = new DataStore(1_000_000, EvictionPolicy.LRU);
        for (String k : new String[]{"user:1", "user:2", "post:1"}) {
            s.set(k, RedisValue.builder().value("v").expirationTime(-1).build());
        }
        assertEquals(2, s.keys("user:*").size());
        s.shutdown();
    }
}
