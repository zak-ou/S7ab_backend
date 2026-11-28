# Advanced search and matching

## Listing search

`GET /api/v1/listings/search` uses the same Listing Specifications, sort allowlist, and page format as `GET /api/v1/listings`. Both accept the following parameters.

| Parameter | Behavior |
| --- | --- |
| `city`, `neighborhood` | Exact, case-sensitive names |
| `listingType` | `OFFER` or `LOOKING_FOR_ROOMMATE` |
| `minBudget`, `maxBudget` | Inclusive, nonnegative bounds in MAD, with up to two decimal places |
| `availableFrom` | Includes listings available on or before this ISO date |
| `status` | Defaults to `ACTIVE`. `DRAFT`, `PAUSED`, and `CLOSED` require a bearer JWT and only return the caller's own listings. |
| `page`, `size` | Zero-based page, 20 items by default, up to 100 per page |
| `sort` | One of `createdAt`, `monthlyBudget`, `availableFrom`, or `title`, followed by `,asc` or `,desc` |

Public results include active listings from active owners. Use `GET /api/v1/users/me/listings` to see your listings in all states. The listing ID breaks ties for stable sorting. Invalid search inputs, reversed budget ranges, and unsupported sort fields return HTTP 400.

```http
GET /api/v1/listings/search?city=Rabat&minBudget=1500&maxBudget=2500&listingType=OFFER&page=0&size=10&sort=monthlyBudget,asc
GET /api/v1/listings/search?status=PAUSED
Authorization: Bearer <access-token>
```

## Matching inputs

The engine reads the authenticated user's existing roommate preferences. `PUT /api/v1/users/me/preferences` also accepts two optional fields, `preferredNeighborhood` and `desiredMoveInDate`. A listing can now declare an optional structured `lifestyle` of `QUIET` or `SOCIAL` on create and update. Existing free-text `lifestylePreferences` remains available for descriptions. The engine only compares the structured value. Older rows still work and receive zero points when the corresponding data is missing.

Example preferences update, after creating a profile:

```json
{
  "budgetMin": 1500,
  "budgetMax": 2500,
  "preferredCity": "Rabat",
  "preferredNeighborhood": "Agdal",
  "desiredMoveInDate": "2027-01-16",
  "smokingPreference": "ANY",
  "petsPreference": "ANY",
  "lifestylePreference": "QUIET"
}
```

### Mandatory filters

Recommendations require an active listing from an active account other than the caller. When a preferred city is present, the listing city must match it exactly. The listing price must be positive and at or below the caller's maximum budget, with a valid nonnegative preference range. A maximum of zero yields an empty recommendation page. These conditions apply before ranking.

### Soft criteria and formula

Each normalized criterion contributes between 0 and 1. The percentage is the sum of each normalized value multiplied by its configured percentage weight.

| Criterion | Default weight | Normalized values |
| --- | --- | --- |
| Budget | 40 | 1 within the preferred range, 0.5 for a positive price below the preferred minimum |
| Availability | 25 | 1 if available by the desired move-in date, otherwise 0 |
| Lifestyle | 20 | 1 if both structured values match, otherwise 0. The preference `ANY` counts as unspecified. |
| Neighborhood | 15 | 1 for an exact neighborhood match, otherwise 0 |

Missing data contributes zero points. The weights retain their original denominator, so missing comparisons never inflate the score. A listing below the preferred minimum, available on time, with a different lifestyle and neighborhood scores `(0.5 × 40) + (1 × 25) + (0 × 20) + (0 × 15) = 45%`.

Set `MATCHING_WEIGHT_BUDGET`, `MATCHING_WEIGHT_AVAILABILITY`, `MATCHING_WEIGHT_LIFESTYLE`, and `MATCHING_WEIGHT_NEIGHBORHOOD` to configure the weights. Values are integers from 0 through 100 and must add up to 100, or startup fails. Ranking uses only the four documented criteria and eligibility filters. Account attributes such as gender, profile category, and verification status do not affect the score.

## Recommendation and compatibility API

```http
GET /api/v1/users/me/recommendations?page=0&size=20
Authorization: Bearer <access-token>

GET /api/v1/listings/40611745-a62b-4411-9168-7fcdb67c0138/compatibility
Authorization: Bearer <access-token>
```

Recommendations return `items`, `page`, `size`, `totalElements`, and `totalPages`. Each item uses the same shape as the compatibility endpoint. Recommendations sort by highest score, latest creation timestamp, then listing ID.

An eligible result contains a listing summary, `eligible: true`, a percentage `score`, `matchedCriteria`, `unmatchedCriteria`, and `reasons`. A criterion result provides `criterion`, `weight`, normalized `score`, `outcome`, and `reason`. Unmatched criteria also include `PARTIAL` and `MISSING` comparisons. A visible but excluded listing returns `eligible: false`, score zero, empty criteria arrays, and the hard-filter reasons.

```json
{
  "listing": {
    "id": "40611745-a62b-4411-9168-7fcdb67c0138",
    "title": "Room near campus",
    "listingType": "OFFER",
    "city": "Rabat",
    "neighborhood": "Agdal",
    "monthlyBudget": 2600,
    "availableFrom": "2027-01-15",
    "lifestyle": "QUIET",
    "status": "ACTIVE"
  },
  "eligible": false,
  "score": 0,
  "matchedCriteria": [],
  "unmatchedCriteria": [],
  "reasons": ["The listing exceeds your maximum budget."]
}
```

Both endpoints require authentication and saved preferences. Missing preferences return HTTP 404. A missing listing or a private listing that belongs to someone else returns HTTP 404. The response excludes account data, private preferences, and images.

## Architecture and performance

```mermaid
flowchart LR
    Client --> ListingController
    ListingController --> ListingService
    ListingService --> ListingSpecifications
    ListingSpecifications --> PostgreSQL
    Client --> MatchingController
    MatchingController --> MatchingService
    MatchingService --> PreferenceProjection
    PreferenceProjection --> PostgreSQL
    MatchingService --> RankedCandidateQuery
    RankedCandidateQuery --> PostgreSQL
    MatchingService --> JavaScoreCalculator
```

The matching module retrieves a small preference projection and lets PostgreSQL apply hard filters, compute the weighted ranking, and paginate the eligible candidates. The Java calculator builds explanations for the returned rows and is independently unit-tested. An integration test checks that scores and ordering agree across pages. The query projects only the public listing summary and the owner ID needed for the exclusion rule. It neither joins images nor loads owner entities.

The candidate query uses the existing city/status/budget and status/budget indexes. V7 adds an index for searches by owner, status, and creation time. A personalized score still needs to be evaluated and sorted for each eligible candidate in PostgreSQL, and very deep offsets can be expensive. The page size is bounded. A future cache could key results by preferences, weights, and listing changes. The current implementation uses PostgreSQL and Spring Boot directly.
