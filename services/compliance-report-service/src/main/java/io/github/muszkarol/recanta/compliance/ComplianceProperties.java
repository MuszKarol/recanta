package io.github.muszkarol.recanta.compliance;

import java.time.Duration;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param clientRegistration   OAuth client used to read recall-service and lineage-service; tokens carry one
 *                             tenant, so {@code tenantRegistrations} maps other tenants to their own clients
 * @param dpoContacts          contact point per tenant (Art. 33(3)(b)), prefilled in drafts
 * @param archiveBucket        bucket with object lock and default retention for exports
 */
@ConfigurationProperties("recanta.compliance")
public record ComplianceProperties(
        String recallUrl,
        String lineageUrl,
        @Nullable String clientRegistration,
        @Nullable Map<String, String> tenantRegistrations,
        @Nullable String defaultDpoContact,
        @Nullable Map<String, String> dpoContacts,
        @Nullable String archiveBucket,
        @Nullable Duration retryInitial,
        @Nullable Duration retryMax,
        @Nullable Duration lease,
        @Nullable Integer batchSize) {

    public ComplianceProperties {
        clientRegistration = clientRegistration == null ? "platform" : clientRegistration;
        tenantRegistrations = tenantRegistrations == null ? Map.of() : Map.copyOf(tenantRegistrations);
        defaultDpoContact = defaultDpoContact == null || defaultDpoContact.isBlank()
                ? "[DPO name and contact details]" : defaultDpoContact;
        dpoContacts = dpoContacts == null ? Map.of() : Map.copyOf(dpoContacts);
        archiveBucket = archiveBucket == null ? "recanta-breach-reports" : archiveBucket;
        retryInitial = retryInitial == null ? Duration.ofSeconds(30) : retryInitial;
        retryMax = retryMax == null ? Duration.ofMinutes(10) : retryMax;
        lease = lease == null ? Duration.ofMinutes(2) : lease;
        batchSize = batchSize == null ? 20 : batchSize;
    }

    public String registrationFor(String tenantId) {
        return tenantRegistrations.getOrDefault(tenantId, clientRegistration);
    }

    public String dpoContactFor(String tenantId) {
        return dpoContacts.getOrDefault(tenantId, defaultDpoContact);
    }
}
