package com.kakum.lodge.repository;

import com.kakum.lodge.config.LodgeProperties;
import com.kakum.lodge.model.IdempotencyRecord;
import org.springframework.stereotype.Repository;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Remembers each Idempotency-Key for a limited time (lodge.idempotency-key-ttl).
 * Expired keys are removed, so the store cannot grow without bound.
 */
@Repository
public class IdempotencyRepository {

    private record Entry(IdempotencyRecord record, Instant expiresAt) {
    }

    private final Map<String, Entry> store = new ConcurrentHashMap<>();
    private final Clock clock;
    private final Duration ttl;

    public IdempotencyRepository(Clock clock, LodgeProperties lodge) {
        this.clock = clock;
        this.ttl = lodge.idempotencyKeyTtl();
    }

    /** Empty if the key was never seen or has expired. */
    public Optional<IdempotencyRecord> findByKey(String key) {
        Entry entry = store.get(key);
        if (entry == null) {
            return Optional.empty();
        }
        if (isExpired(entry, clock.instant())) {
            store.remove(key, entry);
            return Optional.empty();
        }
        return Optional.of(entry.record());
    }

    public void save(IdempotencyRecord record) {
        Instant now = clock.instant();
        store.values().removeIf(entry -> isExpired(entry, now));
        store.put(record.key(), new Entry(record, now.plus(ttl)));
    }

    /** Number of keys currently remembered. */
    public int size() {
        return store.size();
    }

    private static boolean isExpired(Entry entry, Instant now) {
        return !now.isBefore(entry.expiresAt());
    }
}
