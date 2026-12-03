package com.fixforward.document.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import com.fixforward.document.dto.ai.AiDocumentExtractionRequest;
import com.fixforward.document.dto.ai.AiDocumentExtractionResponse;
import com.fixforward.document.service.AiServiceCallException;

/** Internal synchronous client. Never logs OCR text or the shared service credential. */
@Component
public class AiDocumentExtractionClient {
    private static final String SERVICE_TOKEN_HEADER = "X-Service-Token";
    private static final String EXTRACTION_PATH = "/api/v1/document-extractions";

    private final RestClient restClient;
    private final String serviceToken;

    public AiDocumentExtractionClient(
            RestClient.Builder builder,
            @Value("${fixforward.ai.base-url:http://localhost:8084}") String baseUrl,
            @Value("${fixforward.ai.service-token:}") String serviceToken) {
        if (!StringUtils.hasText(baseUrl)) {
            throw new IllegalArgumentException("AI Service base URL must be configured.");
        }
        this.restClient = builder.baseUrl(baseUrl).build();
        this.serviceToken = serviceToken == null ? "" : serviceToken;
    }

    public AiDocumentExtractionResponse extract(AiDocumentExtractionRequest request) {
        if (!StringUtils.hasText(serviceToken)) {
            throw new AiServiceCallException(HttpStatus.SERVICE_UNAVAILABLE,
                    "AI Service authentication is not configured.");
        }
        try {
            AiDocumentExtractionResponse response = restClient.post()
                    .uri(EXTRACTION_PATH)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .header(SERVICE_TOKEN_HEADER, serviceToken)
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
            throw new AiServiceCallException(HttpStatus.SERVICE_UNAVAILABLE,
                    "AI Service is unavailable or timed out.", exception);
        } catch (RestClientResponseException exception) {
            // Do not propagate or log the upstream response body.
            HttpStatus mappedStatus = exception.getStatusCode().value() == 503
                    ? HttpStatus.SERVICE_UNAVAILABLE : HttpStatus.BAD_GATEWAY;
            throw new AiServiceCallException(mappedStatus,
                    "AI Service rejected or failed the extraction request.", exception);
        } catch (RestClientException exception) {
            throw new AiServiceCallException(HttpStatus.BAD_GATEWAY,
                    "AI Service response could not be read.", exception);
        }
    }
}
