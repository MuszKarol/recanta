package io.github.muszkarol.recanta.commons.schedule;

/** Lets one replica of a service run a scheduled job while the others skip it. */
@FunctionalInterface
public interface ClusterLock {

    /** @return false when another replica holds the lock and the job was skipped */
    boolean run(String name, Runnable job);
}
