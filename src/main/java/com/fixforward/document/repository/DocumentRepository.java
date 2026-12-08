package com.fixforward.document.repository;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.fixforward.document.entity.Document;
import com.fixforward.document.enums.ExtractionStatus;

public interface DocumentRepository extends JpaRepository<Document, UUID> {

    List<Document> findAllByOwnerIdOrderByCreatedAtDesc(UUID ownerId);

    Optional<Document> findByIdAndOwnerId(
            UUID documentId,
            UUID ownerId);

    /**
     * Atomically confirms a document only while it remains
     * owner-scoped, awaiting confirmation and unconfirmed.
     *
     * Returns 1 when this request wins the confirmation transition.
     * Returns 0 when the state changed or another request won.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Document d
               SET d.confirmedExtractionJson = :confirmedJson,
                   d.confirmedAt = :confirmedAt,
                   d.extractionStatus = :confirmedStatus,
                   d.updatedAt = :confirmedAt
             WHERE d.id = :documentId
               AND d.ownerId = :ownerId
               AND d.extractionStatus = :expectedStatus
               AND d.confirmedExtractionJson IS NULL
               AND d.confirmedAt IS NULL
            """)
    int confirmExtractionIfAwaitingConfirmation(
            @Param("documentId") UUID documentId,
            @Param("ownerId") UUID ownerId,
            @Param("confirmedJson") String confirmedJson,
            @Param("confirmedAt") LocalDateTime confirmedAt,
            @Param("expectedStatus") ExtractionStatus expectedStatus,
            @Param("confirmedStatus") ExtractionStatus confirmedStatus);
}