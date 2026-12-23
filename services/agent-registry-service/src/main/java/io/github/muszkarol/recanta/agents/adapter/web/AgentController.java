package io.github.muszkarol.recanta.agents.adapter.web;

import io.github.muszkarol.recanta.agents.application.AgentService;
import io.github.muszkarol.recanta.agents.domain.Agent;
import io.github.muszkarol.recanta.agents.domain.AgentStatus;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/agents")
class AgentController {

    record AgentView(String agentId, String name, String ownerId, List<String> purposes, AgentStatus status,
            @Nullable String webhookUrl, long version, Instant createdAt, Instant updatedAt) {

        static AgentView of(Agent a) {
            return new AgentView(a.agentId(), a.name(), a.ownerId(), a.purposes(), a.status(),
                    a.webhookUrl() == null ? null : a.webhookUrl().toString(), a.version(), a.createdAt(),
                    a.updatedAt());
        }
    }

    record StatusChange(String reason) {}

    private final AgentService agents;

    AgentController(AgentService agents) {
        this.agents = agents;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    AgentView register(@AuthenticationPrincipal Jwt jwt, @RequestBody AgentService.Registration registration) {
        return AgentView.of(agents.register(CallerContext.from(jwt), registration));
    }

    @GetMapping
    List<AgentView> list(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) AgentStatus status,
            @RequestParam(required = false) String ownerId) {
        return agents.list(CallerContext.from(jwt), status, ownerId).stream().map(AgentView::of).toList();
    }

    /** The calling agent's own registration, so an SDK can check its webhook setup. */
    @GetMapping("/me")
    AgentView me(@AuthenticationPrincipal Jwt jwt) {
        CallerContext caller = CallerContext.from(jwt);
        return AgentView.of(agents.get(caller, caller.agentId()));
    }

    @GetMapping("/{agentId}")
    AgentView get(@AuthenticationPrincipal Jwt jwt, @PathVariable String agentId) {
        return AgentView.of(agents.get(CallerContext.from(jwt), agentId));
    }

    @PutMapping("/{agentId}")
    AgentView update(@AuthenticationPrincipal Jwt jwt, @PathVariable String agentId,
            @RequestBody AgentService.Changes changes) {
        return AgentView.of(agents.update(CallerContext.from(jwt), agentId, changes));
    }

    @PostMapping("/{agentId}/suspend")
    AgentView suspend(@AuthenticationPrincipal Jwt jwt, @PathVariable String agentId, @RequestBody StatusChange c) {
        return AgentView.of(agents.changeStatus(CallerContext.from(jwt), agentId, AgentStatus.SUSPENDED, c.reason()));
    }

    @PostMapping("/{agentId}/activate")
    AgentView activate(@AuthenticationPrincipal Jwt jwt, @PathVariable String agentId, @RequestBody StatusChange c) {
        return AgentView.of(agents.changeStatus(CallerContext.from(jwt), agentId, AgentStatus.ACTIVE, c.reason()));
    }

    @PostMapping("/{agentId}/retire")
    AgentView retire(@AuthenticationPrincipal Jwt jwt, @PathVariable String agentId, @RequestBody StatusChange c) {
        return AgentView.of(agents.changeStatus(CallerContext.from(jwt), agentId, AgentStatus.RETIRED, c.reason()));
    }
}
