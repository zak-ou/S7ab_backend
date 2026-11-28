# Listing management

The listing module reuses `Listing` and `ListingImage`. A listing belongs to one user account, including users who have yet to create a roommate profile. `OFFER` offers accommodation. `LOOKING_FOR_ROOMMATE` seeks a roommate or shared accommodation. Prices are monthly amounts in Moroccan dirhams.

```mermaid
erDiagram
    users ||--o{ listings : owns
    listings ||--o{ listing_images : contains

    users {
        UUID id PK
        VARCHAR status
    }
    listings {
        UUID id PK
        UUID owner_id FK
        VARCHAR title
        TEXT description
        VARCHAR listing_type
        VARCHAR city
        VARCHAR neighborhood
        NUMERIC monthly_budget
        VARCHAR gender_preference
        TEXT lifestyle_preferences
        BOOLEAN pets_allowed
        DATE available_from
        VARCHAR status
        TIMESTAMP created_at
        TIMESTAMP updated_at
    }
    listing_images {
        UUID id PK
        UUID listing_id FK
        VARCHAR storage_key
        INTEGER display_order
        TIMESTAMP created_at
    }
```

Flyway migration V6 maps the legacy status values `PUBLISHED` to `ACTIVE` and `ARCHIVED` to `CLOSED`. It validates the new status set, excludes non-finite budgets, and adds indexes for status with budget, type with budget, and recent listings. V2 already provides the ownership foreign keys, the listing image display-order constraint, the owner index, and the city/status/budget index.

## API

Paths below start with `/api/v1`. For authenticated calls, include `Authorization: Bearer <access-token>`.

| Method and path | Access | Result |
| --- | --- | --- |
| `POST /listings` | JWT | Creates a draft and returns `201` with a location |
| `GET /listings` | Public | Returns a filtered page of active listings |
| `GET /listings/{id}` | Public for active listings, owner for other states | Returns listing details and ordered image URLs |
| `PUT /listings/{id}` | Owner | Replaces editable fields and returns `200` |
| `PATCH /listings/{id}/status` | Owner | Changes state and returns `200` |
| `DELETE /listings/{id}` | Owner | Deletes the listing and its images, returning `204`. Listings with conversations return `409` so the history stays available. |
| `POST /listings/{id}/images` | Owner | Uploads one image from the multipart field `file`, returning `201` |
| `GET /listings/{id}/images/{imageId}` | Same visibility as the listing | Streams the image with its actual content type |
| `DELETE /listings/{id}/images/{imageId}` | Owner | Deletes an image, returning `204` |
| `GET /users/me/listings` | JWT | Lists the caller's listings in every state |

### Create and publish

Send this JSON to `POST /api/v1/listings`. PUT uses the same body.

```json
{
  "title": "Room near campus",
  "description": "Furnished room in a quiet apartment.",
  "listingType": "OFFER",
  "city": "Rabat",
  "neighborhood": "Agdal",
  "monthlyBudget": 1800.50,
  "genderPreference": "ANY",
  "petsAllowed": false,
  "availableFrom": "2027-01-15"
}
```

A response includes those fields plus `id`, `ownerId`, `status`, timestamps, and `images`. The gender preferences are `ANY`, `WOMAN`, `MAN`, `NON_BINARY`, and `OTHER`. Title and description are required, with limits of 160 and 4,000 characters. The positive budget allows at most two decimal places and ten integer digits. Neighborhood and lifestyle preferences are optional. An omitted `petsAllowed` defaults to false on both create and replacement.

Send `{"status":"ACTIVE"}` to the status endpoint to publish. The allowed transitions are:

- `DRAFT` → `ACTIVE` or `CLOSED`
- `ACTIVE` → `PAUSED` or `CLOSED`
- `PAUSED` → `ACTIVE` or `CLOSED`
- `CLOSED` is terminal. Sending the current status is idempotent. Other transitions return `409`.

### Search with pagination

```http
GET /api/v1/listings?city=Rabat&neighborhood=Agdal&listingType=OFFER&minBudget=1500&maxBudget=2500&availableFrom=2027-02-01&page=0&size=10&sort=monthlyBudget,asc
```

City and neighborhood are exact, case-sensitive matches. Budget bounds are inclusive. `availableFrom` includes listings available on or before the requested date. Pagination starts at page zero and defaults to 20 results, with a maximum size of 100. Accepted sort fields are `createdAt`, `monthlyBudget`, `availableFrom`, and `title`, followed by `asc` or `desc`. The default is `createdAt,desc`, with listing ID as a stable tie-breaker. The response includes `items`, `page`, `size`, `totalElements`, and `totalPages`. The owner endpoint accepts the same pagination and sort options. See [advanced search and matching](search-and-matching.md) for the dedicated search route, private status filters, and the optional structured listing lifestyle.

### Upload and retrieve an image

In Postman, select **form-data**, add the `file` key of type **File**, and send it to `POST /api/v1/listings/{id}/images` with the owner's bearer token. The response contains `id`, `displayOrder`, `createdAt`, and `url`. Fetch that URL to retrieve the image. A non-active listing's image requires its owner's JWT.

## Storage

`ListingImageStorage` defines store, read, and delete operations. The current adapter stores files outside the public static directories. A future adapter can use an S3-compatible private bucket. PostgreSQL stores the generated key, display order, and metadata. Uploads are decoded and re-encoded as JPEG or PNG to verify the format and discard metadata. The uploaded filename and declared content type do not determine the stored path. Files are limited to 12 megapixels and 6,000 pixels per side, and to the configured byte size before and after normalization.

| Variable | Default |
| --- | --- |
| `LISTING_MAX_IMAGES` | 10 per listing, configurable from 1 through 50 |
| `LISTING_IMAGE_MAX_SIZE` | `5MB` per file, configurable up to `20MB` |
| `LISTING_MULTIPART_MAX_SIZE` | `6MB` for the full request. Leave room above the file limit for multipart overhead. |
| `LISTING_IMAGE_STORAGE_ROOT` | `./var/listing-images` for native runs. Compose mounts the named `listing_images` volume at `/app/listing-images`. |

An upload locks the listing row so concurrent requests respect the image limit and ordering. The service removes newly written files after a rolled-back database operation and deletes existing files only after the database commit. A process crash or failed disk cleanup can leave orphan files. There is no automatic orphan reconciliation in this phase. The local adapter requires a shared or external storage solution before running multiple replicas.

## Ownership and privacy

The service uses the UUID in the verified JWT and checks that the account is active. Writes have no owner field. A listing must belong to the caller before a write can proceed. Missing or inaccessible listings and images return `404` to callers who cannot access them. The public API shows only active listings of active accounts. Public responses expose the owner's public UUID and no account fields such as their email, phone, password hash, or verification details.
