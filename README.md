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


<!-- K3.13 CUSTOMER CONFIRMATION -->
## K3.13 Customer confirmation of extracted information

### Endpoint

`POST /api/v1/documents/{documentId}/confirm-extraction`

Allows an authenticated customer to review, correct and confirm structured information extracted from an invoice or warranty document.

### Authentication and ownership

- Requires an authenticated customer JWT.
- Document ownership is derived from the verified JWT `userId` claim.
- The request body cannot supply or override the owner ID.
- Documents are loaded using both document ID and authenticated owner ID.
- A document belonging to another customer returns 404.

### Preconditions

- Supported types: `INVOICE` and `WARRANTY`.
- Extraction status must be `AWAITING_CONFIRMATION`.
- Structured AI extraction must exist.
- Successful confirmation changes the status to `CONFIRMED`.
- Repeated or competing confirmations are rejected.

### Customer-approved fields

The request contains a `fields` object with twelve fields:

| Field | Type |
|---|---|
| brand | String |
| productCategory | String |
| modelNumber | String |
| serialNumber | String |
| purchaseDate | ISO date string |
| purchasePrice | Decimal string |
| currency | Three-letter uppercase code |
| warrantyPeriodMonths | Integer |
| warrantyStartDate | ISO date string |
| warrantyEndDate | ISO date string |
| coverageDetails | String |
| exclusions | String |

### Validation rules

- Dates must use ISO `yyyy-MM-dd` format.
- Purchase price must be a valid non-negative decimal.
- Currency must contain exactly three uppercase letters.
- A supplied warranty period must be positive.
- Warranty end date cannot precede warranty start date when both are supplied.
- Leading and trailing whitespace is removed.
- Blank optional strings are normalized to null.
- Partial confirmation is supported. Every field is currently nullable, and no minimum number of populated fields is enforced.
- Customer corrections are validated independently of AI confidence and OCR evidence.

### Persistence and integrity

- Customer-approved values are stored separately in `confirmed_extraction_json`.
- The confirmation timestamp is stored in `confirmed_at`.
- Confirmation data and extraction status are updated atomically.
- `updated_at` is set to the confirmation timestamp.
- Original OCR text and AI structured extraction JSON are preserved.
- A database constraint requires the confirmation payload and timestamp to be both present or both absent.
- The repository checks document ID, owner ID, expected extraction state and absence of previous confirmation.

### Successful response

Returns `200 OK` with:

- `documentId`
- `documentType`
- `extractionStatus`
- `confirmedAt`
- `fields` containing customer-approved values

The successful extraction status is `CONFIRMED`.

### HTTP error responses

| Status | Meaning |
|---|---|
| 400 | Invalid fields or unsupported document type |
| 401 | Missing authentication or invalid JWT user identity |
| 404 | Document does not exist or does not belong to the authenticated customer |
| 409 | Document is not awaiting confirmation, AI extraction is unavailable, or confirmation was already completed |
| 500 | Unexpected confirmation serialization failure |

### Integration boundary

K3.13 implements customer confirmation and persistence in Document Service. Propagation of confirmed information into Product Passport remains a separate integration responsibility and must follow the agreed Product Service API contract.
