package com.fixforward.document.controller;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.fixforward.document.dto.DocumentExtractionConfirmationRequest;
import com.fixforward.document.dto.DocumentExtractionConfirmationResponse;
import com.fixforward.document.service.DocumentExtractionConfirmationService;

import jakarta.validation.Valid;

/**
 * Customer-authenticated API for confirming AI-extracted information.
 * Owner identity is derived only from the verified JWT.
 */
@RestController
@Validated
@RequestMapping("/api/v1/documents")
public class DocumentExtractionConfirmationController {

    private final DocumentExtractionConfirmationService confirmationService;

    public DocumentExtractionConfirmationController(
            DocumentExtractionConfirmationService confirmationService) {
        this.confirmationService = confirmationService;
    }

    @PostMapping("/{documentId}/confirm-extraction")
    public DocumentExtractionConfirmationResponse confirmExtraction(
            @PathVariable("documentId") UUID documentId,
            @Valid @RequestBody DocumentExtractionConfirmationRequest request,
            @AuthenticationPrincipal Jwt jwt) {

        if (jwt == null) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Authentication is required.");
        }

        UUID ownerId;

        try {
            String userId = jwt.getClaimAsString("userId");

            if (userId == null || userId.isBlank()) {
                throw new IllegalArgumentException("Missing userId claim.");
            }

            ownerId = UUID.fromString(userId);

        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Authenticated user ID is invalid.");
        }

        return confirmationService.confirmExtraction(
                documentId,
                ownerId,
                request);
    }
}