package com.fixforward.document.service;

import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
public class FileTypeValidationService {

    public void validate(MultipartFile file) {

        if (file == null || file.isEmpty()) {
            throw badRequest("Uploaded file must not be empty");
        }

        String filename = file.getOriginalFilename();

        if (filename == null || filename.isBlank()) {
            throw badRequest("Original file name is required");
        }

        int extensionIndex = filename.lastIndexOf('.');

        if (extensionIndex < 0 || extensionIndex == filename.length() - 1) {
            throw badRequest("File extension is missing or unsupported");
        }

        String extension = filename.substring(extensionIndex + 1)
                .toLowerCase(Locale.ROOT);

        String expectedContentType = switch (extension) {
            case "pdf" -> "application/pdf";
            case "jpg", "jpeg" -> "image/jpeg";
            case "png" -> "image/png";
            case "mp4" -> "video/mp4";
            case "txt" -> "text/plain";
            default -> throw badRequest("Unsupported file type");
        };

        String declaredContentType = file.getContentType();

        if (declaredContentType == null || declaredContentType.isBlank()) {
            throw badRequest("File content type is required");
        }

        declaredContentType = declaredContentType
                .split(";", 2)[0]
                .trim()
                .toLowerCase(Locale.ROOT);

        if (!expectedContentType.equals(declaredContentType)) {
            throw badRequest(
                    "File extension and content type do not match"
            );
        }

        try (InputStream input = file.getInputStream()) {

            byte[] header = input.readNBytes(12);

            boolean valid = switch (extension) {
                case "pdf" -> isPdf(header);
                case "jpg", "jpeg" -> isJpeg(header);
                case "png" -> isPng(header);
                case "mp4" -> isMp4(header);
                case "txt" -> isText(header);
                default -> false;
            };

            if (!valid) {
                throw badRequest(
                        "File content does not match the declared file type"
                );
            }

        } catch (IOException exception) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Unable to inspect uploaded file",
                    exception
            );
        }
    }

    private boolean isPdf(byte[] header) {
        return header.length >= 5
                && header[0] == '%'
                && header[1] == 'P'
                && header[2] == 'D'
                && header[3] == 'F'
                && header[4] == '-';
    }

    private boolean isJpeg(byte[] header) {
        return header.length >= 3
                && unsigned(header[0]) == 0xFF
                && unsigned(header[1]) == 0xD8
                && unsigned(header[2]) == 0xFF;
    }

    private boolean isPng(byte[] header) {

        byte[] signature = {
                (byte) 0x89, 0x50, 0x4E, 0x47,
                0x0D, 0x0A, 0x1A, 0x0A
        };

        if (header.length < signature.length) {
            return false;
        }

        for (int i = 0; i < signature.length; i++) {
            if (header[i] != signature[i]) {
                return false;
            }
        }

        return true;
    }

    private boolean isMp4(byte[] header) {
        return header.length >= 8
                && header[4] == 'f'
                && header[5] == 't'
                && header[6] == 'y'
                && header[7] == 'p';
    }

    private boolean isText(byte[] header) {

        if (header.length == 0) {
            return false;
        }

        for (byte value : header) {

            int character = unsigned(value);

            if (character == 0 || character == 0x7F) {
                return false;
            }

            if (character < 0x20
                    && character != '\t'
                    && character != '\n'
                    && character != '\r'
                    && character != '\f') {
                return false;
            }
        }

        return true;
    }

    private int unsigned(byte value) {
        return value & 0xFF;
    }

    private ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                message
        );
    }
}