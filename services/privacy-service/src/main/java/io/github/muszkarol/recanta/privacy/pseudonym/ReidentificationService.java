package io.github.muszkarol.recanta.privacy.pseudonym;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.privacy.detection.EntityType;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Lookup (value to token, for GDPR Art. 15 and 17) and re-identification (token to value, for Art. 34 notices).
 * Both need dedicated scopes and every call is audited.
 */
public class ReidentificationService {

    public static final String LOOKUP_SCOPE = "pii:lookup";
    public static final String REIDENTIFY_SCOPE = "pii:reidentify";

    public record Lookup(String token, List<String> versionIds) {}

    private final Pseudonymizer pseudonymizer;
    private final ValueVault vault;
    private final PseudonymStore store;
    private final AuditClient audit;
    private final Clock clock;

    public ReidentificationService(Pseudonymizer pseudonymizer, ValueVault vault, PseudonymStore store,
            AuditClient audit, Clock clock) {
        this.pseudonymizer = pseudonymizer;
        this.vault = vault;
        this.store = store;
        this.audit = audit;
        this.clock = clock;
    }

    public Lookup lookup(CallerContext caller, EntityType type, String value) {
        require(caller, LOOKUP_SCOPE);
        String token = pseudonymizer.token(caller.tenantId(), type.name() + ":" + Normalizer.normalize(type, value));
        List<String> versions = store.versionsContaining(caller.tenantId(), token);
        record(caller, "pii.lookup", token, Map.of("type", type.name(), "versions", String.valueOf(versions.size())));
        return new Lookup(token, versions);
    }

    public Optional<String> reidentify(CallerContext caller, String token, String justification) {
        require(caller, REIDENTIFY_SCOPE);
        if (caller.isDelegated()) {
            throw new SecurityException("Re-identification needs a person, not an agent acting for one");
        }
        record(caller, "pii.reidentified", token, Map.of("justification", justification));
        return store.find(caller.tenantId(), token).map(p -> vault.decrypt(caller.tenantId(), p.ciphertext()));
    }

    private static void require(CallerContext caller, String scope) {
        if (!caller.hasScope(scope)) {
            throw new SecurityException("Scope " + scope + " required");
        }
    }

    private void record(CallerContext caller, String action, String token, Map<String, String> attrs) {
        audit.record(new AuditEvent(clock.instant(), caller.tenantId(), caller.isDelegated() ? "AGENT" : "USER",
                caller.subjectId(), action, "pseudonym", token, "ALLOW", null, attrs));
    }
}
