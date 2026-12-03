package com.fixforward.document.service;

import java.time.LocalDateTime;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import tools.jackson.databind.json.JsonMapper;

import com.fixforward.document.dto.DocumentExtractionConfirmationFields;
import com.fixforward.document.dto.DocumentExtractionConfirmationRequest;
import com.fixforward.document.dto.DocumentExtractionConfirmationResponse;
import com.fixforward.document.entity.Document;
import com.fixforward.document.enums.DocumentType;
import com.fixforward.document.enums.ExtractionStatus;
import com.fixforward.document.repository.DocumentRepository;

/**
 * Owner-scoped, transactional customer confirmation workflow.
 *
 * Original AI extraction JSON and OCR text are never overwritten.
 */
@Service
public class DocumentExtractionConfirmationService {

    private final DocumentRepository repository;
    private final DocumentExtractionConfirmationValidator validator;
    private final JsonMapper jsonMapper;

    public DocumentExtractionConfirmationService(
            DocumentRepository repository,
            DocumentExtractionConfirmationValidator validator,
            JsonMapper jsonMapper) {
        this.repository = repository;
        this.validator = validator;
        this.jsonMapper = jsonMapper;
    }

    @Transactional
    public DocumentExtractionConfirmationResponse confirmExtraction(
            UUID documentId,
            UUID ownerId,
            DocumentExtractionConfirmationRequest request) {

        Document document = repository.findByIdAndOwnerId(documentId, ownerId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Document not found."));

        DocumentType type = document.getDocumentType();

        if (type != DocumentType.INVOICE && type != DocumentType.WARRANTY) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Only invoice and warranty documents support confirmation.");
        }

        if (document.getExtractionStatus() != ExtractionStatus.AWAITING_CONFIRMATION) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Document is not awaiting customer confirmation.");
        }

        if (document.getStructuredExtractionJson() == null
                || document.getStructuredExtractionJson().isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Structured AI extraction is unavailable for confirmation.");
        }

        DocumentExtractionConfirmationFields approvedFields;

        try {
            approvedFields = validator.validateAndNormalize(
                    request == null ? null : request.fields());
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    exception.getMessage(),
                    exception);
        }

        final String confirmedJson;

        try {
            confirmedJson = jsonMapper.writeValueAsString(approvedFields);
        } catch (Exception exception) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Customer-approved information could not be serialized.",
                    exception);
        }

        LocalDateTime confirmedAt = LocalDateTime.now();

        /*
         * This conditional UPDATE is the concurrency boundary.
         * It updates the confirmed payload, timestamp and state together.
         *
         * If another request already confirmed the document,
         * the affected row count will be zero.
         */
        int updatedRows = repository.confirmExtractionIfAwaitingConfirmation(
                documentId,
                ownerId,
                confirmedJson,
                confirmedAt,
                ExtractionStatus.AWAITING_CONFIRMATION,
                ExtractionStatus.CONFIRMED);

        if (updatedRows != 1) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Document confirmation was already completed or its state changed. Reload the document.");
        }

        return new DocumentExtractionConfirmationResponse(
                documentId,
                type,
                ExtractionStatus.CONFIRMED,
                confirmedAt,
                approvedFields);
    }
}