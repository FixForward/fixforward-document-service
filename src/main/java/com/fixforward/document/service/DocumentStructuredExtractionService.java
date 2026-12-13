package com.fixforward.document.service;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import tools.jackson.databind.json.JsonMapper;

import com.fixforward.document.client.AiDocumentExtractionClient;
import com.fixforward.document.dto.DocumentStructuredExtractionResponse;
import com.fixforward.document.dto.ai.AiDocumentExtractionRequest;
import com.fixforward.document.dto.ai.AiDocumentExtractionResponse;
import com.fixforward.document.entity.Document;
import com.fixforward.document.enums.DocumentType;
import com.fixforward.document.enums.ExtractionStatus;
import com.fixforward.document.enums.OcrStatus;
import com.fixforward.document.enums.UploadStatus;
import com.fixforward.document.repository.DocumentRepository;

/** Owner-scoped AI orchestration and persistence of pending structured extraction. */
@Service
public class DocumentStructuredExtractionService {

    private final DocumentRepository repository;
    private final AiDocumentExtractionClient aiClient;
    private final AiDocumentExtractionResponseValidator responseValidator;
    private final JsonMapper jsonMapper;
    private final int maxExtractedTextBytes;

    public DocumentStructuredExtractionService(
            DocumentRepository repository,
            AiDocumentExtractionClient aiClient,
            AiDocumentExtractionResponseValidator responseValidator,
            JsonMapper jsonMapper) {
        this(repository, aiClient, responseValidator, jsonMapper, 1_048_576);
    }

    @Autowired
    public DocumentStructuredExtractionService(
            DocumentRepository repository,
            AiDocumentExtractionClient aiClient,
            AiDocumentExtractionResponseValidator responseValidator,
            JsonMapper jsonMapper,
            @Value("${fixforward.ai.max-extracted-text-bytes:1048576}") int maxExtractedTextBytes) {
        this.repository = repository;
        this.aiClient = aiClient;
        this.responseValidator = responseValidator;
        this.jsonMapper = jsonMapper;
        this.maxExtractedTextBytes = maxExtractedTextBytes;
    }

    public DocumentStructuredExtractionResponse extractStructured(UUID documentId, UUID ownerId) {
        return extractStructured(documentId, ownerId, null);
    }

    public DocumentStructuredExtractionResponse extractStructured(
            UUID documentId, UUID ownerId, String correlationId) {
        Document document = repository.findByIdAndOwnerId(documentId, ownerId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found"));

        DocumentType type = document.getDocumentType();
        if (type != DocumentType.INVOICE && type != DocumentType.WARRANTY) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Structured extraction supports invoice and warranty documents only.");
        }
        if (document.getUploadStatus() != UploadStatus.COMPLETED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Document upload is not complete.");
        }
        if (document.getOcrStatus() != OcrStatus.COMPLETED
                || document.getExtractedText() == null || document.getExtractedText().isBlank()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "OCR text must be successfully extracted before structured extraction.");
        }
        if (document.getExtractedText().getBytes(StandardCharsets.UTF_8).length > maxExtractedTextBytes) {
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,
                    "OCR text exceeds the 1 MiB structured-extraction limit.");
        }
        if (document.getExtractionStatus() == ExtractionStatus.PROCESSING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Structured extraction is already processing.");
        }
        if (document.getExtractionStatus() == ExtractionStatus.CONFIRMED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Structured extraction has already been confirmed and cannot be regenerated.");
        }

        AiDocumentExtractionRequest request = new AiDocumentExtractionRequest(
                document.getId(), type, document.getExtractedText());

        if (document.getExtractionStatus() == ExtractionStatus.AWAITING_CONFIRMATION
                && document.getStructuredExtractionJson() != null
                && !document.getStructuredExtractionJson().isBlank()) {
            return readCachedResult(document, request);
        }

        document.setExtractionStatus(ExtractionStatus.PROCESSING);
        repository.save(document);

        try {
            AiDocumentExtractionResponse aiResponse = correlationId == null
                    ? aiClient.extract(request)
                    : aiClient.extract(request, correlationId);
            responseValidator.validate(aiResponse, request);

            String structuredJson = jsonMapper.writeValueAsString(aiResponse);
            document.setStructuredExtractionJson(structuredJson);
            document.setExtractionStatus(ExtractionStatus.AWAITING_CONFIRMATION);

            Document saved = repository.save(document);
            return toResponse(saved, aiResponse);

        } catch (AiServiceCallException exception) {
            markFailed(document);
            throw new ResponseStatusException(exception.getStatus(),
                    "AI Service could not complete structured extraction.", exception);
        } catch (IllegalArgumentException exception) {
            markFailed(document);
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "AI Service returned structured data that failed validation.", exception);
        } catch (Exception exception) {
            markFailed(document);
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "AI Service response could not be processed.", exception);
        }
    }

    private DocumentStructuredExtractionResponse readCachedResult(
            Document document, AiDocumentExtractionRequest request) {
        try {
            AiDocumentExtractionResponse cached = jsonMapper.readValue(
                    document.getStructuredExtractionJson(), AiDocumentExtractionResponse.class);
            responseValidator.validate(cached, request);
            return toResponse(document, cached);
        } catch (Exception exception) {
            markFailed(document);
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Stored structured extraction could not be validated.", exception);
        }
    }

    private DocumentStructuredExtractionResponse toResponse(
            Document document, AiDocumentExtractionResponse aiResponse) {
        return new DocumentStructuredExtractionResponse(
                document.getId(),
                document.getDocumentType(),
                document.getExtractionStatus(),
                aiResponse.schemaVersion(),
                aiResponse.fields());
    }

    private void markFailed(Document document) {
        document.setExtractionStatus(ExtractionStatus.FAILED);
        try {
            repository.save(document);
        } catch (RuntimeException ignored) {
            // Preserve original failure. Original OCR text is never overwritten.
        }
    }
}
