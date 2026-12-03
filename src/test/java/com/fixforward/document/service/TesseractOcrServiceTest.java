package com.fixforward.document.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

class TesseractOcrServiceTest {

    @TempDir
    Path temporaryDirectory;

    @Test
    void missingImageIsRejected() {

        TesseractOcrService service = createService();

        assertThrows(
                IllegalArgumentException.class,
                () -> service.extractText(
                        temporaryDirectory.resolve("missing.png")
                )
        );
    }

    @Test
    void unsupportedPdfInputIsRejected() throws IOException {

        Path pdf = temporaryDirectory.resolve("document.pdf");
        Files.writeString(pdf, "%PDF-1.4");

        TesseractOcrService service = createService();

        assertThrows(
                IllegalArgumentException.class,
                () -> service.extractText(pdf)
        );
    }

    @Test
    @EnabledIfSystemProperty(
            named = "tesseract.integration.enabled",
            matches = "true"
    )
    void extractsTextFromGeneratedPngUsingInstalledTesseract()
            throws IOException {

        BufferedImage image = new BufferedImage(
                1600,
                300,
                BufferedImage.TYPE_INT_RGB
        );

        Graphics2D graphics = image.createGraphics();

        try {
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, image.getWidth(), image.getHeight());

            graphics.setColor(Color.BLACK);
            graphics.setFont(new Font(
                    "Arial",
                    Font.BOLD,
                    68
            ));

            graphics.drawString(
                    "FIXFORWARD OCR TEST 12345",
                    70,
                    180
            );
        } finally {
            graphics.dispose();
        }

        Path imageFile = temporaryDirectory.resolve(
                "fixforward-ocr-test.png"
        );

        ImageIO.write(image, "png", imageFile.toFile());

        String extractedText = createService().extractText(imageFile);

        String normalized = extractedText.toUpperCase(Locale.ROOT);

        assertTrue(
                normalized.contains("FIXFORWARD"),
                "OCR output should contain FIXFORWARD. Actual output: "
                        + extractedText
        );
    }

    private TesseractOcrService createService() {

        String executable = System.getProperty(
                "fixforward.ocr.test-executable",
                "C:/Program Files/Tesseract-OCR/tesseract.exe"
        );

        return new TesseractOcrService(
                executable,
                "eng",
                1,
                3,
                60
        );
    }
}