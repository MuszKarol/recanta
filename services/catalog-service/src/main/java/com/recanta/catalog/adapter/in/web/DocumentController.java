package com.recanta.catalog.adapter.in.web;

import com.recanta.catalog.application.CatalogService;
import com.recanta.catalog.application.port.in.DocumentDetails;
import com.recanta.catalog.domain.DocumentVersion;
import com.recanta.commons.context.CallerContext;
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
