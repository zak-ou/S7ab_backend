# Private messaging

Messaging is part of the S7hab.ma Spring Boot monolith. An active user can open a private conversation about an active listing. One participant must own the listing. A visitor can omit `recipientId` to contact the owner. An owner supplies the active account they want to contact. A conversation is reused for the same listing and unordered pair, including when the owner initiates the second request.

## Data model

```mermaid
erDiagram
    listings ||--o{ conversations : relates_to
    conversations ||--|{ conversation_participants : has
    users ||--o{ conversation_participants : joins
    conversations ||--o{ messages : contains
    conversation_participants ||--o{ messages : sends

    conversations {
        UUID id PK
        UUID listing_id FK
        UUID first_user_id FK
        UUID second_user_id FK
        TIMESTAMP created_at
        TIMESTAMP updated_at
    }
    conversation_participants {
        UUID id PK
        UUID conversation_id FK
        UUID user_id FK
        INTEGER participant_slot
        TIMESTAMP joined_at
        TIMESTAMP last_read_at
    }
    messages {
        UUID id PK
        UUID conversation_id FK
        UUID sender_id FK
        VARCHAR content
        TIMESTAMP created_at
        TIMESTAMP updated_at
        TIMESTAMP deleted_at
    }
```

V8 creates the schema. The unique key on listing ID and the two canonically ordered user IDs prevents duplicate conversations. Creation writes both participant slots in one transaction. The participant constraints cap a conversation at two distinct users. A composite foreign key on `(conversation_id, sender_id)` ensures each message was sent by a participant. Creation locks the listing row to serialize concurrent attempts and to keep the eligibility check consistent with publication and deletion. The indexes for participant lookups and message timestamps support inbox and history queries. Timestamps are UTC instants with microsecond precision.

## REST API

All routes start with `/api/v1` and use `Authorization: Bearer <access-token>`. JSON writes use `Content-Type: application/json`.

| Method and path | Response |
| --- | --- |
| `POST /conversations` | `201` with `Location` for a new conversation, `200` when the existing pair is reused |
| `GET /conversations` | Paginated inbox ordered by newest activity |
| `GET /conversations/{id}` | Summary for a participant |
| `GET /conversations/{id}/messages` | Paginated history ordered by `createdAt DESC, id DESC` |
| `POST /conversations/{id}/messages` | `201` with the saved message |
| `PATCH /messages/{id}` | `200` with the edited message |
| `DELETE /messages/{id}` | `204` after logical deletion, including repeat requests from the author |
| `PATCH /conversations/{id}/read` | `200` with the caller's updated `lastReadAt` |

The inbox and history accept `page` and `size`. Page numbering starts at zero, with 20 items by default and 100 at most. Responses contain `items`, `page`, `size`, `totalElements`, and `totalPages`. When polling an active conversation, inserts can shift offset pages.

### Start a conversation

```http
POST /api/v1/conversations
Authorization: Bearer <access-token>
Content-Type: application/json

{"listingId":"2fb10fab-e508-4978-bd46-37ef92171f5c"}
```

When starting from your own active listing, include `recipientId` with the other account's UUID. Messages can still be sent by participants in an existing conversation after a listing is paused or closed. If the listing ceases to be visible to a participant, their inbox retains its reference and hides the title and status. Deleting a listing with an existing conversation returns `409`; owners can close that listing and preserve the conversation.

### Send or edit a message

```http
POST /api/v1/conversations/abfca76e-3001-4698-8c51-915e0ff45d08/messages
Authorization: Bearer <access-token>
Content-Type: application/json

{"content":"Bonjour, la chambre est-elle disponible ?"}
```

To edit, send the same body to `PATCH /api/v1/messages/{id}`. A message is plain text with a maximum of 4,000 characters and must contain non-whitespace text. An inbox preview uses up to 120 Unicode code points plus an ellipsis. Logical deletion clears the stored content and records `deletedAt`. The history and inbox return a deletion marker with null content or preview. The author receives `409` if they try to edit a deleted message.

Example inbox item:

```json
{
  "id": "abfca76e-3001-4698-8c51-915e0ff45d08",
  "listing": {
    "id": "2fb10fab-e508-4978-bd46-37ef92171f5c",
    "title": "Room near campus",
    "status": "ACTIVE",
    "visible": true
  },
  "otherParticipant": {"id": "ddfe107c-d6ca-40b0-951c-0b76b07ec55a", "firstName": "Leila"},
  "createdAt": "2026-11-28T12:00:00Z",
  "updatedAt": "2026-11-28T12:05:00Z",
  "lastReadAt": null,
  "lastMessage": {
    "id": "8a52eb33-4a3f-4ef1-a3cb-0ccddb382a0c",
    "preview": "Bonjour, la chambre est-elle disponible ?",
    "createdAt": "2026-11-28T12:05:00Z",
    "deleted": false
  },
  "unreadCount": 1
}
```

## Unread counts and access control

An unread message was sent by the other participant, has no deletion timestamp, and has a creation time strictly after the caller's `lastReadAt` or their join time if they have yet to read the thread. The inbox query fetches the summary, preview, participant, and unread count in one projection, plus a page count query where needed.

Sending and marking read lock the same conversation row. Each send gets a timestamp later than the preceding send, even if the system clock repeats a microsecond or moves backwards. Marking read stores the latest committed activity watermark under that lock. New sends after that operation remain unread. Reading the history or sending a reply leaves the caller's read watermark unchanged. Edits and deletions leave inbox order based on the last sent message.

The verified JWT provides the caller's UUID. The service checks that the caller is active and verifies membership before each read or send. Edits and deletes additionally require authorship. Missing or unauthorized conversations and messages return `404` to avoid revealing their existence. Response DTOs expose only the public participant ID and first name. The API responses use `Cache-Control: no-store`.

## Future WebSocket integration

Keep the REST history and read endpoints as the source of truth. Add authenticated socket subscriptions scoped to the current participant after REST client integration. Check membership on subscription and on every write. Publish events only after the database transaction commits, using message IDs so clients can deduplicate and recover missed events via REST. Cross-instance delivery and reconnect backfill can follow when the deployment needs them.
