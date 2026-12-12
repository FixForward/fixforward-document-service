package com.fixforward.document.service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import java.time.Duration;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

@Service
public class DocumentStorageService {

    private final S3Client s3Client;
    private final String bucket;
    private S3Presigner s3Presigner;

    @Autowired
    public void setS3Presigner(S3Presigner s3Presigner) {
        this.s3Presigner = s3Presigner;
    }

    public DocumentStorageService(
            S3Client s3Client,
            @Value("${storage.s3.bucket}") String bucket) {
        this.s3Client = s3Client;
        this.bucket = bucket;
    }

    public void upload(
            String storageKey,
            MultipartFile file,
            String contentType) throws IOException {

        Path temporaryFile = Files.createTempFile(
                "fixforward-document-",
                ".upload"
        );

        try {
            file.transferTo(temporaryFile.toFile());

            PutObjectRequest request = PutObjectRequest.builder()
                    .bucket(bucket)
                    .key(storageKey)
                    .contentType(contentType)
                    .build();

            s3Client.putObject(
                    request,
                    RequestBody.fromFile(temporaryFile)
            );

        } finally {
            Files.deleteIfExists(temporaryFile);
        }
    }

    public InputStream download(String storageKey) {

        GetObjectRequest request = GetObjectRequest.builder()
                .bucket(bucket)
                .key(storageKey)
                .build();

        return s3Client.getObject(request);
    }

    public String createPresignedDownloadUrl(String storageKey, Duration validity) {
        if (s3Presigner == null) throw new IllegalStateException("S3 presigner is not configured");
        GetObjectRequest getObjectRequest = GetObjectRequest.builder()
                .bucket(bucket).key(storageKey).responseContentDisposition("inline").build();
        GetObjectPresignRequest presignRequest = GetObjectPresignRequest.builder()
                .signatureDuration(validity).getObjectRequest(getObjectRequest).build();
        return s3Presigner.presignGetObject(presignRequest).url().toExternalForm();
    }

    public void delete(String storageKey) {

        DeleteObjectRequest request = DeleteObjectRequest.builder()
                .bucket(bucket)
                .key(storageKey)
                .build();

        s3Client.deleteObject(request);
    }
}