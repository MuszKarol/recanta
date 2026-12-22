package io.github.muszkarol.recanta.commons.schedule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Tag("integration")
@Testcontainers(disabledWithoutDocker = true)
class PostgresClusterLockIT {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18-alpine");

    static PostgresClusterLock first;
    static PostgresClusterLock second;

    @BeforeAll
    static void connect() {
        first = new PostgresClusterLock(dataSource());
        second = new PostgresClusterLock(dataSource());
    }

    @Test
    void skipsTheJobWhileAnotherReplicaRunsIt() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch finish = new CountDownLatch(1);
        AtomicInteger runs = new AtomicInteger();
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<Boolean> running = executor.submit(() -> first.run("anchor", () -> {
                runs.incrementAndGet();
                started.countDown();
                await(finish);
            }));
            try {
                await(started);
                assertThat(second.run("anchor", runs::incrementAndGet)).isFalse();
                assertThat(second.run("retention", runs::incrementAndGet)).isTrue();
            } finally {
                finish.countDown();
            }
            assertThat(running.get(10, TimeUnit.SECONDS)).isTrue();
        }

        assertThat(runs).hasValue(2);
        assertThat(second.run("anchor", runs::incrementAndGet)).isTrue();
    }

    @Test
    void releasesTheLockWhenTheJobFails() {
        assertThatThrownBy(() -> first.run("failing", () -> {
            throw new IllegalStateException("broken");
        })).isInstanceOf(IllegalStateException.class).hasMessage("broken");

        assertThat(second.run("failing", () -> { })).isTrue();
    }

    private static void await(CountDownLatch latch) {
        try {
            assertThat(latch.await(10, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private static PGSimpleDataSource dataSource() {
        PGSimpleDataSource dataSource = new PGSimpleDataSource();
        dataSource.setUrl(POSTGRES.getJdbcUrl());
        dataSource.setUser(POSTGRES.getUsername());
        dataSource.setPassword(POSTGRES.getPassword());
        return dataSource;
    }
}
