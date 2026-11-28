# S7hab.ma MVP database

Flyway owns the schema. Hibernate uses `ddl-auto: validate` and checks the JPA mappings at startup. `V1__initialize_schema.sql` is the baseline already applied by the initialized backend. `V2__initial_schema.sql` introduces the MVP tables. A fresh database applies V1 and V2 in order. V3 and V4 add the authentication roles and refresh-token table described in the [authentication guide](authentication.md).

## Entity relationships

| Java entity | Table | Responsibility |
| --- | --- | --- |
| `user.User` | `users` | Stores account identity, contact information, password hash, status, and audit timestamps. |
| `user.Role` | `roles` | Stores a unique role name. A user can have zero or more roles, and a role can be shared by many users. |
| `listing.Listing` | `listings` | Stores a room offer or roommate search. Each listing belongs to one user. A user can own multiple listings. |
| `listing.ListingImage` | `listing_images` | Stores an image key and display position. Each image belongs to one listing. |
| `verification.VerificationDocument` | `verification_documents` | Stores a private document storage key and review metadata. Each submission belongs to one user. |

`user_roles` is the join table for the JPA many-to-many association. Its composite primary key prevents duplicate assignments. Associations are unidirectional and lazy. The entities suppress associations, the password hash, and storage keys in JSON. API endpoints should define explicit response DTOs when they are introduced.

## ER diagram

```mermaid
erDiagram
    users ||--o{ user_roles : has
    roles ||--o{ user_roles : grants
    users ||--o{ listings : owns
    listings ||--o{ listing_images : contains
    users ||--o{ verification_documents : submits

    users {
        UUID id PK
        VARCHAR first_name
        VARCHAR last_name
        VARCHAR email UK
        VARCHAR password_hash
        VARCHAR phone_number
        VARCHAR gender
        VARCHAR status
        TIMESTAMP created_at
        TIMESTAMP updated_at
    }
    roles {
        UUID id PK
        VARCHAR name UK
    }
    user_roles {
        UUID user_id PK, FK
        UUID role_id PK, FK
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
        UUID listing_id FK "unique with display_order"
        VARCHAR storage_key
        INTEGER display_order "unique within listing"
        TIMESTAMP created_at
    }
    verification_documents {
        UUID id PK
        UUID user_id FK
        VARCHAR document_type
        VARCHAR storage_key
        VARCHAR status
        TIMESTAMP submitted_at
        TIMESTAMP reviewed_at
    }
```

## Constraints and assumptions

- JPA generates UUIDs for all five entities. Every foreign key and scalar column is required except the user phone and gender, listing neighborhood and lifestyle preferences, and the document review timestamp.
- User emails are trimmed and lowercased on entity creation. The database enforces this form and uniqueness. Passwords are represented by a hash field. Role names are unique and case-sensitive.
- New users are `ACTIVE`. Account status also permits `SUSPENDED` and `DEACTIVATED`. Gender values are `WOMAN`, `MAN`, `NON_BINARY`, and `OTHER`. Listing gender preference also supports `ANY`.
- A listing is an `OFFER` or `LOOKING_FOR_ROOMMATE`. New listings are `DRAFT`. V6 maps earlier `PUBLISHED` and `ARCHIVED` records to `ACTIVE` and `CLOSED`. The current states are `DRAFT`, `ACTIVE`, `PAUSED`, and `CLOSED`. See the [listing management guide](listing-management.md) for lifecycle and storage details. Monthly budget is a positive `NUMERIC(12,2)` mapped to `BigDecimal`. The MVP assumes Moroccan dirhams (MAD). Listing availability is a PostgreSQL `DATE` mapped to `LocalDate`.
- Listing images use unique, zero-based display positions within a listing. Image and verification document contents live in object storage. The database holds storage keys.
- Verification starts at `PENDING` with a null review time. `APPROVED` and `REJECTED` require a review time at or after submission. Document type remains a string while the allowed document types are being defined.
- Deleting a listing cascades to its image rows. Deleting a user cascades to their role assignments. Users with listings or verification documents and roles still assigned to users are protected by their foreign keys. Object deletion and document retention need their own workflow.
- Audit and review columns use `TIMESTAMP(6) WITHOUT TIME ZONE` mapped to `LocalDateTime`. JPA populates creation and update timestamps when writing entities. Use a consistent application timezone across environments. Direct SQL writes provide and maintain their own timestamps.
- City and neighborhood are text. City filtering currently assumes exact, consistently spelled values. A city catalogue, structured lifestyle preferences and status transition rules remain product decisions.

## Indexes

| Index | Supports |
| --- | --- |
| `ix_listings_city_status_budget` on `(city, status, monthly_budget)` | Equality filters on city and status followed by a budget range or budget ordering. |
| `ix_listings_owner` on `(owner_id)` | Finds listings for a user and supports the ownership foreign key. |
| `ix_verification_documents_user` on `(user_id)` | Finds a user's document submissions and supports the ownership foreign key. |
| `ix_user_roles_role` on `(role_id)` | Finds assignments by role. The join table primary key already supports lookups by user. |
| Unique index behind `uq_listing_images_order` | Covers listing image lookup in display order. |
| Unique indexes behind `uq_users_email` and `uq_roles_name` | Look up users by canonical email and roles by exact name. |

## Verification

Run `mvn clean verify` to apply the migrations and exercise the JPA mappings and constraints using the existing test suite. Tests default to a fresh in-memory H2 database. To run the same suite on a disposable PostgreSQL database, set `S7HAB_TEST_DB_URL`, `S7HAB_TEST_DB_USER`, and `S7HAB_TEST_DB_PASSWORD` for the Maven process. Flyway applies the migrations to the test database on startup.
