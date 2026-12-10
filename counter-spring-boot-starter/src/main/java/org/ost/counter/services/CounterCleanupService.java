package org.ost.counter.services;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.ost.counter.repository.CounterRepository;
import org.springframework.stereotype.Service;

/** Deletes the rows of counters whose window is over; safe to run in every instance at once, as a second run finds nothing left to delete. */
@Slf4j
@Service
@RequiredArgsConstructor
public class CounterCleanupService {

    private final CounterRepository repository;

    public void cleanup() {
        log.info("Counter cleanup finished: deletedRows={}", repository.deleteExpired());
    }
}
