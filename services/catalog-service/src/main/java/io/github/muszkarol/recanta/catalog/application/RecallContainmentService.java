package io.github.muszkarol.recanta.catalog.application;

import io.github.muszkarol.recanta.catalog.application.port.out.DocumentRepository;
import io.github.muszkarol.recanta.catalog.application.port.out.SpaceRepository;
import io.github.muszkarol.recanta.catalog.domain.Document;
import io.github.muszkarol.recanta.catalog.domain.DocumentVersion;
import io.github.muszkarol.recanta.catalog.domain.VersionStatus;
import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.contracts.events.KnowledgeRecalled;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import org.springframework.transaction.annotation.Transactional;

/** Marks recalled versions RECALLED and, for LEAK recalls, freezes the affected spaces. */
@Transactional
public class RecallContainmentService {

    private final DocumentRepository documents;
    private final SpaceRepository spaces;
    private final AuditClient audit;
    private final Clock clock;

    public RecallContainmentService(DocumentRepository documents, SpaceRepository spaces, AuditClient audit,
            Clock clock) {
        this.documents = documents;
        this.spaces = spaces;
        this.audit = audit;
        this.clock = clock;
    }

    public int apply(KnowledgeRecalled e) {
        Instant now = clock.instant();
        int changed = 0;
        for (DocumentVersion version : documents.findVersions(e.tenantId(), e.versionIds())) {
            if (version.status() == VersionStatus.RECALLED || !version.status().canMoveTo(VersionStatus.RECALLED)) {
                continue;
            }
            documents.saveVersion(version.recall(e.recallId(), e.replacementVersionId(), now));
            changed++;
            Document doc = documents.findDocument(e.tenantId(), version.documentId()).orElseThrow();
            if (version.id().equals(doc.activeVersionId())) {
                String replacement = e.replacementVersionId();
                boolean replacementLive = replacement != null && documents.findVersion(e.tenantId(), replacement)
                        .map(v -> v.status() == VersionStatus.PUBLISHED).orElse(false);
                documents.save(doc.withActiveVersion(replacementLive ? replacement : null));
            }
        }
        if (e.freezeSpaces()) {
            for (String spaceId : e.spaceIds()) {
                spaces.findSpace(e.tenantId(), spaceId).ifPresent(s -> spaces.save(s.withFrozen(true)));
            }
        }
        audit.record(new AuditEvent(now, e.tenantId(), "SYSTEM", "recall-service", "versions.recalled", "recall",
                e.recallId(), "CONTAINED", null, Map.of("versions", String.valueOf(changed))));
        return changed;
    }
}
