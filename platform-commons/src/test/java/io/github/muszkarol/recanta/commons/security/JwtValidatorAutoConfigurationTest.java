package io.github.muszkarol.recanta.commons.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidationException;

class JwtValidatorAutoConfigurationTest {

    static final String ISSUER = "http://localhost:1/realms/recanta";

    private RSAKey key;
    private HttpServer jwks;

    @BeforeEach
    void serveKeys() throws Exception {
        key = new RSAKeyGenerator(2048).keyID("k1").generate();
        byte[] body = new JWKSet(key.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
        jwks = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        jwks.createContext("/certs", exchange -> {
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        jwks.start();
    }

    @AfterEach
    void stop() {
        jwks.stop(0);
    }

    private String token(String issuer) throws Exception {
        JWTClaimsSet claims = new JWTClaimsSet.Builder().issuer(issuer).subject("anna").audience("console")
                .issueTime(new Date()).expirationTime(Date.from(Instant.now().plusSeconds(300))).build();
        SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("k1").build(), claims);
        jwt.sign(new RSASSASigner(key));
        return jwt.serialize();
    }

    private JwtDecoder decoder() {
        String jwkSetUri = "http://127.0.0.1:" + jwks.getAddress().getPort() + "/certs";
        return new JwtValidatorAutoConfiguration().jwtDecoder(ISSUER, jwkSetUri,
                new RecantaSecurityProperties(null, List.of("console")));
    }

    @Test
    void readsKeysFromTheJwkSetUriWithoutDiscovery() throws Exception {
        assertThat(decoder().decode(token(ISSUER)).getSubject()).isEqualTo("anna");
    }

    @Test
    void stillChecksTheIssuer() throws Exception {
        String foreign = token("http://keycloak:8080/realms/recanta");

        assertThatThrownBy(() -> decoder().decode(foreign)).isInstanceOf(JwtValidationException.class);
    }
}
