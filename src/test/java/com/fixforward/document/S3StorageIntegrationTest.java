package com.fixforward.document;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;

import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;

@SpringBootTest
@EnabledIfSystemProperty(
        named = "s3.integration.enabled",
        matches = "true"
)
class S3StorageIntegrationTest {

    private final S3Client s3Client;

    @Value("${storage.s3.bucket}")
    private String bucket;

    @Autowired
    S3StorageIntegrationTest(S3Client s3Client) {
        this.s3Client = s3Client;
    }

    @Test
    void shouldUploadDownloadAndDeleteObject() throws Exception {

        String objectKey =
                "integration-tests/" + UUID.randomUUID() + ".txt";

        String originalContent =
                "FixForward Java S3 integration test";

        System.out.println("Test object key: " + objectKey);

        // 1. Upload
        s3Client.putObject(
                PutObjectRequest.builder()
                        .bucket(bucket)
                        .key(objectKey)
                        .contentType("text/plain")
                        .build(),
                RequestBody.fromString(
                        originalContent,
                        StandardCharsets.UTF_8
                )
        );

        System.out.println("UPLOAD_OK");

        // 2. Download
        String downloadedContent;

        try (ResponseInputStream<GetObjectResponse> response =
                     s3Client.getObject(
                             GetObjectRequest.builder()
                                     .bucket(bucket)
                                     .key(objectKey)
                                     .build()
                     )) {

            downloadedContent = new String(
                    response.readAllBytes(),
                    StandardCharsets.UTF_8
            );
        }

        assertEquals(originalContent, downloadedContent);

        System.out.println("DOWNLOAD_OK");

        // 3. Delete
        s3Client.deleteObject(
                DeleteObjectRequest.builder()
                        .bucket(bucket)
                        .key(objectKey)
                        .build()
        );

        System.out.println("DELETE_OK");

        // 4. Verify deletion
        assertFalse(objectExists(objectKey));

        System.out.println("DELETE_VERIFICATION_OK");
    }

    private boolean objectExists(String objectKey) {

        try {
            s3Client.headObject(
                    HeadObjectRequest.builder()
                            .bucket(bucket)
                            .key(objectKey)
                            .build()
            );

            return true;

        } catch (S3Exception exception) {

            if (exception.statusCode() == 404) {
                return false;
            }

            throw exception;
        }
    }
}