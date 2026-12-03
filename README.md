# fixforward-document-service
Document management microservice for FixForward, responsible for document metadata, private file storage, upload and download APIs, file validation, document authorization, OCR coordination and AI-assisted document extraction workflows.

<!-- K3.12 AI DOCUMENT EXTRACTION -->
## K3.12 AI-assisted invoice and warranty extraction

- Customer endpoint: `POST /api/v1/documents/{documentId}/extract-structured`.
- Document Service derives the owner ID from the authenticated customer JWT and loads the document by `(documentId, ownerId)` before any AI call.
- Only completed INVOICE/WARRANTY uploads with completed, non-blank OCR text can be submitted.
- Internal request: `POST /api/v1/document-extractions` on AI Service with `documentId`, `documentType`, and stored `extractedText`.
- Local-development service authentication: `X-Service-Token` via `AI_SERVICE_SHARED_TOKEN`; this is not the production service-to-service authentication contract. The customer JWT is never forwarded.
- The AI response is checked again for ID/type/schema, confidence, formats, and evidence grounded in the original OCR text.
- Valid results are stored in `documents.structured_extraction_json`; original `extracted_text` is retained and `extraction_status` becomes `AWAITING_CONFIRMATION` only after persistence.
- Provider failures or invalid responses do not persist partial structured data. AI output is not verified Product Passport information; customer confirmation is a separate follow-on task (K3.13 in the Individual Development Plan; K3.15 in the project roadmap).
