package com.fixforward.document.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

import com.fixforward.document.dto.DocumentStructuredExtractionResponse;
import com.fixforward.document.dto.ai.AiDocumentExtractionFields;
import com.fixforward.document.enums.DocumentType;
import com.fixforward.document.enums.ExtractionStatus;
import com.fixforward.document.service.DocumentStructuredExtractionService;

class StructuredDocumentExtractionControllerTests {
    private DocumentStructuredExtractionService service;
    private StructuredDocumentExtractionController controller;
    private UUID documentId;
    private UUID ownerId;

    @BeforeEach
    void setUp() {
        service = mock(DocumentStructuredExtractionService.class);
        controller = new StructuredDocumentExtractionController(service);
        documentId = UUID.randomUUID();
        ownerId = UUID.randomUUID();
    }

    @Test
    void derivesOwnerFromJwtAndDelegates() {
        DocumentStructuredExtractionResponse expected = new DocumentStructuredExtractionResponse(
                documentId, DocumentType.INVOICE, ExtractionStatus.AWAITING_CONFIRMATION, "1",
                new AiDocumentExtractionFields(null, null, null, null, null, null, null,
                        null, null, null, null, null));
        Jwt jwt = Jwt.withTokenValue("test-token").header("alg", "none")
                .claim("userId", ownerId.toString()).build();
        when(service.extractStructured(documentId, ownerId)).thenReturn(expected);
        DocumentStructuredExtractionResponse actual = controller.extractStructured(documentId, jwt);
        assertEquals(expected, actual);
        verify(service).extractStructured(documentId, ownerId);
    }

    @Test
    void missingUserIdIsUnauthorized() {
        Jwt jwt = Jwt.withTokenValue("test-token").header("alg", "none")
                .claim("sub", "customer@example.test").build();
        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> controller.extractStructured(documentId, jwt));
        assertEquals(HttpStatus.UNAUTHORIZED, exception.getStatusCode());
        verify(service, never()).extractStructured(documentId, ownerId);
    }

    @Test
    void missingJwtIsUnauthorized() {
        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> controller.extractStructured(documentId, null));
        assertEquals(HttpStatus.UNAUTHORIZED, exception.getStatusCode());
        verify(service, never()).extractStructured(documentId, ownerId);
    }
}
