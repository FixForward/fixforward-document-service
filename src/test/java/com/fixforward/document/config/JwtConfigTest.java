package com.fixforward.document.config;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtConfigTest {
    private static final String ISSUER = "https://identity.test";
    private static final String AUDIENCE = "fixforward-api";
    private static final byte[] LEGACY_KEY =
            "0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8);

    private HttpServer jwksServer;
    private RSAKey rsaKey;
    private String jwksUri;

    @BeforeEach
    void startJwksServer() throws Exception {
        rsaKey = new RSAKeyGenerator(2048).keyID("identity-test-key").generate();
        jwksServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        byte[] body = new JWKSet(rsaKey.toPublicJWK()).toString()
                .getBytes(StandardCharsets.UTF_8);
        jwksServer.createContext("/jwks", exchange -> {
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (var output = exchange.getResponseBody()) {
                output.write(body);
            }
        });
        jwksServer.start();
        jwksUri = "http://127.0.0.1:" + jwksServer.getAddress().getPort() + "/jwks";
    }

    @AfterEach
    void stopJwksServer() {
        if (jwksServer != null) jwksServer.stop(0);
    }

    @Test
    void verifiesIdentityRs256SignatureIssuerAudienceAndCustomerClaims() throws Exception {
        var decoder = new JwtConfig().jwtDecoder(jwksUri, ISSUER, AUDIENCE, false, "");
        Jwt jwt = decoder.decode(rs256Token(AUDIENCE));

        assertThat(jwt.getIssuer().toString()).isEqualTo(ISSUER);
        assertThat(jwt.getAudience()).contains(AUDIENCE);
        assertThat(jwt.getClaimAsString("userId"))
                .isEqualTo("11111111-1111-4111-8111-111111111111");
        assertThat(jwt.getClaimAsStringList("roles")).contains("ROLE_CUSTOMER");
    }

    @Test
    void rejectsWrongAudienceAndDoesNotAcceptLegacyHs256ByDefault() throws Exception {
        var decoder = new JwtConfig().jwtDecoder(jwksUri, ISSUER, AUDIENCE, false, "");
        assertThatThrownBy(() -> decoder.decode(rs256Token("wrong-api")))
                .isInstanceOf(JwtException.class);
        assertThatThrownBy(() -> decoder.decode(hs256Token()))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void acceptsLegacyHs256OnlyWhenExplicitlyEnabled() throws Exception {
        String secret = Base64.getEncoder().encodeToString(LEGACY_KEY);
        var decoder = new JwtConfig().jwtDecoder(jwksUri, ISSUER, AUDIENCE, true, secret);
        Jwt jwt = decoder.decode(hs256Token());
        assertThat(jwt.getClaimAsString("userId"))
                .isEqualTo("11111111-1111-4111-8111-111111111111");
    }

    @Test
    void rejectsLegacyModeWhenSecretIsMissingOrTooShort() {
        assertThatThrownBy(() -> new JwtConfig().jwtDecoder(jwksUri, ISSUER, AUDIENCE, true, ""))
                .isInstanceOf(IllegalStateException.class);
        String shortSecret = Base64.getEncoder().encodeToString("short".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> new JwtConfig().jwtDecoder(jwksUri, ISSUER, AUDIENCE, true, shortSecret))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private String rs256Token(String audience) throws Exception {
        SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256)
                .keyID(rsaKey.getKeyID()).build(), claims(audience, true));
        jwt.sign(new RSASSASigner(rsaKey.toPrivateKey()));
        return jwt.serialize();
    }

    private String hs256Token() throws Exception {
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims(null, false));
        jwt.sign(new MACSigner(LEGACY_KEY));
        return jwt.serialize();
    }

    private JWTClaimsSet claims(String audience, boolean includeIssuer) {
        Instant now = Instant.now();
        JWTClaimsSet.Builder builder = new JWTClaimsSet.Builder()
                .subject("customer@example.invalid")
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(600)))
                .claim("userId", "11111111-1111-4111-8111-111111111111")
                .claim("roles", List.of("ROLE_CUSTOMER"));
        if (includeIssuer) builder.issuer(ISSUER).audience(audience);
        return builder.build();
    }
}
