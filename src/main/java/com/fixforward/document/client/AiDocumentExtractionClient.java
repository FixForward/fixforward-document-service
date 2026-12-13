package com.fixforward.document.client;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.oauth2.client.OAuth2AuthorizeRequest;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.core.OAuth2AuthorizationException;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import com.fixforward.document.dto.ai.AiDocumentExtractionRequest;
import com.fixforward.document.dto.ai.AiDocumentExtractionResponse;
import com.fixforward.document.service.AiServiceCallException;

/** OAuth-authenticated internal client. Never logs OCR text or credentials. */
@Component
public class AiDocumentExtractionClient {
    private static final String REGISTRATION_ID = "document-service";
    private static final String EXTRACTION_PATH = "/api/v1/document-extractions";
    private static final String SERVICE_PRINCIPAL = "document-service";

    private final RestClient restClient;
    private final OAuth2AuthorizedClientManager authorizedClientManager;

    public AiDocumentExtractionClient(
            RestClient.Builder builder,
            OAuth2AuthorizedClientManager authorizedClientManager,
            @Value("${fixforward.ai.base-url:http://localhost:8084}") String baseUrl,
            @Value("${fixforward.ai.connect-timeout:5s}") Duration connectTimeout,
            @Value("${fixforward.ai.read-timeout:30s}") Duration readTimeout) {
        if (!StringUtils.hasText(baseUrl)) {
            throw new IllegalArgumentException("AI Service base URL must be configured.");
        }
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(connectTimeout);
        requestFactory.setReadTimeout(readTimeout);
        this.restClient = builder.baseUrl(baseUrl).requestFactory(requestFactory).build();
        this.authorizedClientManager = authorizedClientManager;
    }

    public AiDocumentExtractionResponse extract(AiDocumentExtractionRequest request) {
        return extract(request, java.util.UUID.randomUUID().toString());
    }

    public AiDocumentExtractionResponse extract(AiDocumentExtractionRequest request, String correlationId) {
        final OAuth2AuthorizedClient client;
        try {
            client = authorizedClientManager.authorize(
                    OAuth2AuthorizeRequest.withClientRegistrationId(REGISTRATION_ID)
                            .principal(SERVICE_PRINCIPAL)
                            .build());
        } catch (OAuth2AuthorizationException exception) {
            throw new AiServiceCallException(HttpStatus.SERVICE_UNAVAILABLE,
                    "AI Service OAuth2 token could not be acquired.", exception);
        }
        if (client == null || client.getAccessToken() == null
                || !StringUtils.hasText(client.getAccessToken().getTokenValue())) {
            throw new AiServiceCallException(HttpStatus.SERVICE_UNAVAILABLE,
                    "AI Service OAuth2 credentials are unavailable.");
        }

        String idempotencyKey = idempotencyKey(request);
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                AiDocumentExtractionResponse response = restClient.post()
                        .uri(EXTRACTION_PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .headers(headers -> {
                            headers.setBearerAuth(client.getAccessToken().getTokenValue());
                            headers.set("Idempotency-Key", idempotencyKey);
                            headers.set("X-Correlation-ID", correlationId);
                        })
                        .body(request)
                        .retrieve()
                        .body(AiDocumentExtractionResponse.class);
                if (response == null) {
                    throw new AiServiceCallException(HttpStatus.BAD_GATEWAY,
                            "AI Service returned an empty extraction response.");
                }
                return response;
            } catch (AiServiceCallException exception) {
                throw exception;
            } catch (ResourceAccessException exception) {
                if (attempt == 0) {
                    continue;
                }
                throw new AiServiceCallException(HttpStatus.SERVICE_UNAVAILABLE,
                        "AI Service is unavailable or timed out.", exception);
            } catch (RestClientResponseException exception) {
                if (attempt == 0 && exception.getStatusCode().is5xxServerError()) {
                    continue;
                }
                HttpStatus mappedStatus = exception.getStatusCode().value() == 503
                        ? HttpStatus.SERVICE_UNAVAILABLE : HttpStatus.BAD_GATEWAY;
                throw new AiServiceCallException(mappedStatus,
                        "AI Service rejected or failed the extraction request.", exception);
            } catch (RestClientException exception) {
                throw new AiServiceCallException(HttpStatus.BAD_GATEWAY,
                        "AI Service response could not be read.", exception);
            }
        }
        throw new AiServiceCallException(HttpStatus.SERVICE_UNAVAILABLE,
                "AI Service is unavailable.");
    }

    static String idempotencyKey(AiDocumentExtractionRequest request) {
        try {
            byte[] textHash = MessageDigest.getInstance("SHA-256")
                    .digest(request.extractedText().getBytes(StandardCharsets.UTF_8));
            String canonical = request.documentId() + "|" + request.documentType() + "|"
                    + HexFormat.of().formatHex(textHash);
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available.", exception);
        }
    }
}
