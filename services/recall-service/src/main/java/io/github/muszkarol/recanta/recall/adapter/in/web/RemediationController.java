package io.github.muszkarol.recanta.recall.adapter.in.web;

import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.recall.application.RemediationInputs;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** For steward-agent-service, which drafts corrected answers after a recall is approved. */
@RestController
@ConditionalOnExpression("'${recanta.recall.remediation.ledger-url:}' != ''")
class RemediationController {

    private final RemediationInputs inputs;

    RemediationController(RemediationInputs inputs) {
        this.inputs = inputs;
    }

    @GetMapping("/internal/recalls/{recallId}/remediation-inputs")
    RemediationInputs.Inputs inputs(@AuthenticationPrincipal Jwt jwt, @PathVariable String recallId) {
        return inputs.inputs(CallerContext.from(jwt), recallId);
    }
}
