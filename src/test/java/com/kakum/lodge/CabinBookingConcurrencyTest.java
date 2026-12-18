package com.kakum.lodge;

import com.kakum.lodge.dto.BookingResult;
import com.kakum.lodge.dto.CabinBookingRequest;
import com.kakum.lodge.exception.ConflictException;
import com.kakum.lodge.repository.BookingRepository;
import com.kakum.lodge.service.CabinBookingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

// Many requests arriving at exactly the same moment, sent straight to the service.
@SpringBootTest
@Import(FixedClockConfig.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class CabinBookingConcurrencyTest {

    private static final int THREADS = 10;
    private static final long CABIN = 3L;

    @Autowired
    private CabinBookingService service;

    @Autowired
    private BookingRepository bookings;

    private final CabinBookingRequest request = new CabinBookingRequest(
            LocalDate.of(2027, 3, 1), LocalDate.of(2027, 3, 4), 4, "Kofi Boateng", "0209998877");

    @Test
    void sameKeyAtTheSameTimeCreatesExactlyOneBooking() throws Exception {
        List<Outcome> outcomes = runAtOnce(i -> () -> service.book(CABIN, "same-key-0001", request));

        assertThat(outcomes).allMatch(Outcome::succeeded);
        assertThat(outcomes).filteredOn(o -> !o.result().replayed()).hasSize(1);
        assertThat(outcomes.stream().map(o -> o.result().booking().id()).distinct()).hasSize(1);
        assertThat(bookings.findByCabinId(CABIN)).hasSize(1);
    }

    @Test
    void overlappingRequestsAtTheSameTimeLetExactlyOneThrough() throws Exception {
        List<Outcome> outcomes = runAtOnce(i -> () -> service.book(CABIN, "different-key-" + i, request));

        assertThat(outcomes).filteredOn(Outcome::succeeded).hasSize(1);
        assertThat(outcomes).filteredOn(o -> o.error() instanceof ConflictException).hasSize(THREADS - 1);
        assertThat(bookings.findByCabinId(CABIN)).hasSize(1);
    }

    // --- helpers ---

    private record Outcome(BookingResult result, Throwable error) {
        boolean succeeded() { return error == null; }
    }

    private interface TaskFactory {
        Callable<BookingResult> task(int index);
    }

    /** Starts every task together, then collects each result or exception. */
    private List<Outcome> runAtOnce(TaskFactory factory) throws InterruptedException {
        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        CountDownLatch startTogether = new CountDownLatch(1);
        try {
            List<Future<BookingResult>> futures = new ArrayList<>();
            for (int i = 0; i < THREADS; i++) {
                Callable<BookingResult> task = factory.task(i);
                futures.add(pool.submit(() -> {
                    startTogether.await();
                    return task.call();
                }));
            }
            startTogether.countDown();

            List<Outcome> outcomes = new ArrayList<>();
            for (Future<BookingResult> future : futures) {
                try {
                    outcomes.add(new Outcome(future.get(), null));
                } catch (ExecutionException e) {
                    outcomes.add(new Outcome(null, e.getCause()));
                }
            }
            return outcomes;
        } finally {
            pool.shutdownNow();
        }
    }
}
