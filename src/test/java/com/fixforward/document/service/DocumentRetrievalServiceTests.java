package com.fixforward.document.service;

import com.fixforward.document.entity.Document;
import com.fixforward.document.repository.DocumentRepository;
import com.fixforward.document.enums.DocumentType;
import com.fixforward.document.enums.UploadStatus;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DocumentRetrievalServiceTests {
    @Mock
    private DocumentRepository documentRepository;

    @Mock
    private DocumentStorageService documentStorageService;

    @InjectMocks
    private DocumentRetrievalService service;

    @Test
    void listsOnlyDocumentsReturnedForAuthenticatedOwner() {
        UUID ownerId = UUID.randomUUID();
        Document first = org.mockito.Mockito.mock(Document.class);
        Document second = org.mockito.Mockito.mock(Document.class);
        when(documentRepository.findAllByOwnerIdOrderByCreatedAtDesc(ownerId))
                .thenReturn(List.of(first, second));

        List<Document> result = service.getDocuments(ownerId);

        assertThat(result).containsExactly(first, second);
        verify(documentRepository).findAllByOwnerIdOrderByCreatedAtDesc(ownerId);
    }
    @Test
    void issuesFiveMinutePreviewOnlyForCompletedRepairPhotosAndVideos() {
        UUID documentId = UUID.randomUUID();
        Document document = org.mockito.Mockito.mock(Document.class);
        when(documentRepository.findById(documentId)).thenReturn(java.util.Optional.of(document));
        when(document.getDocumentType()).thenReturn(DocumentType.REPAIR_PHOTO);
        when(document.getUploadStatus()).thenReturn(UploadStatus.COMPLETED);
        when(document.getStorageKey()).thenReturn("private/repair-photo.jpg");
        when(document.getId()).thenReturn(documentId);
        when(document.getOriginalFileName()).thenReturn("repair-photo.jpg");
        when(document.getContentType()).thenReturn("image/jpeg");
        when(document.getFileSize()).thenReturn(1234L);
        when(documentStorageService.createPresignedDownloadUrl(
                "private/repair-photo.jpg", Duration.ofMinutes(5)))
                .thenReturn("https://storage.example.test/signed-preview");

        var preview = service.getProviderPreview(documentId);

        assertThat(preview.documentId()).isEqualTo(documentId);
        assertThat(preview.previewUrl()).isEqualTo("https://storage.example.test/signed-preview");
        assertThat(preview.expiresAt()).isAfter(Instant.now());
        assertThat(preview.expiresAt()).isBefore(Instant.now().plus(Duration.ofMinutes(6)));
        verify(documentStorageService).createPresignedDownloadUrl(
                "private/repair-photo.jpg", Duration.ofMinutes(5));
    }

    @Test
    void rejectsNonRepairDocumentsFromProviderPreview() {
        UUID documentId = UUID.randomUUID();
        Document document = org.mockito.Mockito.mock(Document.class);
        when(documentRepository.findById(documentId)).thenReturn(java.util.Optional.of(document));
        when(document.getDocumentType()).thenReturn(DocumentType.WARRANTY);

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.getProviderPreview(documentId))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(exception -> ((ResponseStatusException) exception).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void rejectsIncompleteRepairAttachmentFromProviderPreview() {
        UUID documentId = UUID.randomUUID();
        Document document = org.mockito.Mockito.mock(Document.class);
        when(documentRepository.findById(documentId)).thenReturn(java.util.Optional.of(document));
        when(document.getDocumentType()).thenReturn(DocumentType.REPAIR_PHOTO);
        when(document.getUploadStatus()).thenReturn(UploadStatus.PENDING);

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.getProviderPreview(documentId))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(exception -> ((ResponseStatusException) exception).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);
    }

}
