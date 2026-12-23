package io.github.muszkarol.recanta.catalog.adapter.in.web;

import io.github.muszkarol.recanta.catalog.application.CatalogService;
import io.github.muszkarol.recanta.catalog.application.port.in.CreateSpaceCommand;
import io.github.muszkarol.recanta.catalog.domain.Document;
import io.github.muszkarol.recanta.catalog.domain.KnowledgeSpace;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.commons.context.Classification;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/spaces")
class SpaceController {

    private final CatalogService catalog;

    SpaceController(CatalogService catalog) {
        this.catalog = catalog;
    }

    record CreateSpaceRequest(
            @NotBlank @Size(max = 200) String name,
            @NotNull Classification defaultClassification,
            @Nullable @Size(max = 64) String anonymizationProfile,
            @Nullable @Pattern(regexp = "recursive-[1-9][0-9]{2,4}") String chunkingStrategy,
            @Nullable @Size(max = 64) String embeddingModel,
            @Min(1) @Max(36500) int retentionDays,
            boolean reviewRequired,
            @Nullable Classification autoApproveMax) {}

    record RoleRequest(@NotBlank String userId, @NotBlank String role) {}

    record FreezeRequest(@NotBlank String reason) {}

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    KnowledgeSpace create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateSpaceRequest r) {
        var cmd = new CreateSpaceCommand(r.name(), r.defaultClassification(), r.anonymizationProfile(),
                r.chunkingStrategy(), r.embeddingModel(), r.retentionDays(), r.reviewRequired(),
                r.autoApproveMax() == null ? Classification.PUBLIC : r.autoApproveMax());
        return catalog.createSpace(CallerContext.from(jwt), cmd);
    }

    @GetMapping
    List<KnowledgeSpace> list(@AuthenticationPrincipal Jwt jwt) {
        return catalog.visibleSpaces(CallerContext.from(jwt));
    }

    @GetMapping("/{spaceId}")
    KnowledgeSpace get(@AuthenticationPrincipal Jwt jwt, @PathVariable String spaceId) {
        return catalog.space(CallerContext.from(jwt), spaceId);
    }

    @GetMapping("/{spaceId}/documents")
    List<Document> documents(@AuthenticationPrincipal Jwt jwt, @PathVariable String spaceId,
            @RequestParam(defaultValue = "50") @Min(1) @Max(500) int limit,
            @RequestParam(defaultValue = "0") @Min(0) int offset) {
        return catalog.documents(CallerContext.from(jwt), spaceId, limit, offset);
    }

    @PostMapping("/{spaceId}/members")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void assignRole(@AuthenticationPrincipal Jwt jwt, @PathVariable String spaceId,
            @Valid @RequestBody RoleRequest r) {
        catalog.assignRole(CallerContext.from(jwt), spaceId, r.userId(), r.role());
    }

    @DeleteMapping("/{spaceId}/members/{userId}/{role}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void removeRole(@AuthenticationPrincipal Jwt jwt, @PathVariable String spaceId, @PathVariable String userId,
            @PathVariable String role) {
        catalog.removeRole(CallerContext.from(jwt), spaceId, userId, role);
    }

    @PostMapping("/{spaceId}/freeze")
    KnowledgeSpace freeze(@AuthenticationPrincipal Jwt jwt, @PathVariable String spaceId,
            @Valid @RequestBody FreezeRequest r) {
        return catalog.setFrozen(CallerContext.from(jwt), spaceId, true, r.reason());
    }

    @PostMapping("/{spaceId}/unfreeze")
    KnowledgeSpace unfreeze(@AuthenticationPrincipal Jwt jwt, @PathVariable String spaceId,
            @Valid @RequestBody FreezeRequest r) {
        return catalog.setFrozen(CallerContext.from(jwt), spaceId, false, r.reason());
    }
}
