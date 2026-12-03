package com.fixforward.document.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

import com.fixforward.document.dto.DocumentExtractionConfirmationFields;
import com.fixforward.document.dto.DocumentExtractionConfirmationRequest;
import com.fixforward.document.dto.DocumentExtractionConfirmationResponse;
import com.fixforward.document.enums.DocumentType;
import com.fixforward.document.enums.ExtractionStatus;
import com.fixforward.document.service.DocumentExtractionConfirmationService;

class DocumentExtractionConfirmationControllerTests {

    private DocumentExtractionConfirmationService service;
    private DocumentExtractionConfirmationController controller;

    private UUID documentId;
    private UUID ownerId;

    private DocumentExtractionConfirmationRequest request;
    private DocumentExtractionConfirmationResponse expected;

    @BeforeEach
    void setUp() {
        service = mock(DocumentExtractionConfirmationService.class);
        controller = new DocumentExtractionConfirmationController(service);

        documentId = UUID.randomUUID();
        ownerId = UUID.randomUUID();

        DocumentExtractionConfirmationFields fields =
                new DocumentExtractionConfirmationFields(
                        "Example Brand",
                        "Washing Machine",
                        "WM-100",
                        "SN-12345",
                        "2026-11-30",
                        "25000.00",
                        "INR",
                        24,
                        "2026-11-30",
                        "2028-11-29",
                        "Motor coverage",
                        "Physical damage");

        request = new DocumentExtractionConfirmationRequest(fields);

        expected = new DocumentExtractionConfirmationResponse(
                documentId,
                DocumentType.INVOICE,
                ExtractionStatus.CONFIRMED,
                LocalDateTime.of(2026, 12, 3, 10, 0),
                fields);
    }

    @Test
    void derivesOwnerFromJwtAndDelegatesConfirmation() {
        Jwt jwt = createJwt(ownerId.toString());

        when(service.confirmExtraction(documentId, ownerId, request))
                .thenReturn(expected);

        DocumentExtractionConfirmationResponse actual =
                controller.confirmExtraction(documentId, request, jwt);

        assertEquals(expected, actual);

        verify(service).confirmExtraction(documentId, ownerId, request);
    }

    @Test
    void missingJwtIsUnauthorized() {
        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> controller.confirmExtraction(
                        documentId, request, null));

        assertEquals(HttpStatus.UNAUTHORIZED, exception.getStatusCode());

        verify(service, never()).confirmExtraction(
                documentId, ownerId, request);
    }

    @Test
    void missingUserIdClaimIsUnauthorized() {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .claim("sub", "customer@example.test")
                .build();

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> controller.confirmExtraction(
                        documentId, request, jwt));

        assertEquals(HttpStatus.UNAUTHORIZED, exception.getStatusCode());

        verify(service, never()).confirmExtraction(
                documentId, ownerId, request);
    }

    @Test
    void invalidUserIdClaimIsUnauthorized() {
        Jwt jwt = createJwt("not-a-valid-uuid");

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> controller.confirmExtraction(
                        documentId, request, jwt));

        assertEquals(HttpStatus.UNAUTHORIZED, exception.getStatusCode());

        verify(service, never()).confirmExtraction(
                documentId, ownerId, request);
    }

    @Test
    void serviceConflictIsPropagated() {
        Jwt jwt = createJwt(ownerId.toString());

        when(service.confirmExtraction(documentId, ownerId, request))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Document is not awaiting confirmation."));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> controller.confirmExtraction(
                        documentId, request, jwt));

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
    }

    private Jwt createJwt(String userId) {
        return Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .claim("userId", userId)
                .build();
    }
}