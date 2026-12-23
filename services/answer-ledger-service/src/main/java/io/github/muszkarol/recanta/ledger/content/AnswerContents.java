package io.github.muszkarol.recanta.ledger.content;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.commons.crypto.ContentCipher;
import io.github.muszkarol.recanta.ledger.LedgerException.Code;
import io.github.muszkarol.recanta.ledger.LedgerException;
import io.github.muszkarol.recanta.ledger.answer.Answer;
import io.github.muszkarol.recanta.ledger.answer.AnswerStore;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Question and answer text of tenants that enabled content storage. Text is encrypted with a key of the tenant
 * and kept for a limited time. Only recall-service (for remediation) and the DPO may read it, always with a
 * purpose, and every read is audited.
 */
public class AnswerContents {

    /** Held by the DPO through the console. */
    public static final String DPO_SCOPE = "answers:content";
    /** Held by recall-service, which reads questions for answer remediation. */
    public static final String REMEDIATION_SCOPE = "answers:remediate";

    private static final int MAX_PURPOSE = 200;

    /**
     * @param tenants          tenants that store content; empty means nobody does
     * @param retention        how long content stays readable
     */
    public record Settings(Set<String> tenants, Duration retention, int maxQuestionChars, int maxAnswerChars) {

        public Settings {
            tenants = Set.copyOf(tenants);
        }
    }

    /**
     * The content with what remediation needs to ask again as the same caller.
     *
     * @param userId the user the agent acted for; null when the agent acted on its own
     */
    public record Revealed(String answerId, @Nullable String question, String answer, String subjectId,
            String agentId, @Nullable String userId, @Nullable String purpose, List<String> citedChunkIds,
            Instant storedAt, Instant expiresAt) {}

    private final ContentStore store;
    private final AnswerStore answers;
    private final ContentCipher cipher;
    private final AuditClient audit;
    private final Settings settings;
    private final Clock clock;

    public AnswerContents(ContentStore store, AnswerStore answers, ContentCipher cipher, AuditClient audit,
            Settings settings, Clock clock) {
        this.store = store;
        this.answers = answers;
        this.cipher = cipher;
        this.audit = audit;
        this.settings = settings;
        this.clock = clock;
    }

    public boolean enabledFor(String tenantId) {
        return settings.tenants().contains(tenantId);
    }

    /** Refuses content the tenant does not store, oversized text and an answer that does not match its hash. */
    public void check(String tenantId, String answerHash, AnswerContent content) {
        if (!enabledFor(tenantId)) {
            throw new LedgerException(Code.INVALID, "Answer content storage is not enabled; send answerHash only");
        }
        if (content.answer().isBlank()) {
            throw new LedgerException(Code.INVALID, "answer is required when content is sent");
        }
        if (content.answer().length() > settings.maxAnswerChars()
                || content.question() != null && content.question().length() > settings.maxQuestionChars()) {
            throw new LedgerException(Code.INVALID, "Question or answer is too long");
        }
        if (!sha256(content.answer()).equals(answerHash)) {
            throw new LedgerException(Code.INVALID, "answerHash is not the SHA-256 of the answer text");
        }
    }

    public SealedContent seal(String tenantId, String answerId, AnswerContent content, @Nullable String purpose,
            @Nullable String onBehalfOf, Instant now) {
        String question = content.question() == null || content.question().isBlank() ? null
                : cipher.encrypt(tenantId, content.question());
        return new SealedContent(answerId, tenantId, question, cipher.encrypt(tenantId, content.answer()), purpose,
                onBehalfOf, now, now.plus(settings.retention()));
    }

    public void store(SealedContent sealed) {
        store.insert(sealed);
    }

    public boolean stored(String tenantId, String answerId) {
        return store.find(tenantId, answerId, clock.instant()).isPresent();
    }

    public Revealed reveal(CallerContext caller, String answerId, @Nullable String purpose) {
        boolean dpo = caller.hasScope(DPO_SCOPE);
        if (!dpo && !caller.hasScope(REMEDIATION_SCOPE)) {
            throw new LedgerException(Code.FORBIDDEN, "Token lacks scope " + DPO_SCOPE);
        }
        if (purpose == null || purpose.isBlank() || purpose.length() > MAX_PURPOSE) {
            throw new LedgerException(Code.INVALID, "A purpose of at most " + MAX_PURPOSE + " characters is required");
        }
        Instant now = clock.instant();
        SealedContent sealed = store.find(caller.tenantId(), answerId, now).orElse(null);
        Answer answer = sealed == null ? null : answers.find(caller.tenantId(), answerId).orElse(null);
        record(caller, answerId, purpose, answer == null ? "NOT_FOUND" : "ALLOW", dpo);
        if (sealed == null || answer == null) {
            throw new LedgerException(Code.NOT_FOUND, "No stored content for answer " + answerId);
        }
        String question = sealed.questionCiphertext() == null ? null
                : cipher.decrypt(caller.tenantId(), sealed.questionCiphertext());
        return new Revealed(answerId, question, cipher.decrypt(caller.tenantId(), sealed.answerCiphertext()),
                answer.subjectId(), answer.agentId(), sealed.onBehalfOf(), sealed.purpose(), answer.citedChunkIds(),
                sealed.storedAt(),
                sealed.expiresAt());
    }

    public int purgeExpired() {
        return store.purgeExpired(clock.instant());
    }

    private void record(CallerContext caller, String answerId, String purpose, String decision, boolean dpo) {
        audit.record(new AuditEvent(clock.instant(), caller.tenantId(), dpo ? "USER" : "SYSTEM",
                caller.subjectId(), "answer.content.read", "answer", answerId, decision, null,
                Map.of("purpose", purpose, "client", caller.clientId() == null ? "" : caller.clientId())));
    }

    static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
