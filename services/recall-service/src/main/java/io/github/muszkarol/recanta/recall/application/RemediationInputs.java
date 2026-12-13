package io.github.muszkarol.recanta.recall.application;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.recall.application.port.out.AnswerContents;
import io.github.muszkarol.recanta.recall.application.port.out.ImpactClient;
import io.github.muszkarol.recanta.recall.application.port.out.RecallRepository;
import io.github.muszkarol.recanta.recall.domain.ExposureLevel;
import io.github.muszkarol.recanta.recall.domain.Recall;
import io.github.muszkarol.recanta.recall.domain.RecallException.Code;
import io.github.muszkarol.recanta.recall.domain.RecallException;
import io.github.muszkarol.recanta.recall.domain.RecallStatus;
import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * What answer remediation needs for an approved recall: the answers that cited the recalled knowledge, with their
 * question and old text where the tenant stores content. Only this service may read stored questions, so
 * steward-agent asks here; every answer read is audited by the ledger and the batch here.
 */
public class RemediationInputs {

    public static final String SCOPE = "recall:remediate";

    private static final int PAGE = 200;
    private static final Set<RecallStatus> REMEDIABLE = Set.of(RecallStatus.APPROVED, RecallStatus.CONTAINED,
            RecallStatus.NOTIFYING, RecallStatus.MONITORING, RecallStatus.CLOSED);

    /** @param content null when the tenant stores no content for the answer or its retention passed */
    public record Item(String answerId, AnswerContents.@Nullable Stored content) {}

    public record Inputs(String recallId, RecallType type, List<String> spaceIds, List<String> versionIds,
            String replacementVersionId, List<Item> answers, boolean truncated) {}

    private final RecallRepository recalls;
    private final ImpactClient impact;
    private final AnswerContents contents;
    private final AuditClient audit;
    private final int maxAnswers;
    private final Clock clock;

    public RemediationInputs(RecallRepository recalls, ImpactClient impact, AnswerContents contents,
            AuditClient audit, int maxAnswers, Clock clock) {
        this.recalls = recalls;
        this.impact = impact;
        this.contents = contents;
        this.audit = audit;
        this.maxAnswers = maxAnswers;
        this.clock = clock;
    }

    public Inputs inputs(CallerContext caller, String recallId) {
        if (!caller.hasScope(SCOPE)) {
            throw new RecallException(Code.FORBIDDEN, "Token lacks scope " + SCOPE);
        }
        Recall recall = recalls.find(caller.tenantId(), recallId)
                .orElseThrow(() -> new RecallException(Code.NOT_FOUND, "Recall " + recallId + " not found"));
        if (!REMEDIABLE.contains(recall.status()) || recall.impactId() == null) {
            throw new RecallException(Code.CONFLICT, "Recall " + recallId + " is not approved");
        }
        if (recall.replacementVersionId() == null) {
            throw new RecallException(Code.CONFLICT, "Recall " + recallId + " names no replacement version");
        }
        Set<String> answerIds = new LinkedHashSet<>();
        boolean truncated = false;
        for (int page = 0; ; page++) {
            ImpactClient.ExposurePage exposures = impact.exposures(caller.tenantId(), recall.impactId(),
                    ExposureLevel.CITED, null, page, PAGE);
            for (ImpactClient.Exposure e : exposures.items()) {
                for (String answerId : e.answerIds()) {
                    if (answerIds.size() == maxAnswers && !answerIds.contains(answerId)) {
                        truncated = true;
                    } else {
                        answerIds.add(answerId);
                    }
                }
            }
            if (truncated || (long) (page + 1) * PAGE >= exposures.total() || exposures.items().isEmpty()) {
                break;
            }
        }
        String purpose = "remediation of recall " + recallId;
        List<Item> items = new ArrayList<>();
        int stored = 0;
        for (String answerId : answerIds) {
            Optional<AnswerContents.Stored> content = contents.content(caller.tenantId(), answerId, purpose);
            stored += content.isPresent() ? 1 : 0;
            items.add(new Item(answerId, content.orElse(null)));
        }
        audit.record(new AuditEvent(clock.instant(), caller.tenantId(), "SYSTEM", caller.agentId(),
                "recall.remediation_inputs_read", "recall", recallId, "OK", null, Map.of(
                        "answers", Integer.toString(items.size()), "withContent", Integer.toString(stored),
                        "truncated", Boolean.toString(truncated))));
        return new Inputs(recallId, recall.type(), recall.spaceIds(), recall.scope().versionIds(),
                recall.replacementVersionId(), items, truncated);
    }
}
