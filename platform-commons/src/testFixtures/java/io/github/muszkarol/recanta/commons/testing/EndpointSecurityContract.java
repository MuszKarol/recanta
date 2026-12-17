package io.github.muszkarol.recanta.commons.testing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * Walks every endpoint a service maps and checks that none answers without a valid identity. A subclass is a
 * {@code @WebMvcTest} of the whole service with the shared security chain, its controllers' collaborators and a
 * {@link JwtDecoder} mocked.
 */
@Tag("extended")
@Tag("security")
public abstract class EndpointSecurityContract {

    private static final Pattern VARIABLE = Pattern.compile("\\{[^}]+}");
    private static final Set<Integer> REFUSED = Set.of(400, 401, 403, 415);

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected ApplicationContext context;

    /** The mocked decoder of the subclass's context. */
    protected abstract JwtDecoder decoder();

    /** How many endpoints the service maps; a new endpoint fails this until it is counted here. */
    protected abstract int expectedEndpoints();

    /** Path patterns reachable without a token, such as signed read links. */
    protected Set<String> publicPatterns() {
        return Set.of();
    }

    /** Path patterns that need a valid token but no tenant, such as a public key every tenant shares. */
    protected Set<String> tenantIndependentPatterns() {
        return Set.of();
    }

    public record Endpoint(HttpMethod method, String pattern) {

        String samplePath() {
            return VARIABLE.matcher(pattern).replaceAll("x_1");
        }

        @Override
        public String toString() {
            return method + " " + pattern;
        }
    }

    @BeforeEach
    void refuseEveryRawToken() {
        given(decoder().decode(anyString())).willThrow(new BadJwtException("signature invalid"));
    }

    protected List<Endpoint> endpoints() {
        RequestMappingHandlerMapping mapping = context.getBean("requestMappingHandlerMapping",
                RequestMappingHandlerMapping.class);
        return mapping.getHandlerMethods().entrySet().stream()
                .filter(e -> !isFrameworkHandler(e.getValue()))
                .flatMap(e -> endpoints(e.getKey()))
                .distinct()
                .sorted(Comparator.comparing(Endpoint::pattern).thenComparing(e -> e.method().name()))
                .toList();
    }

    private static boolean isFrameworkHandler(HandlerMethod handler) {
        return handler.getBeanType().getName().startsWith("org.springframework");
    }

    private static Stream<Endpoint> endpoints(RequestMappingInfo info) {
        Set<String> patterns = info.getPatternValues();
        var methods = info.getMethodsCondition().getMethods();
        Stream<HttpMethod> verbs = methods.isEmpty() ? Stream.of(HttpMethod.GET)
                : methods.stream().map(m -> HttpMethod.valueOf(m.name()));
        List<HttpMethod> verbList = verbs.toList();
        return patterns.stream().flatMap(p -> verbList.stream().map(m -> new Endpoint(m, p)));
    }

    private Stream<Endpoint> protectedEndpoints() {
        return endpoints().stream().filter(e -> !publicPatterns().contains(e.pattern()));
    }

    private MockHttpServletRequestBuilder call(Endpoint endpoint) {
        MockHttpServletRequestBuilder builder = request(endpoint.method(), endpoint.samplePath());
        if (endpoint.method() == HttpMethod.POST || endpoint.method() == HttpMethod.PUT
                || endpoint.method() == HttpMethod.PATCH) {
            builder.contentType(MediaType.APPLICATION_JSON).content("{}");
        }
        return builder;
    }

    @Test
    void theInventoryMatchesTheMappedEndpoints() {
        assertThat(endpoints()).as("endpoints of this service").hasSize(expectedEndpoints());
    }

    @TestFactory
    Stream<DynamicTest> anonymousRequestsAreRefused() {
        return protectedEndpoints().map(e -> DynamicTest.dynamicTest(e.toString(), () ->
                assertThat(mvc.perform(call(e)).andReturn().getResponse().getStatus()).as(e.toString())
                        .isEqualTo(401)));
    }

    @TestFactory
    Stream<DynamicTest> invalidBearerTokensAreRefused() {
        return protectedEndpoints().map(e -> DynamicTest.dynamicTest(e.toString(), () ->
                assertThat(mvc.perform(call(e).header(HttpHeaders.AUTHORIZATION, "Bearer forged.token.value"))
                        .andReturn().getResponse().getStatus()).as(e.toString()).isEqualTo(401)));
    }

    @TestFactory
    Stream<DynamicTest> tokensWithoutATenantNeverReachTheApplication() {
        return protectedEndpoints().filter(e -> !tenantIndependentPatterns().contains(e.pattern()))
                .map(e -> DynamicTest.dynamicTest(e.toString(), () -> {
            int status = mvc.perform(call(e).with(jwt().jwt(j -> j.subject("user-1").claim("scope",
                            "openid")))).andReturn().getResponse().getStatus();
            assertThat(status).as(e + " answered " + status).isIn(REFUSED);
        }));
    }

    @TestFactory
    Stream<DynamicTest> publicEndpointsNeedNoToken() {
        return endpoints().stream().filter(e -> publicPatterns().contains(e.pattern()))
                .map(e -> DynamicTest.dynamicTest(e.toString(), () ->
                        assertThat(mvc.perform(call(e)).andReturn().getResponse().getStatus()).as(e.toString())
                                .isNotEqualTo(401)));
    }
}
