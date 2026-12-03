package com.fixforward.document.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;

import javax.imageio.ImageIO;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.fixforward.document.dto.InvoiceTextExtractionResponse;
import com.fixforward.document.entity.Document;
import com.fixforward.document.enums.DocumentType;
import com.fixforward.document.enums.OcrStatus;
import com.fixforward.document.enums.UploadStatus;
import com.fixforward.document.repository.DocumentRepository;

class InvoiceTextExtractionServiceTest {

    private DocumentRepository repository;
    private DocumentStorageService storage;
    private TesseractOcrService ocr;
    private InvoiceTextExtractionService service;

    private final UUID documentId = UUID.randomUUID();
    private final UUID ownerId = UUID.randomUUID();

    private Document document;

    @BeforeEach
    void setUp() throws Exception {

        repository = mock(DocumentRepository.class);
        storage = mock(DocumentStorageService.class);
        ocr = mock(TesseractOcrService.class);

        service = new InvoiceTextExtractionService(
                repository,
                storage,
                ocr,
                "200"
        );

        document = createDocument(DocumentType.INVOICE, "image/png");

        when(repository.findByIdAndOwnerId(documentId, ownerId))
                .thenReturn(Optional.of(document));

        when(repository.save(any(Document.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void extractsAndPersistsInvoiceImageText() throws Exception {

        when(storage.download(document.getStorageKey()))
                .thenReturn(new ByteArrayInputStream(createPng()));

        when(ocr.extractText(any(Path.class)))
                .thenReturn("FIXFORWARD INVOICE 12345");

        InvoiceTextExtractionResponse response =
                service.extractInvoiceText(documentId, ownerId);

        assertEquals("FIXFORWARD INVOICE 12345", response.extractedText());
        assertEquals(OcrStatus.COMPLETED, response.ocrStatus());
        assertEquals("FIXFORWARD INVOICE 12345", document.getExtractedText());

        verify(ocr).extractText(any(Path.class));
        verify(repository, times(2)).save(document);
    }

    @Test
    void extractsSearchablePdfTextWithoutOcr() throws Exception {

        document = createDocument(DocumentType.INVOICE, "application/pdf");

        when(repository.findByIdAndOwnerId(documentId, ownerId))
                .thenReturn(Optional.of(document));

        when(storage.download(document.getStorageKey()))
                .thenReturn(new ByteArrayInputStream(createSearchablePdf()));

        InvoiceTextExtractionResponse response =
                service.extractInvoiceText(documentId, ownerId);

        assertTrue(response.extractedText().contains("FIXFORWARD INVOICE"));
        assertEquals(OcrStatus.COMPLETED, response.ocrStatus());

        verify(ocr, never()).extractText(any(Path.class));
    }

    @Test
    void sendsScannedPdfPageToTesseract() throws Exception {

        document = createDocument(DocumentType.INVOICE, "application/pdf");

        when(repository.findByIdAndOwnerId(documentId, ownerId))
                .thenReturn(Optional.of(document));

        when(storage.download(document.getStorageKey()))
                .thenReturn(new ByteArrayInputStream(createBlankPdf()));

        when(ocr.extractText(any(Path.class)))
                .thenReturn("SCANNED INVOICE CONTENT");

        InvoiceTextExtractionResponse response =
                service.extractInvoiceText(documentId, ownerId);

        assertEquals("SCANNED INVOICE CONTENT", response.extractedText());

        verify(ocr).extractText(any(Path.class));
    }

    @Test
    void extractsPlainTextInvoice() throws Exception {

        document = createDocument(DocumentType.INVOICE, "text/plain");

        when(repository.findByIdAndOwnerId(documentId, ownerId))
                .thenReturn(Optional.of(document));

        when(storage.download(document.getStorageKey()))
                .thenReturn(new ByteArrayInputStream(
                        "FIXFORWARD TEXT INVOICE 12345"
                                .getBytes(java.nio.charset.StandardCharsets.UTF_8)
                ));

        InvoiceTextExtractionResponse response =
                service.extractInvoiceText(documentId, ownerId);

        assertEquals(
                "FIXFORWARD TEXT INVOICE 12345",
                response.extractedText()
        );

        verify(ocr, never()).extractText(any(Path.class));
    }

    @Test
    void rejectsDifferentOwnerBeforeStorageAccess() {

        UUID otherOwner = UUID.randomUUID();

        when(repository.findByIdAndOwnerId(documentId, otherOwner))
                .thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.extractInvoiceText(documentId, otherOwner)
        );

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        verify(storage, never()).download(anyString());
    }

    @Test
    void rejectsNonInvoiceDocument() throws Exception {

        document = createDocument(DocumentType.WARRANTY, "image/png");

        when(repository.findByIdAndOwnerId(documentId, ownerId))
                .thenReturn(Optional.of(document));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.extractInvoiceText(documentId, ownerId)
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        verify(storage, never()).download(anyString());
    }

    @Test
    void returnsCachedExtractedTextWithoutDownloadingAgain() {

        document.setOcrStatus(OcrStatus.COMPLETED);
        document.setExtractedText("Previously extracted invoice text");

        InvoiceTextExtractionResponse response =
                service.extractInvoiceText(documentId, ownerId);

        assertEquals(
                "Previously extracted invoice text",
                response.extractedText()
        );

        verify(storage, never()).download(anyString());
        verify(repository, never()).save(any(Document.class));
    }

    @Test
    void marksOcrFailedWhenNoTextIsExtracted() throws Exception {

        when(storage.download(document.getStorageKey()))
                .thenReturn(new ByteArrayInputStream(createPng()));

        when(ocr.extractText(any(Path.class))).thenReturn("   ");

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.extractInvoiceText(documentId, ownerId)
        );

        assertEquals(
                HttpStatus.UNPROCESSABLE_ENTITY,
                exception.getStatusCode()
        );

        assertEquals(OcrStatus.FAILED, document.getOcrStatus());
        verify(repository, times(2)).save(document);
    }

    private Document createDocument(
            DocumentType type,
            String contentType) {

        Document result = new Document();

        result.setOwnerId(ownerId);
        result.setDocumentType(type);
        result.setOriginalFileName(
                contentType.equals("application/pdf")
                        ? "invoice.pdf"
                        : contentType.equals("text/plain")
                            ? "invoice.txt"
                            : "invoice.png"
        );
        result.setStorageKey("documents/" + ownerId + "/invoice-test");
        result.setContentType(contentType);
        result.setFileSize(1024L);
        result.setUploadStatus(UploadStatus.COMPLETED);
        result.setOcrStatus(OcrStatus.NOT_STARTED);

        return result;
    }

    private byte[] createPng() throws Exception {

        BufferedImage image = new BufferedImage(
                30,
                30,
                BufferedImage.TYPE_INT_RGB
        );

        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);

        return output.toByteArray();
    }

    private byte[] createSearchablePdf() throws Exception {

        ByteArrayOutputStream output = new ByteArrayOutputStream();

        try (PDDocument pdf = new PDDocument()) {

            PDPage page = new PDPage();
            pdf.addPage(page);

            try (PDPageContentStream content =
                    new PDPageContentStream(pdf, page)) {

                content.beginText();
                content.setFont(
                        new PDType1Font(Standard14Fonts.FontName.HELVETICA),
                        14
                );
                content.newLineAtOffset(50, 700);
                content.showText("FIXFORWARD INVOICE 12345");
                content.endText();
            }

            pdf.save(output);
        }

        return output.toByteArray();
    }

    private byte[] createBlankPdf() throws Exception {

        ByteArrayOutputStream output = new ByteArrayOutputStream();

        try (PDDocument pdf = new PDDocument()) {
            pdf.addPage(new PDPage());
            pdf.save(output);
        }

        return output.toByteArray();
    }

    @Test
    void blankDpiFallsBackToDefault() {
        assertDoesNotThrow(
                () -> new InvoiceTextExtractionService(
                        repository,
                        storage,
                        ocr,
                        ""
                )
        );
    }
}