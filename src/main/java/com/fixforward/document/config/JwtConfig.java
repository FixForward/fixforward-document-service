package com.fixforward.document.config;

import com.nimbusds.jwt.SignedJWT;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import javax.crypto.spec.SecretKeySpec;
import java.util.Base64;

/**
 * Identity-issued customer tokens use RS256 and Identity JWKS.
 * HS256 remains an explicit opt-in compatibility path for isolated tests/migration.
 */
@Configuration
public class JwtConfig {

    @Bean
    public JwtDecoder jwtDecoder(
            @Value("${fixforward.jwt.jwk-set-uri}") String jwkSetUri,
            @Value("${fixforward.jwt.issuer}") String issuer,
            @Value("${fixforward.jwt.audience}") String audience,
            @Value("${fixforward.jwt.legacy-hs256-enabled:false}") boolean legacyHs256Enabled,
            @Value("${fixforward.jwt.secret:}") String legacySecret) {

        OAuth2TokenValidator<Jwt> validator = new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(issuer),
                (OAuth2TokenValidator<Jwt>) jwt -> jwt.getAudience().contains(audience)
                        ? OAuth2TokenValidatorResult.success()
                        : OAuth2TokenValidatorResult.failure(
                                new OAuth2Error("invalid_token", "Invalid audience", null)));

        NimbusJwtDecoder rs256 = NimbusJwtDecoder.withJwkSetUri(jwkSetUri).build();
        rs256.setJwtValidator(validator);

        JwtDecoder legacyDecoder = null;
        if (legacyHs256Enabled) {
            if (legacySecret == null || legacySecret.isBlank()) {
                throw new IllegalStateException("JWT_SECRET is required when legacy HS256 is enabled");
            }
            byte[] key;
            try {
                key = Base64.getDecoder().decode(legacySecret);
            } catch (IllegalArgumentException exception) {
                throw new IllegalArgumentException("Legacy JWT secret must be valid Base64", exception);
            }
            if (key.length < 32) {
                throw new IllegalArgumentException("Legacy JWT secret must contain at least 32 bytes");
            }
            NimbusJwtDecoder hs256 = NimbusJwtDecoder.withSecretKey(
                    new SecretKeySpec(key, "HmacSHA256"))
                    .macAlgorithm(MacAlgorithm.HS256).build();
            hs256.setJwtValidator(JwtValidators.createDefault());
            legacyDecoder = hs256;
        }

        final JwtDecoder legacy = legacyDecoder;
        return token -> {
            try {
                String[] parts = token.split("\\.");
                if (parts.length != 3) {
                    throw new JwtException("Malformed JWT");
                }
                String algorithm = SignedJWT.parse(token).getHeader().getAlgorithm().getName();
                if ("RS256".equals(algorithm)) {
                    return rs256.decode(token);
                }
                if ("HS256".equals(algorithm) && legacy != null) {
                    return legacy.decode(token);
                }
                throw new JwtException("Unsupported JWT signing algorithm");
            } catch (JwtException exception) {
                throw exception;
            } catch (Exception exception) {
                throw new JwtException("Unable to decode JWT header", exception);
            }
        };
    }
}
