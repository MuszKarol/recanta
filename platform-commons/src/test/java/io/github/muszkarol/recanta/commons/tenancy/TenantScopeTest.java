package io.github.muszkarol.recanta.commons.tenancy;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TenantScopeTest {

    @Test
    void bindingRestoresThePreviousTenant() {
        try (var _ = TenantScope.bind("acme")) {
            try (var _ = TenantScope.bind("globex")) {
                assertThat(TenantScope.current()).isEqualTo("globex");
            }
            assertThat(TenantScope.current()).isEqualTo("acme");
        }
        assertThat(TenantScope.current()).isNull();
    }

    @Test
    void blankTenantMeansNoTenant() {
        try (var _ = TenantScope.bind(" ")) {
            assertThat(TenantScope.current()).isNull();
        }
    }
}
