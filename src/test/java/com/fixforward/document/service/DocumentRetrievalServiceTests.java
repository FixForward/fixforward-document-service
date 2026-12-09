package com.fixforward.document.service;

import com.fixforward.document.entity.Document;
import com.fixforward.document.repository.DocumentRepository;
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
}
