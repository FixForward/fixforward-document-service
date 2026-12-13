package com.fixforward.document.controller;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.fixforward.document.dto.DocumentStructuredExtractionResponse;
import com.fixforward.document.service.DocumentStructuredExtractionService;

/** Customer-authenticated endpoint. Owner identity comes only from the verified JWT. */
@RestController
@RequestMapping("/api/v1/documents")
public class StructuredDocumentExtractionController {

    private final DocumentStructuredExtractionService extractionService;

    public StructuredDocumentExtractionController(DocumentStructuredExtractionService extractionService) {
        this.extractionService = extractionService;
    }

    @PostMapping("/{documentId}/extract-structured")
    public DocumentStructuredExtractionResponse extractStructured(
            @PathVariable("documentId") UUID documentId,
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(name = "X-Correlation-ID", required = false) String suppliedCorrelationId) {
        if (jwt == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required.");
        }

        UUID ownerId;
        try {
            String userId = jwt.getClaimAsString("userId");
            if (userId == null || userId.isBlank()) {
                throw new IllegalArgumentException("Missing userId claim.");
            }
            ownerId = UUID.fromString(userId);
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated user ID is invalid.");
        }

        String correlationId = suppliedCorrelationId;
        if (correlationId == null || correlationId.isBlank()) {
            correlationId = UUID.randomUUID().toString();
        }
        if (correlationId.length() > 128 || !correlationId.matches("[\\x21-\\x7E]+")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "X-Correlation-ID is invalid.");
        }
        UUID correlationUuid;
        try {
            correlationUuid = UUID.fromString(correlationId);
        } catch (IllegalArgumentException ignored) {
            correlationUuid = UUID.nameUUIDFromBytes(correlationId.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        return extractionService.extractStructured(documentId, ownerId, correlationUuid);
    }
}
