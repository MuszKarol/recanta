package io.github.muszkarol.recanta.revocations.application;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.revocations.domain.FeedException;
import io.github.muszkarol.recanta.revocations.domain.SecretCipher;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import org.springframework.transaction.annotation.Transactional;

/**
 * Issues signing secrets. The HMAC key is the UTF-8 of the whole {@code whsec_} string, returned only once; older
 * secrets stay valid for the grace period so the agent can switch without dropping webhooks.
 */
@Transactional
public class WebhookSecrets {

    public static final String WRITE_SCOPE = "agents:write";

    public record IssuedSecret(String agentId, String secret, Instant createdAt, Instant previousValidUntil) {}

    private final FeedPorts.EndpointStore endpoints;
    private final FeedPorts.SecretStore secrets;
    private final SecretCipher cipher;
    private final AuditClient audit;
    private final Clock clock;
    private final Duration grace;
    private final SecureRandom random = new SecureRandom();

    public WebhookSecrets(FeedPorts.EndpointStore endpoints, FeedPorts.SecretStore secrets, SecretCipher cipher,
            AuditClient audit, Clock clock, Duration grace) {
        this.endpoints = endpoints;
        this.secrets = secrets;
        this.cipher = cipher;
        this.audit = audit;
        this.clock = clock;
        this.grace = grace;
    }

    public IssuedSecret rotate(CallerContext caller, String agentId) {
        if (!caller.scopes().contains(WRITE_SCOPE)) {
            throw new FeedException(FeedException.Code.FORBIDDEN, "Scope " + WRITE_SCOPE + " is required");
        }
        if (endpoints.find(caller.tenantId(), agentId).isEmpty()) {
            throw new FeedException(FeedException.Code.NOT_FOUND, "Unknown agent " + agentId);
        }
        Instant now = clock.instant();
        byte[] random32 = new byte[32];
        random.nextBytes(random32);
        String secret = "whsec_" + Base64.getUrlEncoder().withoutPadding().encodeToString(random32);
        secrets.add(caller.tenantId(), agentId, cipher.encrypt(secret.getBytes(StandardCharsets.UTF_8),
                WebhookDispatcher.aad(caller.tenantId(), agentId)), now);
        Instant previousValidUntil = now.plus(grace);
        secrets.expireOthers(caller.tenantId(), agentId, now, previousValidUntil);
        audit.record(new AuditEvent(now, caller.tenantId(), caller.actorType(),
                caller.subjectId(), "webhook.secret_rotated",
                "agent", agentId, null, null, Map.of("previousValidUntil", previousValidUntil.toString())));
        return new IssuedSecret(agentId, secret, now, previousValidUntil);
    }
}
