package com.fixforward.document.service;

import java.util.Locale;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
public class DocumentFileSizeValidationService {

    private final long pdfMaxBytes;
    private final long imageMaxBytes;
    private final long mp4MaxBytes;
    private final long textMaxBytes;

    public DocumentFileSizeValidationService(
            @Value("${fixforward.upload.max-size.pdf:26214400}") long pdfMaxBytes,
            @Value("${fixforward.upload.max-size.image:15728640}") long imageMaxBytes,
            @Value("${fixforward.upload.max-size.mp4:104857600}") long mp4MaxBytes,
            @Value("${fixforward.upload.max-size.txt:5242880}") long textMaxBytes) {

        this.pdfMaxBytes = pdfMaxBytes;
        this.imageMaxBytes = imageMaxBytes;
        this.mp4MaxBytes = mp4MaxBytes;
        this.textMaxBytes = textMaxBytes;
    }

    public void validate(MultipartFile file) {

        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Uploaded file must not be empty"
            );
        }

        String filename = file.getOriginalFilename();

        if (filename == null || filename.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Original file name is required"
            );
        }

        int extensionIndex = filename.lastIndexOf('.');

        if (extensionIndex < 0 || extensionIndex == filename.length() - 1) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "File extension is missing or unsupported"
            );
        }

        String extension = filename.substring(extensionIndex + 1)
                .toLowerCase(Locale.ROOT);

        long maximumBytes = switch (extension) {
            case "pdf" -> pdfMaxBytes;
            case "jpg", "jpeg", "png" -> imageMaxBytes;
            case "mp4" -> mp4MaxBytes;
            case "txt" -> textMaxBytes;
            default -> throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Unsupported file type"
            );
        };

        long actualBytes = file.getSize();

        if (actualBytes > maximumBytes) {
            throw new ResponseStatusException(
                    HttpStatus.PAYLOAD_TOO_LARGE,
                    "File exceeds the maximum permitted size for this file type"
            );
        }
    }
}