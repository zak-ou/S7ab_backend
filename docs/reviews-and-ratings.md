# Reviews and ratings

S7hab.ma accepts roommate reviews after both participants have acknowledged a shared experience and confirmed its completion. The public review feed includes reviews approved by an administrator and a rating summary for the reviewed user.

## Domain model

| Entity | Purpose |
| --- | --- |
| `RoommateExperience` | Two distinct participants, an optional listing, agreed start and end dates, and each participant's confirmation and completion timestamps. |
| `Review` | One participant's integer rating from 1 to 5 and optional comment about their counterpart for a completed experience. |
| `ReviewReport` | One report per account per review, with a reason, optional details, and an open or resolved status. |
| `ReviewModerationAction` | A chronological record of the administrator, prior status, decision, reason, and timestamp. Resolved reports reference the action that closed them. |

```mermaid
erDiagram
    USERS ||--o{ ROOMMATE_EXPERIENCES : first_participant
    USERS ||--o{ ROOMMATE_EXPERIENCES : second_participant
    LISTINGS o|--o{ ROOMMATE_EXPERIENCES : related_listing
    ROOMMATE_EXPERIENCES ||--o{ REVIEWS : qualifies
    USERS ||--o{ REVIEWS : writes
    USERS ||--o{ REVIEWS : receives
    REVIEWS ||--o{ REVIEW_REPORTS : receives
    USERS ||--o{ REVIEW_REPORTS : files
    REVIEWS ||--o{ REVIEW_MODERATION_ACTIONS : has
    USERS ||--o{ REVIEW_MODERATION_ACTIONS : decides
    REVIEW_MODERATION_ACTIONS o|--o{ REVIEW_REPORTS : resolves
    USERS {
        uuid id PK
    }
    LISTINGS {
        uuid id PK
    }
    ROOMMATE_EXPERIENCES {
        uuid id PK
        uuid first_user_id FK
        uuid second_user_id FK
        uuid listing_id FK
        date start_date
        date end_date
        string status
        datetime first_confirmed_at
        datetime second_confirmed_at
        datetime first_completed_at
        datetime second_completed_at
        datetime created_at
        datetime updated_at
    }
    REVIEWS {
        uuid id PK
        uuid experience_id FK
        uuid reviewer_id FK
        uuid reviewed_user_id FK
        int rating
        string comment
        string status
        datetime created_at
        datetime updated_at
    }
    REVIEW_REPORTS {
        uuid id PK
        uuid review_id FK
        uuid reporting_user_id FK
        uuid resolution_id FK
        string reason
        string details
        string status
        datetime created_at
    }
    REVIEW_MODERATION_ACTIONS {
        uuid id PK
        uuid review_id FK
        uuid administrator_id FK
        string previous_status
        string decision
        string reason
        datetime created_at
    }
```

Flyway migration `V10__reviews_and_ratings.sql` creates the four tables, foreign keys, rating and status checks, and uniqueness for a participant pair and date range, a review per author and experience, and a report per reporter and review. The service locks the experience when creating a review and the review when editing, reporting or moderating it. Query indexes support experience membership, public review pagination and rating aggregation, authored reviews, moderation queues, and resolution lookups. A listing reference is cleared if the listing is deleted.

## Experience confirmation and eligibility

1. An active user proposes a date range with another active user. The proposal records its author's confirmation and starts in `PENDING_CONFIRMATION`. An optional listing must belong to the proposer, or it must be an active listing owned by the counterpart. Non-cancelled experiences for the same pair cannot overlap.
2. The invited participant confirms the proposal. The status becomes `CONFIRMED`. Either participant can cancel before completion. Cancelled experiences are permanently ineligible.
3. On or after the agreed end date in UTC, both participants must separately confirm completion. The second completion changes the status to `COMPLETED`.
4. Each participant can then review the other once. The target user in the request path must be the author's counterpart in the supplied experience. Only participants can access the experience details.

Conversations and message history play no role in eligibility. Existing exact pair and date combinations stay reserved after cancellation, and date changes require a new proposal with different dates.

## Review and moderation policy

Reviews start in `PENDING` and have an optional comment of up to 2,000 characters. Authors can update the rating or comment of their own pending or published reviews. A substantive edit to a published review returns it to `PENDING`. Sending `comment: null` clears the comment. Hidden reviews are excluded from public results and authors cannot edit them.

An authenticated active user can report someone else's published review once. Reports start in `OPEN`. Supported reasons are `HARASSMENT`, `SPAM`, `FALSE_INFORMATION` and `OTHER`. Optional details are limited to 1,000 characters. A report stays private and awaits an administrator's decision.

An administrator can publish or hide a review with a reason of 10 to 500 characters. An administrator who wrote or received the review cannot moderate it. Each decision records the administrator, prior status, outcome, reason and timestamp, and resolves the open reports against that review. To close reports and leave a review visible, an administrator can record `PUBLISHED` again while it has open reports.

The public response includes only published review content, its identifier and timestamps. It does not disclose reviewer identity, participant IDs, experience data or reports. PostgreSQL groups published reviews by rating. The response includes the count, distribution for all five ratings, and weighted average rounded to two decimals. With no published reviews, the average is `null` and all counts are zero. Summary counts apply to all published reviews for the user, independently of pagination.

## HTTP API

All paths are relative to `/api/v1`. Authenticated requests use `Authorization: Bearer <access-token>`. Paged lists accept zero-based `page` and `size` from 1 to 100, with defaults of 0 and 20.

| Method and path | Access and behavior |
| --- | --- |
| `POST /roommate-experiences` | Propose an experience. Returns 201. |
| `GET /roommate-experiences` | List the caller's experiences. |
| `GET /roommate-experiences/{id}` | Read an experience as a participant. |
| `PATCH /roommate-experiences/{id}/confirm` | Confirm the proposal as the invited participant. |
| `PATCH /roommate-experiences/{id}/complete` | Confirm completion as a participant. |
| `PATCH /roommate-experiences/{id}/cancel` | Cancel before completion as a participant. |
| `POST /users/{id}/reviews` | Submit a review about the user in the path. Returns 201. |
| `GET /users/{id}/reviews` | Public list of published reviews and rating summary for an active user. |
| `GET /users/me/reviews` | List reviews authored by the caller, including pending or hidden entries. |
| `PATCH /reviews/{id}` | Edit the caller's review. Omitted fields retain their values. |
| `POST /reviews/{id}/report` | Report a published review. Returns 201. |
| `GET /admin/reviews?status=PENDING` | List reviews in the administrator queue. Status is an optional filter. |
| `GET /admin/reviews/reports?status=OPEN` | List reports as an administrator. Status is an optional filter. |
| `PATCH /admin/reviews/{id}/moderate` | Record a moderation decision as an administrator. |

### Example requests

Create a proposal. Replace the example IDs and dates with those for your experience. Omit `listingId` for an experience without a listing.

```http
POST /api/v1/roommate-experiences
Authorization: Bearer <initiator-token>
Content-Type: application/json

{
  "participantId": "22222222-2222-4222-8222-222222222222",
  "startDate": "2026-01-01",
  "endDate": "2026-03-31"
}
```

Use the returned ID for the invited participant's `PATCH /roommate-experiences/{id}/confirm`. On or after the end date, call `PATCH /roommate-experiences/{id}/complete` once with each participant's token. These actions take no request body.

```http
POST /api/v1/users/22222222-2222-4222-8222-222222222222/reviews
Authorization: Bearer <initiator-token>
Content-Type: application/json

{
  "experienceId": "33333333-3333-4333-8333-333333333333",
  "rating": 4,
  "comment": "We communicated clearly about shared chores."
}
```

An administrator can publish with `{"status":"PUBLISHED","reason":"Reviewed against the content policy."}` at `PATCH /admin/reviews/{id}/moderate`. The public feed is available at `GET /users/22222222-2222-4222-8222-222222222222/reviews?page=0&size=10`.

```json
{
  "averageRating": 4.00,
  "totalPublishedReviews": 1,
  "distribution": { "1": 0, "2": 0, "3": 0, "4": 1, "5": 0 }
}
```

This is the `summary` object of the public response. For a report, send `{"reason":"HARASSMENT","details":"The comment contains a targeted insult."}` to `POST /reviews/{id}/report` with your token.

## Known limitations

- Mutual confirmation is an attestation by two accounts. Colluding accounts can attest to a false experience. The platform currently has no independent occupancy evidence or dispute process.
- Participants can record dates in the past. If a participant declines or takes no action, that experience never becomes eligible.
- Moderation is manual. The internal history records status decisions and their reasons. Earlier comment text and ratings are not versioned.
