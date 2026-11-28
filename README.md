# S7hab.ma Backend

S7hab.ma helps students, interns, and young professionals in Morocco find roommates and shared accommodation. The backend serves a separate Next.js frontend through a versioned REST API under `/api/v1`.

## Stack

Java 21, Maven, and Spring Boot 4.2.0 with Spring Web MVC, Spring Data JPA, Spring Security, Bean Validation, Actuator, PostgreSQL, and Flyway. Tests use Spring Boot Test, JUnit Jupiter 5, and Spring Security Test. Mockito is available through the Spring Boot test starter.

## Architecture

The backend is a modular monolith with one deployable application. All modules live under `ma.s7hab.backend`.

| Package | Responsibility |
| --- | --- |
| `auth`, `user` | Authentication, accounts, and profiles |
| `listing`, `search`, `matching` | Shared accommodation listings, discovery, and roommate matching |
| `verification`, `messaging` | User and listing verification, and conversations |
| `review` | Roommate experiences, reviews, rating summaries, and moderation |
| `expense` | Private households, shared expenses, balances, and repayment records |
| `payment` | Reserved payment module |
| `common` | Shared API paths, health, security configuration, and error handling |

The user, listing, and verification modules contain the initial JPA entities. Flyway applies versioned SQL migrations from `src/main/resources/db/migration` at startup and Hibernate validates the schema. See [the database design](docs/database-design.md) for relationships, constraints, indexes, and migration history.

Security is stateless. Anonymous clients can read health endpoints, public listings and their images, public profiles, published reviews, and the reserved OpenAPI and Swagger UI paths. The CSRF token endpoint is also public. CORS accepts the configured Next.js origins for `/api/v1/**`. Private routes return HTTP 401 to anonymous clients. Bearer JWTs protect private API routes. See the [authentication guide](docs/authentication.md) for credentials, cookie and CSRF behavior, and Postman examples.

## Run locally with Maven

Install a JDK 21, Maven 3.9+, and a running PostgreSQL instance. Create an empty database and a role with permission to create objects in its application schema. Generate the required JWT signing key using the [authentication setup](docs/authentication.md#configuration). Use your database name, role, and password in the following commands.

PowerShell

```powershell
$env:SPRING_PROFILES_ACTIVE = 'dev'
$env:DB_NAME = 'your_database_name'
$env:DB_USER = 'your_database_user'
$env:DB_PASSWORD = 'replace_with_your_database_password'
mvn spring-boot:run
```

Bash

```bash
export SPRING_PROFILES_ACTIVE=dev
export DB_NAME=your_database_name
export DB_USER=your_database_user
export DB_PASSWORD='replace_with_your_database_password'
mvn spring-boot:run
```

Set `DB_HOST` and `DB_PORT` if your database uses a different address. The API listens on port 8080 by default.

## Run with Docker Compose

Install Docker with Compose and start the Docker engine. From the project directory, copy `.env.example` to `.env` using `Copy-Item .env.example .env` in PowerShell or `cp .env.example .env` in a Unix shell. Replace the database placeholders and set `JWT_SECRET` in `.env` using the [authentication setup](docs/authentication.md#configuration), then run the following commands.

```sh
docker compose config --quiet
docker compose up --build -d
docker compose logs -f backend
```

The backend starts after PostgreSQL passes its health check. The backend is published on the local loopback interface, and PostgreSQL is reachable over the dedicated Compose network. Set `SERVER_PORT` in `.env` to change the host port. Run `docker compose down` to stop both services. The named PostgreSQL volume persists between runs. The PostgreSQL image uses the database variables to initialize a fresh volume, so changing them after initial startup also requires updating the database credentials separately.

## Environment variables

| Variable | Purpose | Default |
| --- | --- | --- |
| `SPRING_PROFILES_ACTIVE` | Use `dev` for local SQL logging or `prod` for deployment | Unset for direct runs, `dev` in Compose |
| `SERVER_PORT` | HTTP port for direct runs, host port for Compose | `8080` |
| `DB_HOST` | PostgreSQL hostname | `localhost`, configured as `db` in Compose |
| `DB_PORT` | PostgreSQL port | `5432` |
| `DB_NAME` | Database name used to construct the JDBC URL | Required unless `DB_URL` is set for a direct run |
| `DB_URL` | Full JDBC URL for direct or standalone container runs | Constructed from `DB_HOST`, `DB_PORT`, and `DB_NAME` |
| `DB_USER` | Database role | Required |
| `DB_PASSWORD` | Database password | Required |
| `DB_POOL_MAX_SIZE` | Maximum HikariCP connections | `10` |
| `JWT_SECRET` | Base64-encoded JWT signing key containing at least 32 random bytes | Required for the backend |
| `CORS_ALLOWED_ORIGINS` | Comma-separated frontend origins including the scheme and port where applicable | `http://localhost:3000` in development and Compose, empty for direct runs using `prod` or the default profile |

Compose reads `.env` for interpolation. For a direct Maven or JAR run, supply variables through the shell or your process manager. For deployment, run the image with the `prod` profile, inject credentials through your deployment environment, and configure the public frontend origins.

## API endpoints

| Method and path | Purpose |
| --- | --- |
| `GET /api/v1/health` | Confirms the HTTP API is responding |
| `GET /actuator/health` | Reports aggregate application health |
| `GET /actuator/health/liveness` | Reports process liveness |
| `GET /actuator/health/readiness` | Reports readiness, including database connectivity |
| `GET /api/v1/auth/csrf` | Obtains a CSRF token for cookie-authenticated POST requests |
| `POST /api/v1/auth/register` | Registers a user with the default role |
| `POST /api/v1/auth/login` | Authenticates and starts a session |
| `POST /api/v1/auth/refresh` | Rotates the refresh token and issues a new access JWT |
| `POST /api/v1/auth/logout` | Revokes the presented refresh token |
| `GET /api/v1/users/me` | Returns the authenticated user's account details |
| `GET, PUT, PATCH /api/v1/users/me/profile` | Reads or updates the user's roommate profile |
| `GET /api/v1/users/{id}/profile` | Reads an active user's public profile |
| `GET, PUT /api/v1/users/me/preferences` | Reads or replaces the user's roommate preferences |
| `GET /api/v1/listings/search` | Searches active listings and supports owner-only status filters |
| `GET /api/v1/users/me/recommendations` | Returns paginated recommendations for the caller |
| `GET /api/v1/listings/{id}/compatibility` | Explains compatibility with a visible listing |
| `POST /api/v1/conversations` | Opens or reuses a private listing conversation |
| `GET /api/v1/conversations` | Lists the caller's conversations and unread counts |
| `GET /api/v1/conversations/{id}` | Reads a conversation summary as a participant |
| `GET, POST /api/v1/conversations/{id}/messages` | Reads history or sends a message |
| `PATCH, DELETE /api/v1/messages/{id}` | Edits or logically deletes the caller's message |
| `PATCH /api/v1/conversations/{id}/read` | Advances the caller's read watermark |
| `POST /api/v1/verifications/documents` | Submits a private verification document |
| `GET /api/v1/verifications/me` · `GET /api/v1/verifications/me/{id}` | Reads the caller's verification history |
| `GET /api/v1/admin/verifications` | Lists requests for administrator review |
| `GET /api/v1/admin/verifications/{id}/document` | Downloads a document as an administrator |
| `PATCH /api/v1/admin/verifications/{id}/approve` · `PATCH /api/v1/admin/verifications/{id}/reject` | Records a final review decision |
| `POST, GET /api/v1/roommate-experiences` | Proposes an experience or lists the caller's experiences |
| `GET /api/v1/roommate-experiences/{id}` | Reads an experience as a participant |
| `PATCH /api/v1/roommate-experiences/{id}/confirm` · `complete` · `cancel` | Records a participant's action |
| `POST, GET /api/v1/users/{id}/reviews` | Submits a review or reads published reviews and rating summary |
| `GET /api/v1/users/me/reviews` · `PATCH /api/v1/reviews/{id}` | Lists or edits the caller's authored reviews |
| `POST /api/v1/reviews/{id}/report` | Reports a published review |
| `GET /api/v1/admin/reviews` · `GET /api/v1/admin/reviews/reports` | Lists reviews and reports for moderation |
| `PATCH /api/v1/admin/reviews/{id}/moderate` | Records a moderation decision |

See the [user profile guide](docs/user-profile.md) for request examples, validation, and privacy rules. The [listing management guide](docs/listing-management.md) covers the listing and image routes and storage. The [search and matching guide](docs/search-and-matching.md) explains advanced filters, recommendation scores, and weights. The [messaging guide](docs/messaging.md) covers conversation access, unread messages, and REST examples. The [profile verification guide](docs/profile-verification.md) explains private storage, upload limits and the administrator workflow. The [reviews and ratings guide](docs/reviews-and-ratings.md) covers experience consent, public ratings, reporting, and moderation.

```sh
curl -fsS http://localhost:8080/api/v1/health
curl -fsS http://localhost:8080/actuator/health/readiness
```

Use `curl.exe` on Windows if `curl` resolves to a PowerShell alias. The API health response is `{"status":"UP","service":"s7hab-backend"}`. API validation and security errors include `status`, `error`, `message`, `path`, and `violations`. When a request body fails field validation, each violation identifies the field and its validation message.

## Test and package

```sh
mvn test
mvn clean verify
```

The JUnit 5 suite starts the application programmatically with Spring Boot Test and an isolated in-memory database and exercises health, request validation, security, CORS, and the JWT and refresh-token lifecycle. It runs without Docker or PostgreSQL credentials. Run the Compose stack and check the readiness endpoint to verify the connection to PostgreSQL.

The executable JAR is `target/s7hab-backend.jar`. With the same environment variables used for Maven, run it with `java -jar target/s7hab-backend.jar`.

The [shared expenses guide](docs/shared-expenses.md) covers the household API, splits, balances, and repayment history.
