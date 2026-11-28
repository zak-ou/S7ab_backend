# Shared household expenses

The `expense` module manages private household membership and an expense ledger in Moroccan dirhams (MAD). Authentication uses the existing bearer tokens. Household roles apply only inside the relevant household.

## Domain model

| Entity | Purpose |
| --- | --- |
| `SharedHousehold` | The private group, its creator and timestamps. Its last update tracks membership changes. |
| `HouseholdMember` | The association between a user and a household. It records the household role, membership status, and original join time. |
| `Expense` | An amount advanced by one household member, with a title, category and expense date. |
| `ExpenseShare` | One household member's assigned portion of an expense and the amount already settled. |
| `Settlement` | An immutable repayment declaration recording both parties, amount, date, optional description and creation time. |

```mermaid
erDiagram
    USERS ||--o{ SHARED_HOUSEHOLDS : creates
    USERS ||--o{ HOUSEHOLD_MEMBERS : joins_as
    SHARED_HOUSEHOLDS ||--|{ HOUSEHOLD_MEMBERS : includes
    SHARED_HOUSEHOLDS ||--o{ EXPENSES : records
    USERS ||--o{ EXPENSES : pays
    EXPENSES ||--|{ EXPENSE_SHARES : splits_into
    HOUSEHOLD_MEMBERS ||--o{ EXPENSE_SHARES : owes
    SHARED_HOUSEHOLDS ||--o{ SETTLEMENTS : records
    USERS ||--o{ SETTLEMENTS : sends
    USERS ||--o{ SETTLEMENTS : receives

    USERS {
        uuid id PK
    }
    SHARED_HOUSEHOLDS {
        uuid id PK
        string name
        uuid created_by FK
        datetime created_at
        datetime updated_at
    }
    HOUSEHOLD_MEMBERS {
        uuid id PK
        uuid household_id FK
        uuid user_id FK
        string role
        string status
        datetime joined_at
    }
    EXPENSES {
        uuid id PK
        uuid household_id FK
        uuid paid_by FK
        string title
        string category
        decimal amount
        date expense_date
        datetime created_at
        datetime updated_at
    }
    EXPENSE_SHARES {
        uuid id PK
        uuid household_id FK
        uuid expense_id FK
        uuid member_id FK
        decimal share_amount
        decimal settled_amount
        datetime created_at
        datetime updated_at
    }
    SETTLEMENTS {
        uuid id PK
        uuid household_id FK
        uuid payer_id FK
        uuid receiver_id FK
        decimal amount
        date settlement_date
        string description
        datetime created_at
    }
```

Flyway migration `V11__shared_expenses.sql` creates the five tables. A composite foreign key ties every share to an expense and a membership in the same household. Composite foreign keys also tie the expense payer and both settlement parties to the correct household roster. The migration constrains monetary ranges and valid statuses, and enforces one membership per user and household and one share per member and expense. Indexes support roster lookup, date-sorted lists, and creditor and debtor queries. Hibernate validates the schema on startup.

## Household lifecycle

- Creating a household makes the authenticated creator its first active `ADMIN`.
- An active household administrator adds an existing active account by user UUID. The default role is `MEMBER`. The administrator may explicitly add a second `ADMIN`.
- An administrator can remove a member. A member can leave through the self-service endpoint. Both actions set the membership to `LEFT` and preserve financial history.
- At least one active administrator must remain. A member must clear every direct amount they owe or are owed before leaving or being removed, including when the household net balance of that member is zero.
- The household stays private. Active members can see the roster, ledger and balances. The roster and ledger retain history for former members, who lose API access after leaving. The household list shows the caller's active memberships.

## Expense amounts and splits

Amounts use Java `BigDecimal` and database `NUMERIC(12,2)`. The API accepts at most two fractional digits, with a minimum expense or repayment of 0.01 MAD. A share may be zero. The allowed categories are `RENT`, `ELECTRICITY`, `WATER`, `INTERNET`, `GROCERIES` and `OTHER`.

The authenticated member is recorded as the expense payer. Choose one split method and identify participants with their **membership UUIDs** from the roster.

- **`EQUAL`** divides the amount in centimes by the number of participants. The remainder is distributed one centime at a time to membership UUIDs in ascending lexical order. For example, 10.00 MAD across three members results in 3.34, 3.33 and 3.33 MAD. The request order has no effect.
- **`CUSTOM`** accepts each member's exact portion. The sum must equal the expense amount. Each selected membership must be unique and active in the same household.

An expense and its shares are written in one transaction. If the payer participates in their own split, that portion starts fully settled. Only the payer can replace or delete an expense. After the first recorded repayment against one of its shares, the expense becomes immutable. Expense dates can be today or in the past, using UTC.

## Balance calculation

The SQL query aggregates amounts by household member before returning them to the application. For a member, the calculation is

```text
net balance = expenses paid − assigned shares + repayments sent − repayments received
```

A positive balance is money the member should receive. A negative balance is money the member owes. Each expense total is fully allocated to shares, and each repayment is credited to its payer and debited from its receiver. These paired entries keep the sum of household net balances at zero.

A share's `settledAmount` represents money already applied to that share. Its remaining direct debt is `shareAmount - settledAmount`. In the net balance, the recorded settlement accounts for that same repayment once. The payer's own expense share is already included in the assigned-share term.

## Settlement workflow

1. The authenticated debtor submits the receiver's user UUID, amount, date and optional description. Both accounts must be active members and represent different users.
2. The service totals the debtor's unpaid portions of expenses advanced by this receiver on or before the requested settlement date. The date can be today or in the past.
3. It rejects a payment above that direct debt. Otherwise it allocates the payment to eligible shares in order of expense date, creation time, then expense UUID.
4. It writes a settlement row and updates the allocated shares in the same transaction. A write lock on the household serializes changes to the roster, expenses and repayments within that household.

A settlement records the payer's declaration that a repayment occurred outside S7hab.ma. The ledger keeps the original expense and the repayment history.

## HTTP API

The prefix is `/api/v1`. Send `Authorization: Bearer <access-token>`. List endpoints support zero-based `page` and `size` from 1 to 100, defaulting to page 0 and size 20.

| Method and path | Purpose |
| --- | --- |
| `POST /households` | Create a household |
| `GET /households` | List the caller's active household memberships |
| `GET, POST /households/{id}/members` | List the roster or add a user as a household administrator |
| `DELETE /households/{id}/members/{memberId}` | End a membership as a household administrator |
| `DELETE /households/{id}/members/me` | Leave the household |
| `GET, POST /households/{id}/expenses` | List expenses or record an amount paid by the caller |
| `GET, PUT, DELETE /expenses/{id}` | Read, replace or delete an expense under the rules above |
| `GET /households/{id}/balances` | Read net balances and their components |
| `GET, POST /households/{id}/settlements` | List repayments or record a repayment made by the caller |

### Request examples

Create a household with `POST /api/v1/households` and the body `{"name":"Colocation Rabat"}`. To add a member, use `POST /api/v1/households/{id}/members` with `{"userId":"22222222-2222-4222-8222-222222222222","role":"MEMBER"}`. Copy the returned membership `id` for the expense split.

To record an equal split, send the following body to `POST /api/v1/households/{id}/expenses`.

```json
{
  "title": "Internet",
  "category": "INTERNET",
  "amount": 249.00,
  "expenseDate": "2026-01-15",
  "splitType": "EQUAL",
  "memberIds": ["11111111-1111-4111-8111-111111111111", "33333333-3333-4333-8333-333333333333"]
}
```

For a custom split, use `splitType` of `CUSTOM` and provide `shares` in place of `memberIds`.

```json
{
  "title": "Internet",
  "category": "INTERNET",
  "amount": 249.00,
  "expenseDate": "2026-01-15",
  "splitType": "CUSTOM",
  "shares": [
    {"memberId":"11111111-1111-4111-8111-111111111111","amount":150.00},
    {"memberId":"33333333-3333-4333-8333-333333333333","amount":99.00}
  ]
}
```

To record a partial repayment to the user who paid the expense, send the following body to `POST /api/v1/households/{id}/settlements`. The payer is derived from the access token.

```json
{
  "receiverId": "22222222-2222-4222-8222-222222222222",
  "amount": 35.00,
  "settlementDate": "2026-01-16",
  "description": "Cash repayment for Internet"
}
```

Requests without a valid token receive 401. A member attempting a role-restricted action receives 403. Private household data is unavailable to outsiders with a 404 response. Invalid splits and fields receive 400. Business conflicts, such as duplicate membership or excessive repayment, receive 409.

## Known limitations

- The MVP uses MAD only and allows up to 100 participants in an expense. Membership is granted directly by administrators. Each user has one historical membership per household, and the current API offers no readmission after leaving.
- Repayments are payer declarations. The workflow has no receiver confirmation, reversal, bank transfer or gateway integration. A repeated request can record another repayment when eligible debt remains.
- The service settles direct debts without offsetting debts owed in the opposite direction or across members. A household member with a positive net balance may still need to settle an individual debt.
- Editing or deleting is supported before a repayment. Historical versions of edits made before the first repayment are outside the MVP.
