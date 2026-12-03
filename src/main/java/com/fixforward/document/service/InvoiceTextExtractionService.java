package com.fixforward.document.service;

import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.UUID;

import javax.imageio.ImageIO;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.fixforward.document.dto.InvoiceTextExtractionResponse;
import com.fixforward.document.entity.Document;
import com.fixforward.document.enums.DocumentType;
import com.fixforward.document.enums.OcrStatus;
import com.fixforward.document.enums.UploadStatus;
import com.fixforward.document.repository.DocumentRepository;

@Service
public class InvoiceTextExtractionService {

    private final DocumentRepository repository;
    private final DocumentStorageService storageService;
    private final TesseractOcrService ocrService;
    private final int pdfRenderDpi;

    public InvoiceTextExtractionService(
            DocumentRepository repository,
            DocumentStorageService storageService,
            TesseractOcrService ocrService,
            @Value("${fixforward.invoice.pdf-render-dpi:200}") String pdfRenderDpiValue) {

        int configuredDpi = parsePdfRenderDpi(pdfRenderDpiValue);

        if (configuredDpi < 72 || configuredDpi > 400) {
            throw new IllegalArgumentException(
                    "PDF render DPI must be between 72 and 400");
        }

        this.repository = repository;
        this.storageService = storageService;
        this.ocrService = ocrService;
        this.pdfRenderDpi = configuredDpi;
    }

    private static int parsePdfRenderDpi(String configuredValue) {

        if (configuredValue == null || configuredValue.isBlank()) {
            return 200;
        }

        try {
            return Integer.parseInt(configuredValue.trim());
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(
                    "PDF render DPI must be a valid integer",
                    exception
            );
        }
    }
    public InvoiceTextExtractionResponse extractInvoiceText(
            UUID documentId,
            UUID ownerId) {

        return extractDocumentText(
                documentId,
                ownerId,
                DocumentType.INVOICE
        );
    }

    public InvoiceTextExtractionResponse extractDocumentText(
            UUID documentId,
            UUID ownerId,
            DocumentType expectedDocumentType) {

        if (expectedDocumentType != DocumentType.INVOICE
                && expectedDocumentType != DocumentType.WARRANTY) {
            throw new IllegalArgumentException(
                    "Only invoice and warranty text extraction are supported");
        }

        Document document = repository.findByIdAndOwnerId(
                documentId,
                ownerId
        ).orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Document not found"
        ));

        if (document.getDocumentType() != expectedDocumentType) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Text extraction is only available for "
                            + expectedDocumentType.name().toLowerCase(Locale.ROOT)
                            + " documents"
            );
        }

        if (document.getUploadStatus() != UploadStatus.COMPLETED) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Document upload is not complete"
            );
        }

        if (document.getOcrStatus() == OcrStatus.PROCESSING) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Invoice extraction is already processing"
            );
        }

        if (document.getOcrStatus() == OcrStatus.COMPLETED
                && document.getExtractedText() != null
                && !document.getExtractedText().isBlank()) {

            return InvoiceTextExtractionResponse.from(document);
        }

        String mediaType = resolveMediaType(document);
        validateSupportedType(mediaType);

        document.setOcrStatus(OcrStatus.PROCESSING);
        repository.save(document);

        Path temporaryFile = null;

        try {
            String suffix = switch (mediaType) {
                case "application/pdf" -> ".pdf";
                case "image/png" -> ".png";
                case "image/jpeg" -> ".jpg";
                case "text/plain" -> ".txt";
                default -> throw new IllegalStateException(
                        "Unsupported invoice type");
            };

            temporaryFile = Files.createTempFile(
                    "fixforward-invoice-",
                    suffix
            );

            try (InputStream input =
                    storageService.download(document.getStorageKey())) {

                Files.copy(
                        input,
                        temporaryFile,
                        StandardCopyOption.REPLACE_EXISTING
                );
            }

            String extractedText = switch (mediaType) {
                case "application/pdf" -> extractPdfText(temporaryFile);
                case "image/png", "image/jpeg" ->
                        ocrService.extractText(temporaryFile);
                case "text/plain" ->
                        Files.readString(
                                temporaryFile,
                                StandardCharsets.UTF_8
                        );
                default -> throw new IllegalStateException(
                        "Unsupported invoice type");
            };

            if (extractedText == null || extractedText.isBlank()) {
                throw new OcrProcessingException(
                        "No readable invoice text was extracted");
            }

            document.setExtractedText(extractedText.strip());
            document.setOcrStatus(OcrStatus.COMPLETED);

            Document saved = repository.save(document);

            return InvoiceTextExtractionResponse.from(saved);

        } catch (Exception exception) {

            document.setOcrStatus(OcrStatus.FAILED);

            try {
                repository.save(document);
            } catch (RuntimeException persistenceException) {
                exception.addSuppressed(persistenceException);
            }

            throw new ResponseStatusException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "Invoice text extraction failed",
                    exception
            );

        } finally {
            deleteTemporaryFile(temporaryFile);
        }
    }

    private String resolveMediaType(Document document) {

        String type = document.getContentType();

        if (type != null && !type.isBlank()) {
            type = type.split(";", 2)[0].trim()
                    .toLowerCase(Locale.ROOT);
        }

        if (type == null || type.isBlank()
                || type.equals("application/octet-stream")) {

            String name = document.getOriginalFileName()
                    .toLowerCase(Locale.ROOT);

            if (name.endsWith(".pdf")) return "application/pdf";
            if (name.endsWith(".png")) return "image/png";
            if (name.endsWith(".jpg") || name.endsWith(".jpeg")) {
                return "image/jpeg";
            }
            if (name.endsWith(".txt")) return "text/plain";
        }

        return type;
    }

    private void validateSupportedType(String type) {

        if (!"application/pdf".equals(type)
                && !"image/png".equals(type)
                && !"image/jpeg".equals(type)
                && !"text/plain".equals(type)) {

            throw new ResponseStatusException(
                    HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                    "Invoice extraction supports PDF, PNG, JPEG and TXT"
            );
        }
    }

    private String extractPdfText(Path pdfPath) throws IOException {

        StringBuilder result = new StringBuilder();

        try (PDDocument pdf = Loader.loadPDF(pdfPath.toFile())) {

            PDFTextStripper stripper = new PDFTextStripper();
            PDFRenderer renderer = new PDFRenderer(pdf);

            for (int page = 0; page < pdf.getNumberOfPages(); page++) {

                stripper.setStartPage(page + 1);
                stripper.setEndPage(page + 1);

                String pageText = stripper.getText(pdf).strip();

                if (pageText.isBlank()) {
                    pageText = extractScannedPage(renderer, page);
                }

                if (!pageText.isBlank()) {
                    if (!result.isEmpty()) {
                        result.append(System.lineSeparator())
                                .append(System.lineSeparator());
                    }
                    result.append(pageText);
                }
            }
        }

        return result.toString();
    }

    private String extractScannedPage(
            PDFRenderer renderer,
            int pageIndex) throws IOException {

        BufferedImage image = renderer.renderImageWithDPI(
                pageIndex,
                pdfRenderDpi,
                ImageType.RGB
        );

        Path temporaryImage = Files.createTempFile(
                "fixforward-invoice-page-",
                ".png"
        );

        try {
            if (!ImageIO.write(image, "png", temporaryImage.toFile())) {
                throw new IOException("PDF page PNG rendering failed");
            }

            return ocrService.extractText(temporaryImage);

        } finally {
            deleteTemporaryFile(temporaryImage);
        }
    }

    private void deleteTemporaryFile(Path path) {
        if (path == null) return;

        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
            // Best-effort temporary file cleanup.
        }
    }
}