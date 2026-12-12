package io.github.muszkarol.recanta.ingestion.web;

import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.ingestion.connector.ConnectorException;
import io.github.muszkarol.recanta.ingestion.connector.ConnectorService.ConnectionView;
import io.github.muszkarol.recanta.ingestion.connector.ConnectorService.NewSource;
import io.github.muszkarol.recanta.ingestion.connector.ConnectorService.SourceChange;
import io.github.muszkarol.recanta.ingestion.connector.ConnectorService;
import io.github.muszkarol.recanta.ingestion.connector.Source;
import io.github.muszkarol.recanta.ingestion.connector.SyncRun;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
class ConnectorController {

    private final ConnectorService connectors;

    ConnectorController(ConnectorService connectors) {
        this.connectors = connectors;
    }

    @GetMapping("/connectors/connections")
    List<ConnectionView> connections(@AuthenticationPrincipal Jwt jwt) {
        return connectors.connections(CallerContext.from(jwt));
    }

    @PostMapping("/spaces/{spaceId}/connectors")
    @ResponseStatus(HttpStatus.CREATED)
    Source create(@AuthenticationPrincipal Jwt jwt, @PathVariable String spaceId, @RequestBody NewSource request) {
        return connectors.create(CallerContext.from(jwt), spaceId, request);
    }

    @GetMapping("/connectors")
    List<Source> list(@AuthenticationPrincipal Jwt jwt) {
        return connectors.list(CallerContext.from(jwt));
    }

    @GetMapping("/connectors/{id}")
    Source get(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
        return connectors.get(CallerContext.from(jwt), id);
    }

    @PatchMapping("/connectors/{id}")
    Source change(@AuthenticationPrincipal Jwt jwt, @PathVariable String id, @RequestBody SourceChange change) {
        return connectors.change(CallerContext.from(jwt), id, change);
    }

    @PostMapping("/connectors/{id}/sync")
    @ResponseStatus(HttpStatus.ACCEPTED)
    Source syncNow(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
        return connectors.syncNow(CallerContext.from(jwt), id);
    }

    @GetMapping("/connectors/{id}/runs")
    List<SyncRun> runs(@AuthenticationPrincipal Jwt jwt, @PathVariable String id,
            @RequestParam(defaultValue = "20") int limit) {
        return connectors.runs(CallerContext.from(jwt), id, limit);
    }

    @ExceptionHandler(ConnectorException.class)
    ProblemDetail handle(ConnectorException e) {
        HttpStatus status = switch (e.reason()) {
            case INVALID -> HttpStatus.BAD_REQUEST;
            case FORBIDDEN -> HttpStatus.FORBIDDEN;
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case REMOTE -> HttpStatus.BAD_GATEWAY;
        };
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, e.getMessage());
        problem.setProperty("code", e.reason().name());
        return problem;
    }
}
