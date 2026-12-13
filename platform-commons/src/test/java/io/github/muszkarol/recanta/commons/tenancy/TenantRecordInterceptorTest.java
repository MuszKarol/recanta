package io.github.muszkarol.recanta.commons.tenancy;

import static org.assertj.core.api.Assertions.assertThat;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;

class TenantRecordInterceptorTest {

    private final TenantRecordInterceptor interceptor = new TenantRecordInterceptor();

    @Test
    void readsTheEnvelopeTenantPastNestedFields() {
        String message = """
                {"eventId":"evt_1","meta":{"tenantId":"nested","list":[1,{"a":2}]},"tenantId":"acme",\
                "payload":{"tenantId":"acme"}}""";

        assertThat(TenantRecordInterceptor.tenantOf(message)).isEqualTo("acme");
    }

    @Test
    void anythingButAStringTenantBindsNoTenant() {
        assertThat(TenantRecordInterceptor.tenantOf("{\"eventId\":\"evt_1\",\"tenantId\":null}")).isNull();
        assertThat(TenantRecordInterceptor.tenantOf("{\"eventId\":\"evt_1\",\"payload\":{\"tenantId\":\"x\"}}"))
                .isNull();
        assertThat(TenantRecordInterceptor.tenantOf("[\"acme\"]")).isNull();
        assertThat(TenantRecordInterceptor.tenantOf("{\"tenantId\":")).isNull();
        assertThat(TenantRecordInterceptor.tenantOf("not json")).isNull();
    }

    @Test
    void bindsTheTenantOnlyWhileTheRecordIsHandled() {
        var record = new ConsumerRecord<Object, Object>("topic", 0, 0L, "acme", "{\"tenantId\":\"acme\"}");

        interceptor.intercept(record, null);
        assertThat(TenantScope.current()).isEqualTo("acme");

        interceptor.afterRecord(record, null);
        assertThat(TenantScope.current()).isNull();
    }
}
