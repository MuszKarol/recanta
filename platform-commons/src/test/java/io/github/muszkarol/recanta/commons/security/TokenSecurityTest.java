package io.github.muszkarol.recanta.commons.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.nimbusds.jwt.SignedJWT;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.commons.testing.TokenIssuer;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** The shared resource server chain against real RS256 tokens from a local JWKS endpoint. */
@Tag("extended")
@Tag("security")
@SpringBootTest(classes = TokenSecurityTest.App.class, properties = {
        "spring.security.oauth2.resourceserver.jwt.issuer-uri=" + TokenIssuer.ISSUER,
        "recanta.security.audiences=" + TokenIssuer.AUDIENCE,
        "recanta.security.public-paths=/public/**",
        "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration,"
                + "org.springframework.boot.kafka.autoconfigure.KafkaAutoConfiguration"})
@AutoConfigureMockMvc
class TokenSecurityTest {

    static final TokenIssuer ISSUER = new TokenIssuer();

    @Autowired
    MockMvc mvc;

    @DynamicPropertySource
    static void jwks(DynamicPropertyRegistry registry) {
        registry.add("spring.security.oauth2.resourceserver.jwt.jwk-set-uri", ISSUER::jwkSetUri);
    }

    @AfterAll
    static void stop() {
        ISSUER.close();
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @Import(Endpoints.class)
    static class App {}

    @RestController
    static class Endpoints {

        @GetMapping("/api/whoami")
        Map<String, Object> whoami(@AuthenticationPrincipal Jwt jwt) {
            CallerContext caller = CallerContext.from(jwt);
            return Map.of("tenant", caller.tenantId(), "subject", caller.subjectId(), "agent", caller.agentId(),
                    "scopes", new TreeSet<>(caller.scopes()));
        }

        @GetMapping("/public/ping")
        String ping() {
            return "pong";
        }

        @GetMapping("/api/boom")
        String boom() {
            throw new IllegalStateException("jdbc:postgresql://db:5432/recanta?password=hunter2");
        }

        @PostMapping("/api/echo")
        String echo(@RequestBody String body) {
            return body;
        }
    }

    // ---- accepted tokens ----

    @Test
    void aValidTokenReachesTheEndpointWithItsIdentity() throws Exception {
        mvc.perform(get("/api/whoami").header(HttpHeaders.AUTHORIZATION, "Bearer " + ISSUER.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tenant").value("acme"))
                .andExpect(jsonPath("$.subject").value("user-1"))
                .andExpect(jsonPath("$.agent").value("recanta-console"));
    }

    @Test
    void theSchemeNameIsCaseInsensitive() throws Exception {
        mvc.perform(get("/api/whoami").header(HttpHeaders.AUTHORIZATION, "bearer " + ISSUER.token()))
                .andExpect(status().isOk());
    }

    @Test
    void aTokenExpiredWithinTheClockSkewIsStillAccepted() throws Exception {
        Instant now = Instant.now();
        String token = ISSUER.sign(ISSUER.claims().issueTime(Date.from(now.minusSeconds(300)))
                .expirationTime(Date.from(now.minusSeconds(20))).build());
        mvc.perform(get("/api/whoami").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void oneAcceptedAudienceAmongOthersIsEnough() throws Exception {
        String token = ISSUER.sign(ISSUER.claims().audience(List.of("account", TokenIssuer.AUDIENCE)).build());
        mvc.perform(get("/api/whoami").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void aDelegatedTokenNamesTheAgentAsActor() throws Exception {
        String token = ISSUER.sign(ISSUER.claims().claim("act", Map.of("sub", "support-bot")).build());
        mvc.perform(get("/api/whoami").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subject").value("user-1"))
                .andExpect(jsonPath("$.agent").value("support-bot"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"knowledge:read  answers:report", "\tknowledge:read\nanswers:report ",
            "answers:report knowledge:read knowledge:read"})
    void scopesSplitOnAnyWhitespace(String scope) throws Exception {
        String token = ISSUER.sign(ISSUER.claims().claim("scope", scope).build());
        mvc.perform(get("/api/whoami").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.scopes.length()").value(2))
                .andExpect(jsonPath("$.scopes[0]").value("answers:report"));
    }

    // ---- rejected tokens ----

    static Stream<Arguments> forgedOrInvalidTokens() {
        RSAKey other = TokenIssuer.generate(TokenIssuer.KEY_ID);
        Instant now = Instant.now();
        Function<JWTClaimsSet.Builder, String> signed = b -> ISSUER.sign(b.build());
        return Stream.of(
                Arguments.of("expired two minutes ago",
                        signed.apply(ISSUER.claims().expirationTime(Date.from(now.minusSeconds(120))))),
                Arguments.of("not valid before two minutes from now",
                        signed.apply(ISSUER.claims().notBeforeTime(Date.from(now.plusSeconds(120))))),
                Arguments.of("issued by another realm",
                        signed.apply(ISSUER.claims().issuer("https://keycloak.test/realms/other"))),
                Arguments.of("issuer with a trailing slash",
                        signed.apply(ISSUER.claims().issuer(TokenIssuer.ISSUER + "/"))),
                Arguments.of("issuer over plain http",
                        signed.apply(ISSUER.claims().issuer(TokenIssuer.ISSUER.replace("https", "http")))),
                Arguments.of("no issuer", signed.apply(ISSUER.claims().issuer(null))),
                Arguments.of("audience of another API", signed.apply(ISSUER.claims().audience("account"))),
                Arguments.of("audience differing in case",
                        signed.apply(ISSUER.claims().audience(TokenIssuer.AUDIENCE.toUpperCase()))),
                Arguments.of("no audience", signed.apply(ISSUER.claims().audience(List.of()))),
                Arguments.of("signed by another key under the published key id",
                        TokenIssuer.sign(ISSUER.claims().build(), other, TokenIssuer.KEY_ID)),
                Arguments.of("signed by an unknown key id",
                        TokenIssuer.sign(ISSUER.claims().build(), other, "rotated-away")),
                Arguments.of("unsigned (alg none)", new PlainJWT(ISSUER.claims().build()).serialize()),
                Arguments.of("HS256 keyed with the public key", hmacWithPublicKey()),
                Arguments.of("payload changed after signing", tampered(ISSUER.token())),
                Arguments.of("signature removed", stripSignature(ISSUER.token())),
                Arguments.of("signature of another token", swapSignature(ISSUER.token(), ISSUER.token())),
                Arguments.of("empty", ""),
                Arguments.of("one segment", "abc"),
                Arguments.of("two segments", "abc.def"),
                Arguments.of("three empty segments", ".."),
                Arguments.of("three garbage segments", "abc.def.ghi"),
                Arguments.of("JSON instead of base64", "{\"alg\":\"none\"}.{}.x"),
                Arguments.of("5 MB of characters", "a".repeat(5 * 1024 * 1024)),
                Arguments.of("five segments (JWE shape)", "a.b.c.d.e"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("forgedOrInvalidTokens")
    void forgedOrInvalidTokensAreRefused(String name, String token) throws Exception {
        mvc.perform(get("/api/whoami").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, containsString("Bearer")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "Bearer", "Bearer ", "Basic dXNlcjpwYXNz", "Token abc", "Digest x"})
    void requestsWithoutABearerTokenAreRefused(String authorization) throws Exception {
        mvc.perform(get("/api/whoami").header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void requestsWithoutAnyAuthorizationAreRefused() throws Exception {
        mvc.perform(get("/api/whoami")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/echo").content("x")).andExpect(status().isUnauthorized());
    }

    @Test
    void aTokenInTheQueryStringIsIgnored() throws Exception {
        mvc.perform(get("/api/whoami").param("access_token", ISSUER.token()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void aTokenInAFormBodyIsIgnored() throws Exception {
        mvc.perform(post("/api/echo").contentType("application/x-www-form-urlencoded")
                        .content("access_token=" + ISSUER.token()))
                .andExpect(status().isUnauthorized());
    }

    // ---- claims the services need ----

    static Stream<Arguments> tokensWithUnusableClaims() {
        return Stream.of(
                Arguments.of("no tenant", ISSUER.sign(ISSUER.claims().claim("tenant_id", null).build())),
                Arguments.of("blank tenant", ISSUER.sign(ISSUER.claims().claim("tenant_id", "  ").build())),
                Arguments.of("no subject", ISSUER.sign(ISSUER.claims().subject(null).build())),
                Arguments.of("actor claim that is not an object",
                        ISSUER.sign(ISSUER.claims().claim("act", "support-bot").build())),
                Arguments.of("actor without a string subject",
                        ISSUER.sign(ISSUER.claims().claim("act", Map.of("sub", 42)).build())),
                Arguments.of("actor with a blank subject",
                        ISSUER.sign(ISSUER.claims().claim("act", Map.of("sub", " ")).build())));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("tokensWithUnusableClaims")
    void signedTokensWithUnusableClaimsAreRefusedAsInvalidTokens(String name, String token) throws Exception {
        mvc.perform(get("/api/whoami").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_TOKEN"))
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, containsString("invalid_token")));
    }

    // ---- what responses reveal ----

    @Test
    void publicPathsNeedNoToken() throws Exception {
        mvc.perform(get("/public/ping")).andExpect(status().isOk()).andExpect(content().string("pong"));
    }

    @Test
    void unexpectedErrorsRevealNoInternals() throws Exception {
        MvcResult result = mvc.perform(get("/api/boom").header(HttpHeaders.AUTHORIZATION, "Bearer " + ISSUER.token()))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(not(containsString("hunter2"))))
                .andExpect(content().string(not(containsString("jdbc:"))))
                .andExpect(content().string(not(containsString("IllegalStateException"))))
                .andReturn();
        assertThat(result.getResponse().getContentType()).contains("problem+json");
    }

    @Test
    void refusalsRevealNoTokenDetails() throws Exception {
        String expired = ISSUER.sign(ISSUER.claims().expirationTime(Date.from(Instant.now().minusSeconds(600)))
                .build());
        mvc.perform(get("/api/whoami").header(HttpHeaders.AUTHORIZATION, "Bearer " + expired))
                .andExpect(status().isUnauthorized())
                .andExpect(content().string(not(containsString("acme"))))
                .andExpect(content().string(not(containsString("user-1"))));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/whoami", "/public/ping", "/api/missing"})
    void responsesCarryHardeningHeadersAndNoSession(String path) throws Exception {
        mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + ISSUER.token()))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
    }

    @Test
    void refusalsCarryHardeningHeadersToo() throws Exception {
        mvc.perform(get("/api/whoami"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
    }

    @Test
    void aPreflightFromAnUnknownOriginIsNotAllowed() throws Exception {
        mvc.perform(options("/api/whoami")
                        .header(HttpHeaders.ORIGIN, "https://evil.example")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }

    // ---- request firewall ----

    @ParameterizedTest
    @ValueSource(strings = {"/api/..;/public/ping", "/api/%2e%2e/public/ping", "/public/%2e%2e/api/whoami",
            "/api/whoami%00", "/api/who%2Fami", "/api/who%5Cami", "/api//whoami", "/public/./ping",
            "/public/..%2Fapi/whoami", "/api/%252e%252e/public/ping", "/public/ping;jsessionid=1"})
    void suspiciousPathsAreRejectedBeforeAnyHandler(String path) throws Exception {
        int status = mvc.perform(get(path).header("X-Raw-Path", path)).andReturn().getResponse().getStatus();
        assertThat(status).as(path).isIn(400, 401, 404);
        assertThat(status).as(path + " must never reach a handler anonymously").isNotEqualTo(200);
    }

    // ---- helpers ----

    private static String hmacWithPublicKey() {
        try {
            byte[] secret = ISSUER.key().toRSAPublicKey().getEncoded();
            SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.HS256).keyID(TokenIssuer.KEY_ID).build(),
                    ISSUER.claims().build());
            jwt.sign(new MACSigner(secret));
            return jwt.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String tampered(String token) {
        String[] parts = token.split("\\.");
        String payload = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8)
                .replace("\"acme\"", "\"globex\"");
        return parts[0] + "." + Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payload.getBytes(StandardCharsets.UTF_8)) + "." + parts[2];
    }

    private static String stripSignature(String token) {
        return token.substring(0, token.lastIndexOf('.') + 1);
    }

    private static String swapSignature(String token, String other) {
        return stripSignature(token) + other.substring(other.lastIndexOf('.') + 1);
    }
}
