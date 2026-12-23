package com.recanta.trace.web;

import com.recanta.commons.context.CallerContext;
import com.recanta.trace.chain.ChainAudit;
import com.recanta.trace.chain.ChainVerifier;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/trace")
class TraceController {

    private final ChainAudit chain;

    TraceController(ChainAudit chain) {
        this.chain = chain;
    }

    @GetMapping("/verify")
    ChainVerifier.Result verify(@AuthenticationPrincipal Jwt jwt) {
        return chain.verify(CallerContext.from(jwt));
    }
}
