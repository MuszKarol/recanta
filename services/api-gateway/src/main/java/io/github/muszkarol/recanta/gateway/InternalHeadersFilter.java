package io.github.muszkarol.recanta.gateway;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Drops headers that only internal callers may set. mcp-server sets the channel and tool when it calls services
 * directly; a client coming through the edge must not be able to claim them.
 */
class InternalHeadersFilter extends OncePerRequestFilter {

    private final Set<String> blocked;

    InternalHeadersFilter(List<String> blocked) {
        this.blocked = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        this.blocked.addAll(blocked);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        chain.doFilter(new HttpServletRequestWrapper(request) {

            @Override
            public @Nullable String getHeader(String name) {
                return blocked.contains(name) ? null : super.getHeader(name);
            }

            @Override
            public Enumeration<String> getHeaders(String name) {
                return blocked.contains(name) ? Collections.emptyEnumeration() : super.getHeaders(name);
            }

            @Override
            public Enumeration<String> getHeaderNames() {
                return Collections.enumeration(Collections.list(super.getHeaderNames()).stream()
                        .filter(h -> !blocked.contains(h)).toList());
            }
        }, response);
    }
}
