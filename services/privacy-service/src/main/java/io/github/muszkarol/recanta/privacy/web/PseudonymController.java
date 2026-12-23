package io.github.muszkarol.recanta.privacy.web;

import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.privacy.detection.EntityType;
import io.github.muszkarol.recanta.privacy.pseudonym.ReidentificationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/pseudonyms")
class PseudonymController {

    private final ReidentificationService service;

    PseudonymController(ReidentificationService service) {
        this.service = service;
    }

    record LookupRequest(@NotNull EntityType type, @NotBlank @Size(max = 500) String value) {}

    record ReidentifyRequest(@NotBlank @Size(max = 200) String token,
            @NotBlank @Size(max = 2000) String justification) {}

    @PostMapping("/lookup")
    ReidentificationService.Lookup lookup(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody LookupRequest r) {
        return service.lookup(CallerContext.from(jwt), r.type(), r.value());
    }

    @PostMapping("/reidentify")
    ResponseEntity<Map<String, String>> reidentify(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody ReidentifyRequest r) {
        return service.reidentify(CallerContext.from(jwt), r.token(), r.justification())
                .map(v -> ResponseEntity.ok(Map.of("token", r.token(), "value", v)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @ExceptionHandler(SecurityException.class)
    ProblemDetail forbidden(SecurityException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, e.getMessage());
    }
}
