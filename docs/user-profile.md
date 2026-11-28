# User profile and roommate preferences

The user module separates account data, the public-facing profile, and private roommate preferences. First name, last name, email, and phone remain in `users`. The profile references that account. Roommate preferences complement the profile and are private to its owner.

Flyway migration `V5__create_user_profiles_and_roommate_preferences.sql` adds both tables. Each uses a UUID primary key and a unique, non-null foreign key to its parent. The indexes behind those unique constraints cover lookups by user ID and profile ID. Deleting a parent row cascades to the child rows. Profile writes lock the user row in a short transaction so two simultaneous first-time PUT requests cannot create duplicates. Hibernate validates the schema at startup.

```mermaid
erDiagram
    users ||--o| user_profiles : owns
    user_profiles ||--o| roommate_preferences : has

    users {
        UUID id PK
    }
    user_profiles {
        UUID id PK
        UUID user_id FK, UK
        VARCHAR bio
        VARCHAR city
        VARCHAR profile_type
        VARCHAR profile_picture_key
        TIMESTAMP created_at
        TIMESTAMP updated_at
    }
    roommate_preferences {
        UUID id PK
        UUID profile_id FK, UK
        NUMERIC budget_min
        NUMERIC budget_max
        VARCHAR preferred_city
        VARCHAR smoking_preference
        VARCHAR pets_preference
        VARCHAR lifestyle_preference
        TIMESTAMP created_at
        TIMESTAMP updated_at
    }
```

## API

| Method and path | Access | Result |
| --- | --- | --- |
| `GET /api/v1/users/me/profile` | Bearer JWT | `200` with your profile, or `404` if you have yet to create it |
| `PUT /api/v1/users/me/profile` | Bearer JWT | Creates a profile with `201` and a `Location` header, or replaces the profile with `200` |
| `PATCH /api/v1/users/me/profile` | Bearer JWT | Updates an existing profile with `200`, or returns `404` if it is missing |
| `GET /api/v1/users/{id}/profile` | Public | `200` with the public profile of an active user, or `404` |
| `GET /api/v1/users/me/preferences` | Bearer JWT | `200` with your preferences, or `404` if the profile or preferences are missing |
| `PUT /api/v1/users/me/preferences` | Bearer JWT | Creates preferences with `201`, or replaces them with `200`. A profile is required. |

For protected endpoints, set `Authorization: Bearer <access-token>`. Use `Content-Type: application/json` for writes. See the [authentication guide](authentication.md) to obtain an access token.

### Create or replace a profile

`PUT /api/v1/users/me/profile`

```json
{
  "bio": "I study in Rabat and like a quiet home.",
  "city": "Rabat",
  "profileType": "STUDENT",
  "profilePictureKey": "profiles/avatar.webp"
}
```

Example response. The `id` identifies the profile record. The `userId` identifies the account and is the value used in the public lookup path.

```json
{
  "id": "d6406074-2a04-4cfe-961c-3726cce1cb91",
  "userId": "40611745-a62b-4411-9168-7fcdb67c0138",
  "bio": "I study in Rabat and like a quiet home.",
  "city": "Rabat",
  "profileType": "STUDENT",
  "profilePictureKey": "profiles/avatar.webp",
  "createdAt": "2026-11-28T12:00:00",
  "updatedAt": "2026-11-28T12:00:00"
}
```

PUT replaces all profile fields. Omit `bio` or `profilePictureKey` to clear them. PATCH changes only present fields. For example, `{"city":"Salé","bio":null}` changes the city and clears the biography while preserving the profile type and picture key. Explicit nulls for city or profile type and an empty PATCH are rejected.

### Read a public profile

`GET /api/v1/users/40611745-a62b-4411-9168-7fcdb67c0138/profile`

```json
{
  "userId": "40611745-a62b-4411-9168-7fcdb67c0138",
  "firstName": "Leila",
  "bio": "I study in Rabat and like a quiet home.",
  "city": "Rabat",
  "profileType": "STUDENT"
}
```

### Create or replace preferences

`PUT /api/v1/users/me/preferences`

```json
{
  "budgetMin": 1500.00,
  "budgetMax": 3000.00,
  "preferredCity": "Salé",
  "smokingPreference": "SMOKE_FREE",
  "petsPreference": "PET_FRIENDLY",
  "lifestylePreference": "QUIET"
}
```

The response contains the same preference fields plus `id`, `createdAt`, and `updatedAt`. GET returns the same shape. V7 also accepts optional `preferredNeighborhood` and `desiredMoveInDate` fields for [matching](search-and-matching.md#matching-inputs).

## Validation

- City and preferred city are required and limited to 100 characters. Use letters, combining marks, spaces, apostrophes, periods, and hyphens. The first character must be a letter. Arabic place names are supported. The MVP has no city catalogue.
- Profile type is required. The valid values are `STUDENT`, `INTERN`, and `PROFESSIONAL`. These are profile categories.
- Biography is optional and limited to 1,000 characters. Picture key is optional and limited to 512 characters. It accepts a relative storage key such as `profiles/avatar.webp`.
- Both budget values are required and denominated in MAD. They accept up to 10 integer digits and two decimal places. Zero is allowed, and `budgetMin` must be less than or equal to `budgetMax`.
- The three preference enums are required. `ANY` means no preference for that category.

| Field | Other values |
| --- | --- |
| `smokingPreference` | `SMOKE_FREE` prefers a smoke-free household. `SMOKING_ALLOWED` prefers a household where smoking is allowed. |
| `petsPreference` | `PET_FREE` prefers a home without pets. `PET_FRIENDLY` prefers a home that welcomes pets. |
| `lifestylePreference` | `QUIET` prefers a quieter household. `SOCIAL` prefers a more sociable household. |

Invalid fields, unknown input properties, and invalid enum values produce the standard API error response with HTTP `400`. For example, a reversed budget range includes a violation for `budgetRangeValid`.

## Security and privacy

The service derives each private operation's owner from the verified JWT subject and checks that the account is active. There is no write endpoint addressed by another user's ID. Request bodies cannot set owner or verification status. The profile and preference writes use the bearer header and are independent of the refresh cookie.

The public response is limited to the account ID, first name, biography, city and profile type. Email, last name, phone number, authentication data, verification data, preferences, and the raw picture key are excluded. Creating a profile makes those public fields available by account ID. Keep personal contact details out of the public biography. The API stores picture key metadata only. File uploads, storage ownership checks, and public picture delivery are outside this phase.
