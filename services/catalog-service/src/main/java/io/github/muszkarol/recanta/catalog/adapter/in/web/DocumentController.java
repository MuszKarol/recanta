package io.github.muszkarol.recanta.catalog.adapter.in.web;

import io.github.muszkarol.recanta.catalog.application.CatalogService;
import io.github.muszkarol.recanta.catalog.application.port.in.DocumentDetails;
import io.github.muszkarol.recanta.catalog.domain.DocumentVersion;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
class DocumentController {

    private final CatalogService catalog;

    DocumentController(CatalogService catalog) {
        this.catalog = catalog;
    }

    record WithdrawRequest(@NotBlank String reason) {}

    @GetMapping("/documents/{documentId}")
    DocumentDetails get(@AuthenticationPrincipal Jwt jwt, @PathVariable String documentId) {
        return catalog.document(CallerContext.from(jwt), documentId);
    }

    @PostMapping("/versions/{versionId}/withdraw")
    DocumentVersion withdraw(@AuthenticationPrincipal Jwt jwt, @PathVariable String versionId,
            @Valid @RequestBody WithdrawRequest r) {
        return catalog.withdraw(CallerContext.from(jwt), versionId, r.reason());
    }
}
