package io.github.muszkarol.recanta.commons.testing;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Arrays;
import java.util.function.IntFunction;

/** Timing checks with wide margins: they catch quadratic blow-ups and big regressions, not small ones. */
public final class Performance {

    private static final int RUNS = 3;

    private Performance() {
    }

    /** Median wall time of a few runs, after one warm-up run. */
    public static Duration median(Runnable work) {
        work.run();
        long[] nanos = new long[RUNS];
        for (int i = 0; i < RUNS; i++) {
            long start = System.nanoTime();
            work.run();
            nanos[i] = System.nanoTime() - start;
        }
        Arrays.sort(nanos);
        return Duration.ofNanos(nanos[RUNS / 2]);
    }

    public static void assertWithin(Duration budget, Runnable work) {
        assertThat(median(work)).as("median time").isLessThanOrEqualTo(budget);
    }

    /**
     * Four times the input may take at most {@code maxRatio} times as long. Linear work gives about 4; quadratic
     * gives 16, so a ratio of 8 separates them with room for noise.
     */
    public static void assertScalesLinearly(IntFunction<Runnable> workForSize, int size, double maxRatio) {
        Duration small = median(workForSize.apply(size));
        Duration large = median(workForSize.apply(size * 4));
        double ratio = (double) large.toNanos() / Math.max(small.toNanos(), 1_000_000);
        assertThat(ratio).as("time for 4x input (%s) over time for 1x (%s)", large, small)
                .isLessThanOrEqualTo(maxRatio);
    }
}
