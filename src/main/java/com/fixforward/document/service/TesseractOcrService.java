package com.fixforward.document.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class TesseractOcrService {

    private final String executablePath;
    private final String language;
    private final int engineMode;
    private final int pageSegmentationMode;
    private final long timeoutSeconds;

    public TesseractOcrService(
            @Value("${fixforward.ocr.executable-path}") String executablePath,
            @Value("${fixforward.ocr.language:eng}") String language,
            @Value("${fixforward.ocr.engine-mode:1}") int engineMode,
            @Value("${fixforward.ocr.page-segmentation-mode:3}") int pageSegmentationMode,
            @Value("${fixforward.ocr.timeout-seconds:60}") long timeoutSeconds) {

        if (executablePath == null || executablePath.isBlank()) {
            throw new IllegalArgumentException(
                    "Tesseract executable path is required");
        }

        if (language == null || language.isBlank()) {
            throw new IllegalArgumentException(
                    "OCR language is required");
        }

        if (engineMode < 0 || engineMode > 3) {
            throw new IllegalArgumentException(
                    "Tesseract engine mode must be between 0 and 3");
        }

        if (pageSegmentationMode < 0 || pageSegmentationMode > 13) {
            throw new IllegalArgumentException(
                    "Page segmentation mode must be between 0 and 13");
        }

        if (timeoutSeconds < 1) {
            throw new IllegalArgumentException(
                    "OCR timeout must be at least one second");
        }

        this.executablePath = executablePath;
        this.language = language;
        this.engineMode = engineMode;
        this.pageSegmentationMode = pageSegmentationMode;
        this.timeoutSeconds = timeoutSeconds;
    }

    public String extractText(Path imagePath) {

        validateImage(imagePath);

        Path workspace = null;

        try {
            workspace = Files.createTempDirectory("fixforward-ocr-");

            Path outputBase = workspace.resolve("ocr-result");
            Path outputFile = workspace.resolve("ocr-result.txt");
            Path diagnosticFile = workspace.resolve("tesseract.log");

            List<String> command = List.of(
                    executablePath,
                    imagePath.toAbsolutePath().normalize().toString(),
                    outputBase.toString(),
                    "-l", language,
                    "--oem", Integer.toString(engineMode),
                    "--psm", Integer.toString(pageSegmentationMode)
            );

            ProcessBuilder processBuilder = new ProcessBuilder(command);

            processBuilder.redirectErrorStream(true);
            processBuilder.redirectOutput(diagnosticFile.toFile());

            Process process = processBuilder.start();

            boolean completed = process.waitFor(
                    timeoutSeconds,
                    TimeUnit.SECONDS
            );

            if (!completed) {
                process.destroyForcibly();

                throw new OcrProcessingException(
                        "Tesseract OCR exceeded the configured timeout of "
                                + timeoutSeconds + " seconds");
            }

            String diagnostics = Files.exists(diagnosticFile)
                    ? Files.readString(
                            diagnosticFile,
                            StandardCharsets.UTF_8
                    )
                    : "";

            if (process.exitValue() != 0) {
                throw new OcrProcessingException(
                        "Tesseract OCR failed with exit code "
                                + process.exitValue()
                                + (diagnostics.isBlank()
                                    ? ""
                                    : ". Details: " + diagnostics.strip())
                );
            }

            if (!Files.isRegularFile(outputFile)) {
                throw new OcrProcessingException(
                        "Tesseract completed without producing a text file");
            }

            return Files.readString(
                    outputFile,
                    StandardCharsets.UTF_8
            ).strip();

        } catch (InterruptedException exception) {

            Thread.currentThread().interrupt();

            throw new OcrProcessingException(
                    "Tesseract OCR was interrupted",
                    exception
            );

        } catch (IOException exception) {

            throw new OcrProcessingException(
                    "Unable to execute Tesseract. Verify its executable path "
                            + "and operating-system permissions.",
                    exception
            );

        } finally {
            cleanup(workspace);
        }
    }

    private void validateImage(Path imagePath) {

        if (imagePath == null || !Files.isRegularFile(imagePath)
                || !Files.isReadable(imagePath)) {
            throw new IllegalArgumentException(
                    "A readable image file is required");
        }

        String fileName = imagePath.getFileName()
                .toString()
                .toLowerCase(Locale.ROOT);

        if (!(fileName.endsWith(".png")
                || fileName.endsWith(".jpg")
                || fileName.endsWith(".jpeg"))) {

            throw new IllegalArgumentException(
                    "OCR currently supports PNG and JPEG images only");
        }
    }

    private void cleanup(Path workspace) {

        if (workspace == null || !Files.exists(workspace)) {
            return;
        }

        try (Stream<Path> paths = Files.walk(workspace)) {
            paths.sorted((first, second) ->
                    second.compareTo(first))
                    .forEach(path -> {
                        try {
                            Files.deleteIfExists(path);
                        } catch (IOException ignored) {
                            // Best-effort temporary-file cleanup.
                        }
                    });
        } catch (IOException ignored) {
            // Best-effort temporary-directory cleanup.
        }
    }
}