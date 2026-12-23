package io.github.muszkarol.recanta.recall.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.commons.crypto.ReadLinks;
import io.github.muszkarol.recanta.contracts.events.NotificationRequested;
import io.github.muszkarol.recanta.contracts.events.RemediationApproved;
import io.github.muszkarol.recanta.contracts.model.NotificationKind;
import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.contracts.model.Severity;
import io.github.muszkarol.recanta.recall.application.port.out.AnswerContents;
import io.github.muszkarol.recanta.recall.application.port.out.Corrections;
import io.github.muszkarol.recanta.recall.domain.ExposureLevel;
import io.github.muszkarol.recanta.recall.domain.Notification;
import io.github.muszkarol.recanta.recall.domain.NotificationChannel;
import io.github.muszkarol.recanta.recall.domain.NotificationStatus;
import io.github.muszkarol.recanta.recall.domain.Recall;
import io.github.muszkarol.recanta.recall.domain.RecallException;
import io.github.muszkarol.recanta.recall.domain.RecallScope;
import io.github.muszkarol.recanta.recall.domain.RecallStatus;
import io.github.muszkarol.recanta.recall.support.InMemoryRecall;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionOperations;

class RemediationTest {

    static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");

    final InMemoryRecall fake = new InMemoryRecall();
    final Clock clock = Clock.fixed(T0, ZoneOffset.UTC);
    final List<String> contentReads = new ArrayList<>();
    final AnswerContents contents = (tenant, answerId, purpose) -> {
        contentReads.add(answerId + "|" + purpose);
        return answerId.equals("ans_2") ? Optional.empty()
                : Optional.of(new AnswerContents.Stored(answerId, "How long is the refund period?",
                        "The refund period is 14 days.", "anna", "support-bot", "anna", "support", List.of("chk_1")));
    };
    final CallerContext steward = new CallerContext("acme", "steward-agent", null, "steward-agent", null, null, null,
            Set.of(RemediationInputs.SCOPE));

    RemediationInputs inputs(int maxAnswers) {
        return new RemediationInputs(fake, fake, contents, fake, maxAnswers, clock);
    }

    Recall recall(RecallStatus status) {
        Recall r = Recall.open("rcl_1", "acme", RecallType.OUTDATED, Severity.MEDIUM, "Refund period changed",
                new RecallScope(List.of("ver_1"), List.of(), List.of(), List.of(), null, null), "ver_2", "olga", T0,
                T0).assessed("imp_1", "h", List.of("spc_1"), T0);
        Recall moved = status == RecallStatus.ASSESSED ? r : r.moveTo(status, T0);
        fake.save(moved);
        return moved;
    }

    @Test
    void givesTheCitedAnswersWithTheirStoredContent() {
        recall(RecallStatus.NOTIFYING);
        fake.exposure("USER", "anna", ExposureLevel.CITED, "ans_1", "ans_2");
        fake.exposure("USER", "bob", ExposureLevel.CITED, "ans_1");
        fake.exposure("USER", "carl", ExposureLevel.RETRIEVED, "ans_9");

        RemediationInputs.Inputs result = inputs(10).inputs(steward, "rcl_1");

        assertThat(result.replacementVersionId()).isEqualTo("ver_2");
        assertThat(result.versionIds()).containsExactly("ver_1");
        assertThat(result.spaceIds()).containsExactly("spc_1");
        assertThat(result.answers()).extracting(RemediationInputs.Item::answerId).containsExactly("ans_1", "ans_2");
        assertThat(result.answers().getFirst().content().question()).isEqualTo("How long is the refund period?");
        assertThat(result.answers().get(1).content()).isNull();
        assertThat(result.truncated()).isFalse();
        assertThat(contentReads).containsExactly("ans_1|remediation of recall rcl_1",
                "ans_2|remediation of recall rcl_1");
        assertThat(fake.audit).singleElement().satisfies(e -> {
            assertThat(e.action()).isEqualTo("recall.remediation_inputs_read");
            assertThat(e.attributes()).containsEntry("withContent", "1");
        });
    }

    @Test
    void capsTheAnswersOfOneRun() {
        recall(RecallStatus.MONITORING);
        fake.exposure("USER", "anna", ExposureLevel.CITED, "ans_1", "ans_2", "ans_3");

        RemediationInputs.Inputs result = inputs(2).inputs(steward, "rcl_1");

        assertThat(result.answers()).hasSize(2);
        assertThat(result.truncated()).isTrue();
    }

    @Test
    void refusesUnapprovedRecallsAndOtherCallers() {
        recall(RecallStatus.ASSESSED);

        assertThatThrownBy(() -> inputs(10).inputs(steward, "rcl_1")).isInstanceOf(RecallException.class)
                .hasMessageContaining("not approved");
        CallerContext other = new CallerContext("acme", "bot", null, "bot", null, null, null, Set.of());
        assertThatThrownBy(() -> inputs(10).inputs(other, "rcl_1")).isInstanceOf(RecallException.class)
                .hasMessageContaining(RemediationInputs.SCOPE);
        assertThat(contentReads).isEmpty();
    }

    @Test
    void sendsEachNotifiedPersonOnlyTheirCorrectedAnswersOnce() {
        Recall recall = recall(RecallStatus.MONITORING);
        fake.save(notification("ntf_a", "anna", NotificationStatus.READ, "ans_1", "ans_2"));
        fake.save(notification("ntf_b", "bob", NotificationStatus.QUEUED, "ans_3"));
        fake.save(notification("ntf_c", "carl", NotificationStatus.FAILED, "ans_1"));
        Corrections corrections = (tenant, runId) -> new Corrections.Approved(runId, "rcl_1", List.of(
                new Corrections.Correction("ans_1", "The refund period is 30 days.")));
        var service = new RemediationCorrections(fake, corrections,
                new QueuedNotificationDelivery(fake, (tenant, type, values) -> null, clock), fake,
                TransactionOperations.withoutTransaction(), clock);
        RemediationApproved event = new RemediationApproved("acme", "rmd_1", recall.recallId(), List.of("ans_1"),
                "olga", T0);

        assertThat(service.on(event)).isEqualTo(1);
        assertThat(service.on(event)).isZero();

        assertThat(fake.corrected).containsOnlyKeys("ntf_a").containsEntry("ntf_a", List.of("ans_1"));
        assertThat(fake.events).singleElement().satisfies(p -> {
            NotificationRequested r = (NotificationRequested) p.event().payload();
            assertThat(r.kind()).isEqualTo(NotificationKind.CORRECTION);
            assertThat(r.recipientId()).isEqualTo("anna");
            assertThat(r.values()).containsEntry("corrections", "Answer ans_1:\nThe refund period is 30 days.");
        });
    }

    @Test
    void peopleNotifiedAfterTheApprovalAreCorrectedByTheSweep() {
        Recall recall = recall(RecallStatus.NOTIFYING);
        fake.save(notification("ntf_a", "anna", NotificationStatus.DRAFT, "ans_1"));
        fake.save(notification("ntf_b", "bob", NotificationStatus.DRAFT, "ans_3"));
        Corrections corrections = (tenant, runId) -> new Corrections.Approved(runId, "rcl_1", List.of(
                new Corrections.Correction("ans_1", "The refund period is 30 days.")));
        var service = new RemediationCorrections(fake, corrections,
                new QueuedNotificationDelivery(fake, (tenant, type, values) -> null, clock), fake,
                TransactionOperations.withoutTransaction(), clock);

        assertThat(service.on(new RemediationApproved("acme", "rmd_1", recall.recallId(), List.of("ans_1"),
                "olga", T0))).isZero();
        assertThat(service.sweep(10)).isZero();

        fake.save(notification("ntf_a", "anna", NotificationStatus.SENT, "ans_1"));
        fake.save(notification("ntf_b", "bob", NotificationStatus.SENT, "ans_3"));

        assertThat(service.sweep(10)).isEqualTo(1);
        assertThat(service.sweep(10)).isZero();
        assertThat(fake.corrected).containsOnlyKeys("ntf_a");
    }

    @Test
    void directCorrectionsAppendTheAnswersToTheTemplate() {
        Recall recall = recall(RecallStatus.MONITORING);
        var templates = new NotificationTemplates(type -> "Subject: Recall {{recallId}}\nRead: {{readLink}}");
        var delivery = new DirectNotificationDelivery(templates, new ReadLinks("s".repeat(40), "https://r.test"),
                fake);

        delivery.correct(recall, notification("ntf_a", "anna", NotificationStatus.SENT, "ans_1"),
                "Answer ans_1:\nFixed.");

        assertThat(fake.mailsTo("anna@acme.test")).singleElement().satisfies(m -> {
            assertThat(m.subject()).isEqualTo("Correction: Recall rcl_1");
            assertThat(m.body()).endsWith("Corrected answers:\nAnswer ans_1:\nFixed.");
        });
    }

    static Notification notification(String id, String recipient, NotificationStatus status, String... answers) {
        return new Notification(id, "acme", "rcl_1", recipient, "USER", ExposureLevel.CITED, List.of(answers),
                NotificationChannel.EMAIL, recipient + "@acme.test", status, T0, null, null);
    }
}
