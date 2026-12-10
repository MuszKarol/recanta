package io.github.muszkarol.recanta.recall.adapter.in.web;

import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.recall.application.RevocationFeed;
import io.github.muszkarol.recanta.recall.domain.Revocation;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Agent revocation list: agents poll it and acknowledge what they removed from memory and caches. */
@RestController
@RequestMapping("/api/knowledge/revocations")
class RevocationController {

    record AckRequest(int removedCount) {}

    private final RevocationFeed feed;

    RevocationController(RevocationFeed feed) {
        this.feed = feed;
    }

    @GetMapping
    RevocationFeed.Page since(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) @Nullable String since) {
        return feed.since(CallerContext.from(jwt), since);
    }

    @PostMapping("/{revocationId}/ack")
    Revocation ack(@AuthenticationPrincipal Jwt jwt, @PathVariable String revocationId,
            @RequestBody AckRequest request) {
        return feed.ack(CallerContext.from(jwt), revocationId, request.removedCount());
    }
}
