package com.fixforward.document.controller;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.fixforward.document.dto.WarrantyTextExtractionResponse;
import com.fixforward.document.service.WarrantyTextExtractionService;

@RestController
@RequestMapping("/api/v1/documents")
public class WarrantyTextExtractionController {

    private final WarrantyTextExtractionService extractionService;

    public WarrantyTextExtractionController(
            WarrantyTextExtractionService extractionService) {
        this.extractionService = extractionService;
    }

    @PostMapping("/{documentId}/extract-warranty-text")
    public WarrantyTextExtractionResponse extractWarrantyInformation(
            @PathVariable("documentId") UUID documentId,
            @AuthenticationPrincipal Jwt jwt) {

        if (jwt == null) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Authentication is required"
            );
        }

        UUID ownerId;

        try {
            String userId = jwt.getClaimAsString("userId");

            if (userId == null || userId.isBlank()) {
                throw new IllegalArgumentException("Missing userId claim");
            }

            ownerId = UUID.fromString(userId);

        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Authenticated user ID is invalid"
            );
        }

        return extractionService.extractWarrantyInformation(
                documentId,
                ownerId
        );
    }
}