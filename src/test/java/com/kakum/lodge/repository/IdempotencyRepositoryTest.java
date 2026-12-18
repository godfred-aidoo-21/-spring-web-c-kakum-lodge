package com.kakum.lodge.repository;

import com.kakum.lodge.config.LodgeProperties;
import com.kakum.lodge.model.Booking;
import com.kakum.lodge.model.IdempotencyRecord;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Currency;

import static org.assertj.core.api.Assertions.assertThat;

class IdempotencyRepositoryTest {

    /** A clock the test can move forward. */
    private static final class MovableClock extends Clock {
        private Instant now = Instant.parse("2027-01-01T08:00:00Z");

        void advance(Duration duration) { now = now.plus(duration); }

        @Override public Instant instant() { return now; }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
    }

    private final MovableClock clock = new MovableClock();
    private final IdempotencyRepository repository = new IdempotencyRepository(clock,
            new LodgeProperties(ZoneId.of("Africa/Accra"), Currency.getInstance("GHS"), Duration.ofHours(24)));

    private static IdempotencyRecord record(String key) {
        Booking booking = new Booking(3L, 2L,
                LocalDate.of(2027, 2, 10), LocalDate.of(2027, 2, 13), 3, "Ama Mensah", "0244000111");
        return new IdempotencyRecord(key, "fingerprint", booking);
    }

    @Test
    void keyIsRememberedWithinItsLifetime() {
        repository.save(record("key-00000001"));
        clock.advance(Duration.ofHours(23));

        assertThat(repository.findByKey("key-00000001")).isPresent();
    }

    @Test
    void expiredKeyIsForgottenAndTreatedAsNew() {
        repository.save(record("key-00000001"));
        clock.advance(Duration.ofHours(24));

        assertThat(repository.findByKey("key-00000001")).isEmpty();
        assertThat(repository.size()).isZero();
    }

    @Test
    void savingRemovesExpiredKeysSoTheStoreDoesNotGrowForever() {
        repository.save(record("key-00000001"));
        repository.save(record("key-00000002"));
        clock.advance(Duration.ofHours(25));

        repository.save(record("key-00000003"));

        assertThat(repository.size()).isEqualTo(1);
        assertThat(repository.findByKey("key-00000003")).isPresent();
    }
}
