# K3.15 - Document Service Postman API Testing

## What is included

- `collections/FixForward-Document-Service-K3.15.postman_collection.json` - import into Postman.
- `environments/FixForward-Document-Service-Local.postman_environment.json` - import and select this environment.
- `fixtures/` - synthetic invoice, warranty, and invalid-upload test files.
- `evidence/K3.15-test-evidence-template.md` - record observed test results.

## Verified API routes

| Purpose | Method and route | Expected success |
|---|---|---:|
| Health | `GET /actuator/health` | 200 |
| Upload | `POST /api/v1/documents` (`file`, `documentType`, optional `productId`) | 201 |
| Metadata | `GET /api/v1/documents/{documentId}` | 200 |
| Download | `GET /api/v1/documents/{documentId}/download` | 200 |
| Invoice OCR | `POST /api/v1/documents/{documentId}/extract-text` | 200 |
| Warranty OCR | `POST /api/v1/documents/{documentId}/extract-warranty-text` | 200 |
| AI structured extraction | `POST /api/v1/documents/{documentId}/extract-structured` | 200 |
| Customer confirmation | `POST /api/v1/documents/{documentId}/confirm-extraction` | 200 |

The collection also checks unauthenticated access (401), unknown and other-owner resources (404), unsupported file type and invalid file signature (400), invalid confirmation fields (400), repeated confirmation (409), and a PDF over the configured size limit (413). The other-owner request is conditional on `otherUserJwt` being set.

## Prerequisites

1. Run PostgreSQL and MinIO/S3-compatible storage used by Document Service.
2. Start Document Service and verify `/actuator/health`. `application.properties` does not set `server.port`; Spring Boot's default is 8080 unless your run configuration or environment overrides it. Change `baseUrl` in the imported Postman environment if your service uses a different port.
3. For OCR from the supplied `.txt` files, the service reads the text content directly. PDF/image OCR additionally depends on the configured Tesseract executable.
4. Start AI Service for the two `extract-structured` requests. Document Service's local configuration uses `AI_SERVICE_BASE_URL` (default `http://localhost:8084`) and `AI_SERVICE_SHARED_TOKEN`.
5. Obtain a valid customer JWT from the Identity Service test login flow. The JWT must be signed with the key configured for Document Service and contain a UUID `userId` claim. Do not paste the token into source files or commit it.

## Import and configure Postman

1. Import the collection JSON and the environment JSON.
2. Select `FixForward Document Service - Local (K3.15)` as the active environment.
3. Set the `jwt` environment variable to a valid test customer's JWT. Keep it local and secret.
4. Set `baseUrl` if Document Service is not listening at `http://localhost:8080`.
5. Optionally set `otherUserJwt` to a JWT for a second test customer to execute the cross-owner 404 test.

## Execution order

1. Run **00 - Health and Authentication**. The health endpoint should return 200.
2. Run **01 - Invoice Upload and Retrieval**. For the upload request, choose `fixtures/sample-invoice.txt`. The collection stores the returned ID in `invoiceDocumentId`; metadata and download then use it.
3. Run the missing-JWT check in **04 - Authorization and Validation**; it should return 401.
4. Run **02 - Invoice OCR, AI Extraction and Confirmation** in order. OCR should contain `FF-K3-15-INVOICE-001`. Structured extraction requires AI Service and must reach `AWAITING_CONFIRMATION`. Run the invalid confirmation before the valid confirmation. Then run successful confirmation, repeat confirmation (409), and metadata after confirmation (CONFIRMED).
5. Run **03 - Warranty Upload, OCR, AI Extraction and Confirmation** in order. Select `fixtures/sample-warranty.txt` for upload. AI extraction requires AI Service.
6. Complete the remaining requests in **04 - Authorization and Validation**. Select the corresponding fixture file on each upload request. Run the other-owner test only after setting `otherUserJwt`. The oversize PDF fixture is 25 MiB + 1 byte.

Postman does not automatically attach local files from the collection. Open each upload request, select the file named in its description, and then send it.

## Configured file-size limits

- PDF: 25 MiB (26,214,400 bytes)
- PNG/JPEG: 15 MiB (15,728,640 bytes)
- MP4: 100 MiB (104,857,600 bytes)
- TXT: 5 MiB (5,242,880 bytes)

The Spring multipart request ceiling is 105 MB.

## Safety and test-data rules

- All files in `fixtures/` are synthetic, not real customer documents.
- Never commit JWTs, account passwords, `JWT_SECRET`, `AI_SERVICE_SHARED_TOKEN`, S3 credentials, or real customer documents.
- Do not include bearer-token headers in screenshots or exported evidence.
- This is an API test collection; an HTTP 200 from health is not proof that AI Service or storage is ready.
