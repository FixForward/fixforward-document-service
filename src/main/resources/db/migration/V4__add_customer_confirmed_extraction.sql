ALTER TABLE documents
    ADD COLUMN confirmed_extraction_json TEXT,
    ADD COLUMN confirmed_at TIMESTAMP;

ALTER TABLE documents
    ADD CONSTRAINT chk_documents_confirmation_payload_timestamp
    CHECK (
        (confirmed_extraction_json IS NULL AND confirmed_at IS NULL)
        OR
        (confirmed_extraction_json IS NOT NULL AND confirmed_at IS NOT NULL)
    );
