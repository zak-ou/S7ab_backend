# Profile and document verification

The verification module reuses `VerificationDocument` and the existing account and role model. A request belongs to one account and stores its document type, state, upload timestamp, and generated storage key. The private file stays outside PostgreSQL. A completed review records the administrator ID, review time, final decision, and rejection reason when applicable.

## Lifecycle

1. An active account uploads a JPEG or PNG under `STUDENT_CARD`, `INTERNSHIP_CONTRACT`, or `EMPLOYMENT_PROOF`. The resulting request is `PENDING`.
2. Each account can have one pending review across all types. A user-row lock and the unique pending slot protect this rule for concurrent submissions.
3. An active administrator reviews another user's pending request. An approval moves it to `APPROVED`. A rejection moves it to `REJECTED` and requires a trimmed reason of 10 to 500 characters. The row lock allows a single decision per request.
4. After rejection, the user can submit a fresh request, with a new ID and file. The prior decision remains in the history. An already approved type cannot be submitted again.

An identity document is outside the accepted types. The MVP records the document decision in the verification module. Public profile payloads continue to exclude verification documents, storage keys, and review history.

V9 preserves previously applied migrations. It adds the reviewer foreign key, rejection reason, media type, pending slot, and query indexes. Historical records keep their original timestamps and statuses. Unknown historical document types are exposed as `LEGACY_UNCLASSIFIED`; the original value is preserved in a database column. Pre-V9 rows have no trusted media type and are unavailable through the download endpoint. The migration leaves missing historical reviewer or reason fields empty.

```mermaid
sequenceDiagram
    participant User
    participant API as Verification API
    participant Store as Private file storage
    participant DB as PostgreSQL
    participant Admin
    User->>API: POST /verifications/documents
    API->>DB: Lock user and check pending requests
    API->>API: Validate MIME, extension, and decoded pixels
    API->>Store: Store normalized file under random name
    API->>DB: Save PENDING request and commit
    API-->>User: 201 with request metadata
    Admin->>API: GET /admin/verifications/{id}/document
    API->>DB: Verify active ADMIN role and locate request
    API->>Store: Read private document
    API-->>Admin: Non-cacheable attachment
    Admin->>API: PATCH approve or reject
    API->>DB: Lock request, record reviewer and final decision
    API-->>Admin: Decision and audit metadata
```

## REST API

All routes are under `/api/v1` and require a bearer JWT.

| Method and path | Access | Result |
| --- | --- | --- |
| `POST /verifications/documents` | Active user | `201` for a pending submission |
| `GET /verifications/me` | Active user | Paginated metadata for the caller's requests |
| `GET /verifications/me/{id}` | Request owner | Metadata for one request |
| `GET /admin/verifications` | Active ADMIN | Paginated review inbox, with optional `status` and `documentType` filters |
| `GET /admin/verifications/{id}/document` | Active ADMIN | Private attachment download |
| `PATCH /admin/verifications/{id}/approve` | Active ADMIN reviewing a different account | Final approval and audit metadata |
| `PATCH /admin/verifications/{id}/reject` | Active ADMIN reviewing a different account | Final rejection and audit metadata |

List responses accept zero-based `page` and `size` (default 20, maximum 100) and are ordered by submission time, with ID as the tie-breaker. A user accessing someone else's request receives `404`. A request with an active review in progress, an already approved type, or a second review attempt returns `409`. An administrator cannot review their own submission.

### Submit and review

```bash
curl -H "Authorization: Bearer <access-token>" \
  -F "documentType=STUDENT_CARD" \
  -F "file=@student-card.png;type=image/png" \
  http://localhost:8080/api/v1/verifications/documents
```

A successful upload returns `Location: /api/v1/verifications/me/{id}` and metadata such as:

```json
{
  "id": "40611745-a62b-4411-9168-7fcdb67c0138",
  "documentType": "STUDENT_CARD",
  "status": "PENDING",
  "submittedAt": "2026-11-28T12:00:00",
  "reviewedAt": null,
  "rejectionReason": null
}
```

An admin can list `GET /api/v1/admin/verifications?status=PENDING&documentType=STUDENT_CARD`, download the attachment, then send an empty `PATCH` to the approve route or a JSON body to reject:

```json
{"reason":"The expiration date is unreadable. Please upload a clearer scan."}
```

The administrative metadata includes the owner UUID, reviewer UUID, review timestamp and decision. `downloadable` indicates that the request has current file metadata. A missing file returns `404`.

## Private storage and retention

The storage abstraction supports the local adapter and can be replaced with a private object-storage adapter. Listing photos and verification documents have separate roots. In Docker, the verification volume is mounted at `/app/verification-documents` and is writable by the application user with directory mode `0700`. A native run defaults to Git-ignored `./var/verification-documents`. Set `VERIFICATION_DOCUMENT_STORAGE_ROOT` to change the native location. The application streams attachments only from the admin route with `Cache-Control: no-store`, `Content-Disposition: attachment`, and a verified content type. The directory has no static resource mapping.

Files must have a `.png`, `.jpg`, or `.jpeg` suffix with a matching MIME declaration and decoded content. The shared image decoder limits dimensions and re-encodes pixels to remove unnecessary image metadata. The stored name is a random UUID plus the detected extension. The original filename is discarded. Storage keys and file contents are excluded from JSON and application logs. The default document limit is `5MB`, configurable via `VERIFICATION_DOCUMENT_MAX_SIZE`. For larger files, raise the shared servlet multipart envelope `LISTING_MULTIPART_MAX_SIZE` (default `6MB`) above the selected file limit to allow for request overhead. The shared decoder caps the configurable file limit at `20MB`.

Current retention is manual. Review metadata remains for audit, including rejected requests. Files remain in private storage for authorized review and operations; there is no automatic expiry, deletion, or application-level encryption. Production deployments need an approved access, retention, and backup policy. Rollback cleanup removes newly written files when possible; a process crash or cleanup failure can leave files that require operator reconciliation.
