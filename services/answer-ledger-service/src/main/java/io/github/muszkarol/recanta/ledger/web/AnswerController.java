package io.github.muszkarol.recanta.ledger.web;

import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.contracts.model.Delivery;
import io.github.muszkarol.recanta.contracts.model.DeliveryChannel;
import io.github.muszkarol.recanta.contracts.model.Recipient;
import io.github.muszkarol.recanta.contracts.model.RecipientType;
import io.github.muszkarol.recanta.ledger.LedgerException;
import io.github.muszkarol.recanta.ledger.answer.AnswerReceipt;
import io.github.muszkarol.recanta.ledger.answer.AnswerReport;
import io.github.muszkarol.recanta.ledger.answer.AnswerService;
import io.github.muszkarol.recanta.ledger.content.AnswerContent;
import io.github.muszkarol.recanta.ledger.content.AnswerContents;
import io.github.muszkarol.recanta.ledger.receipt.ReceiptIssuer;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/knowledge")
class AnswerController {

    private final AnswerService answers;
    private final AnswerContents contents;
    private final ReceiptIssuer receipts;
    private final Clock clock;

    AnswerController(AnswerService answers, AnswerContents contents, ReceiptIssuer receipts, Clock clock) {
        this.answers = answers;
        this.contents = contents;
        this.receipts = receipts;
        this.clock = clock;
    }

    record RecipientBody(@NotBlank String subjectId, @NotNull RecipientType type) {}

    record DeliveryBody(@NotNull DeliveryChannel channel, @NotBlank @Size(max = 2000) String target,
            @NotBlank String recipientId, @Nullable Instant deliveredAt) {}

    record ReportBody(
            @NotEmpty @Size(max = 50) List<@NotBlank String> requestIds,
            @NotNull @Pattern(regexp = "^[0-9a-f]{64}$") String answerHash,
            @Nullable List<@NotBlank String> citedChunkIds,
            @Nullable List<@Valid RecipientBody> recipients,
            @Nullable List<@Valid DeliveryBody> deliveries,
            @Nullable @Size(max = 8000) String question,
            @Nullable @Size(max = 32000) String answer) {}

    @PostMapping("/answers")
    @ResponseStatus(HttpStatus.CREATED)
    AnswerReceipt report(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ReportBody body) {
        AnswerContent content = null;
        if (body.question() != null || body.answer() != null) {
            if (body.answer() == null) {
                throw new LedgerException(LedgerException.Code.INVALID, "answer is required when content is sent");
            }
            content = new AnswerContent(body.question(), body.answer());
        }
        List<Recipient> recipients = body.recipients() == null ? List.of()
                : body.recipients().stream().map(r -> new Recipient(r.subjectId(), r.type())).toList();
        List<Delivery> deliveries = body.deliveries() == null ? List.of()
                : body.deliveries().stream().map(this::delivery).toList();
        return answers.report(CallerContext.from(jwt), new AnswerReport(body.requestIds(), body.answerHash(),
                body.citedChunkIds() == null ? List.of() : body.citedChunkIds(), recipients, deliveries, content));
    }

    /** Stored question and answer text, for answer remediation and the DPO; every read is audited. */
    @GetMapping("/answers/{answerId}/content")
    AnswerContents.Revealed content(@AuthenticationPrincipal Jwt jwt, @PathVariable String answerId,
            @RequestParam(required = false) @Nullable String purpose) {
        return contents.reveal(CallerContext.from(jwt), answerId, purpose);
    }

    @PostMapping("/answers/{answerId}/deliveries")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void addDelivery(@AuthenticationPrincipal Jwt jwt, @PathVariable String answerId,
            @Valid @RequestBody DeliveryBody body) {
        answers.addDelivery(CallerContext.from(jwt), answerId, delivery(body));
    }

    @GetMapping("/receipts/keys")
    Map<String, Object> keys() {
        return receipts.jwks();
    }

    private Delivery delivery(DeliveryBody d) {
        return new Delivery(d.channel(), d.target(), d.recipientId(),
                d.deliveredAt() == null ? clock.instant() : d.deliveredAt());
    }
}
