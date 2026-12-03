package com.fixforward.document.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.fixforward.document.entity.Document;

public interface DocumentRepository
        extends JpaRepository<Document, UUID> {

    Optional<Document> findByIdAndOwnerId(
            UUID documentId,
            UUID ownerId
    );
}