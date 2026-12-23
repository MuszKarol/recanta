package io.github.muszkarol.recanta.commons.tenancy;

import org.jspecify.annotations.Nullable;

/**
 * The tenant whose rows the current thread works on. Database connections taken while a tenant is bound only see
 * and accept that tenant's rows; with none bound the work runs across tenants (schedulers, relays, workflows).
 */
public final class TenantScope {

    private static final ThreadLocal<@Nullable String> CURRENT = new ThreadLocal<>();

    private TenantScope() {}

    public static @Nullable String current() {
        return CURRENT.get();
    }

    /** Binds a tenant until the returned binding is closed, which restores the previous one. */
    public static Binding bind(@Nullable String tenantId) {
        @Nullable String previous = CURRENT.get();
        set(tenantId);
        return () -> set(previous);
    }

    static void set(@Nullable String tenantId) {
        if (tenantId == null || tenantId.isBlank()) {
            CURRENT.remove();
        } else {
            CURRENT.set(tenantId);
        }
    }

    @FunctionalInterface
    public interface Binding extends AutoCloseable {

        @Override
        void close();
    }
}
