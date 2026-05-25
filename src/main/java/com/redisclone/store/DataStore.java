package com.redisclone.store;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class DataStore {

    private static final Logger log = LoggerFactory.getLogger(DataStore.class);

    private final ConcurrentHashMap<String, RedisValue> data = new ConcurrentHashMap<>();
    private final ScheduledExecutorService expirationExecutor = Executors.newScheduledThreadPool(1, r -> {
        Thread t = new Thread(r, "expiration-sweeper");
        t.setDaemon(true);
        return t;
    });

    private final long maxMemory;
    private final EvictionPolicy evictionPolicy;
    private volatile long currentMemory = 0;

    public DataStore(long maxMemory, EvictionPolicy evictionPolicy) {
        this.maxMemory = maxMemory;
        this.evictionPolicy = evictionPolicy;
        startExpirationCleanup();
    }

    public RedisValue get(String key) {
        RedisValue v = data.get(key);
        if (v == null) return null;
        if (v.isExpired()) {
            data.remove(key);
            return null;
        }
        v.recordAccess();
        return v;
    }

    public synchronized void set(String key, RedisValue value) {
        if (currentMemory > maxMemory) evict();

        RedisValue old = data.remove(key);
        if (old != null) currentMemory -= estimateSize(old.getValue());

        long now = System.currentTimeMillis();
        value.setCreatedAt(now);
        value.setLastAccessedAt(now);
        data.put(key, value);

        currentMemory += estimateSize(value.getValue());
    }

    public synchronized void delete(String key) {
        RedisValue v = data.remove(key);
        if (v != null) currentMemory -= estimateSize(v.getValue());
    }

    public boolean exists(String key) {
        RedisValue v = data.get(key);
        if (v == null) return false;
        if (v.isExpired()) {
            data.remove(key);
            return false;
        }
        return true;
    }

    public Set<String> keys(String pattern) {
        Set<String> out = new HashSet<>();
        String regex = patternToRegex(pattern);
        data.forEach((k, v) -> {
            if (!v.isExpired() && k.matches(regex)) out.add(k);
        });
        return out;
    }

    public void expire(String key, long ttlMs) {
        RedisValue v = data.get(key);
        if (v != null) v.setExpirationTime(System.currentTimeMillis() + ttlMs);
    }

    public long ttl(String key) {
        RedisValue v = data.get(key);
        if (v == null) return -2;
        if (v.isExpired()) {
            data.remove(key);
            return -2;
        }
        return v.getTTL();
    }

    public synchronized void flushAll() {
        data.clear();
        currentMemory = 0;
        log.info("All data flushed");
    }

    public Map<String, Object> getStats() {
        return Map.of(
                "keys", data.size(),
                "memoryUsed", currentMemory,
                "memoryMax", maxMemory,
                "memoryPercent", maxMemory == 0 ? 0 : (double) currentMemory / maxMemory * 100,
                "evictionPolicy", evictionPolicy.name()
        );
    }

    private synchronized void evict() {
        log.info("Evicting keys, memory used: {} of {}", currentMemory, maxMemory);
        int n = Math.max(1, (int) (data.size() * 0.25));

        Comparator<Map.Entry<String, RedisValue>> order = switch (evictionPolicy) {
            case LRU -> Comparator.comparing(e -> e.getValue().getLastAccessedAt());
            case LFU -> Comparator.comparing(e -> e.getValue().getAccessCount());
            case FIFO -> Comparator.comparing(e -> e.getValue().getCreatedAt());
        };

        data.entrySet().stream().sorted(order).limit(n).forEach(e -> {
            RedisValue removed = data.remove(e.getKey());
            if (removed != null) currentMemory -= estimateSize(removed.getValue());
            log.debug("Evicted key: {}", e.getKey());
        });
    }

    private void startExpirationCleanup() {
        expirationExecutor.scheduleAtFixedRate(() -> {
            List<String> toDelete = new ArrayList<>();
            data.forEach((k, v) -> { if (v.isExpired()) toDelete.add(k); });
            toDelete.forEach(this::delete);
            if (!toDelete.isEmpty()) log.debug("Cleaned {} expired keys", toDelete.size());
        }, 1, 1, TimeUnit.SECONDS);
    }

    private long estimateSize(Object v) {
        if (v == null) return 0;
        return switch (v) {
            case String s -> s.length() * 2L;
            case List<?> l -> l.size() * 50L;
            case Set<?> s -> s.size() * 50L;
            case Map<?, ?> m -> m.size() * 100L;
            default -> 100L;
        };
    }

    private String patternToRegex(String pattern) {
        StringBuilder regex = new StringBuilder();
        for (char c : pattern.toCharArray()) {
            switch (c) {
                case '*' -> regex.append(".*");
                case '?' -> regex.append(".");
                case '.', '(', ')', '+', '\\', '^', '$', '{', '}', '|' -> regex.append('\\').append(c);
                default  -> regex.append(c);
            }
        }
        return regex.toString();
    }

    public void shutdown() {
        expirationExecutor.shutdown();
    }
}
