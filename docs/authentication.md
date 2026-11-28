# S7hab.ma authentication

The Spring Boot application handles registration, password authentication, token issuance, and API authorization in the same process. `AuthController` handles HTTP and cookies. `AuthService` validates credentials through Spring Security's `AuthenticationManager`, uses BCrypt to hash passwords, and manages refresh-token transactions. Spring Security Resource Server uses Nimbus to verify bearer access tokens before protected controllers run.

## Configuration

| Variable | Purpose | Default |
| --- | --- | --- |
| `JWT_SECRET` | Base64 encoding of at least 32 cryptographically random bytes for HS256. Required at startup. | Required |
| `JWT_ISSUER` | JWT issuer, checked on every bearer request | `s7hab-ma` |
| `JWT_AUDIENCE` | JWT API audience, checked on every bearer request | `s7hab-api` |
| `JWT_ACCESS_TTL` | ISO 8601 access lifetime. Between one second and 30 minutes, with whole-second token precision. | `PT15M` |
| `AUTH_REFRESH_TTL` | ISO 8601 absolute refresh lifetime, longer than the access lifetime | `P30D` |
| `CORS_ALLOWED_ORIGINS` | Comma-separated trusted frontend origins. Use exact origins for credentialed requests. | `http://localhost:3000` in the dev profile |

To generate a key in PowerShell without displaying it:

```powershell
$bytes = [byte[]]::new(32)
$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
$env:JWT_SECRET = [Convert]::ToBase64String($bytes)
```

For a direct Maven run, start Maven from the same terminal with the database variables set. For Docker Compose, store the generated value as `JWT_SECRET` in the ignored `.env` or run Compose from that terminal. Set the remaining PostgreSQL variables as described in the README. Production signing keys belong in the deployment secret store. Replacing an HS256 key invalidates access tokens issued with the previous key. Opaque refresh sessions are independent of that key.

## Endpoints

| Method and path | Credentials | Response |
| --- | --- | --- |
| `GET /api/v1/auth/csrf` | None | `200` with a masked CSRF token and an HttpOnly CSRF cookie. |
| `POST /api/v1/auth/register` | JSON registration fields | `204` for both a created account and an email that already exists. Invalid input returns `400`. |
| `POST /api/v1/auth/login` | CSRF cookie and matching header, JSON email and password | `200` with an access token and a refresh cookie. Invalid credentials return a generic `401`. |
| `POST /api/v1/auth/refresh` | CSRF cookie and matching header, refresh cookie | `200` with a new access token and replacement refresh cookie. Invalid, expired, or revoked refresh credentials return `401`. |
| `POST /api/v1/auth/logout` | CSRF cookie and matching header, refresh cookie when available | `204`, revokes the presented refresh token if present, and expires the cookie. |
| `GET /api/v1/users/me` | `Authorization: Bearer <access-token>` | `200` with the active user's own profile. |

Auth responses and the profile use `Cache-Control: no-store`. Security failures use the API's JSON error format. Missing or invalid CSRF credentials return `403`. The login limiter returns `429` after five attempts per normalized email or 30 per socket IP in a 15-minute window. Limits cover all attempts, including successful ones. Counters are bounded and local to the process. Configure rate limiting at the trusted reverse proxy for a multi-instance deployment.

V3 seeds `USER`, `ADMIN`, and `MODERATOR` in the existing `roles` table. V4 creates `refresh_tokens` with a user foreign key, a unique token hash, and expiration and revocation timestamps.

## Access and refresh token lifecycle

- The access JWT is signed with HS256. Its claims include `iss`, `aud`, the user UUID in `sub`, `iat`, `exp`, a unique `jti`, and `roles`. The API verifies signature, expiration, issuer, audience, and subject format. The frontend holds access tokens in memory and supplies the bearer header for API calls.
- Refresh tokens are opaque 256-bit random values. PostgreSQL stores their SHA-256 hashes, user UUIDs, and lifecycle timestamps. Login sets an absolute refresh expiration. Rotation preserves that deadline.
- Rotation locks the old token row in a transaction, checks that it is unexpired and unrevoked and that the account is active, revokes the row, and inserts the replacement. Only one concurrent request can consume a refresh token. The frontend should serialize refresh and logout operations.
- Logout revokes the token presented by the client. Other sessions are independent. Already issued access tokens remain usable until they expire for general bearer routes. The profile endpoint also verifies that its user is still active. Changes to roles are reflected in newly issued JWTs.
- Registration assigns only `USER` and stores a BCrypt hash. Duplicate email registration returns the same status and body as successful registration. Login returns the same credentials error for unknown users, wrong passwords, and inactive users.

## Cookies, CSRF, and frontend integration

The refresh token is returned only in the `__Host-s7hab-refresh` cookie. Both it and the `__Host-s7hab-csrf` cookie are `Secure`, `HttpOnly`, host-only, `Path=/`, and `SameSite=Strict`. Use HTTPS in deployed environments and a same-site frontend and API, or proxy the API through the frontend origin.

Use `credentials: "include"` for the CSRF, login, refresh, and logout calls from a separate trusted frontend origin. Read the masked CSRF token from `GET /api/v1/auth/csrf` and set the `X-CSRF-TOKEN` header on the three cookie-related POST endpoints. Keep the CSRF cookie in the client's cookie jar and send the token in the header. Attach the access token in the bearer header only for protected API calls. After a page reload, obtain a CSRF token and use the refresh cookie to request a new access token. Avoid token persistence in browser storage and keep credentials out of HTTP logs.

```mermaid
sequenceDiagram
    participant Client
    participant API as S7hab API
    participant DB as PostgreSQL

    Client->>API: GET /auth/csrf
    API-->>Client: Masked CSRF token and CSRF cookie
    Client->>API: POST /auth/login with CSRF header, cookie and credentials
    API->>DB: Read account and persist refresh token hash
    API-->>Client: Access JWT and HttpOnly refresh cookie
    Client->>API: POST /auth/refresh with CSRF header and cookies
    API->>DB: Lock old token, revoke it and insert replacement
    API-->>Client: New access JWT and replacement refresh cookie
```

## Role-based authorization

Spring Security maps the signed `roles` claim to `ROLE_*` authorities. `/api/v1/admin/**` requires `ADMIN`. `/api/v1/moderation/**` accepts `ADMIN` or `MODERATOR`. These route rules are in place for future handlers. Registration cannot assign elevated roles. The current-user handler resolves the UUID exclusively from the JWT subject. There is no role-management API.

## Test with Postman

Set `baseUrl` to your HTTPS development endpoint, or to `http://localhost:8080` for local loopback testing. Use the same hostname on every request. Select **No Auth** for the public auth requests.

1. Send `POST {{baseUrl}}/api/v1/auth/register` with `Content-Type: application/json` and this example body. Expect `204 No Content`.

   ```json
   {"firstName":"Leila","lastName":"Amrani","email":"leila@example.test","password":"replace-with-a-long-password"}
   ```

2. Send `GET {{baseUrl}}/api/v1/auth/csrf`. In the example below, copy `token` into a local Postman variable named `csrfToken`. Keep the cookie in Postman's cookie jar.

   ```json
   {"headerName":"X-CSRF-TOKEN","token":"<masked-token>"}
   ```

3. Send `POST {{baseUrl}}/api/v1/auth/login` with `X-CSRF-TOKEN: {{csrfToken}}` and the following JSON. Save the returned `accessToken` as a local variable.

   ```json
   {"email":"leila@example.test","password":"replace-with-a-long-password"}
   ```

   The response sets `__Host-s7hab-refresh` and returns a body like:

   ```json
   {"accessToken":"<signed-jwt>","tokenType":"Bearer","expiresIn":900}
   ```

4. Send `GET {{baseUrl}}/api/v1/users/me` with `Authorization: Bearer {{accessToken}}`. Expect your profile and roles. An anonymous request returns `401`.
5. Send `POST {{baseUrl}}/api/v1/auth/refresh` with `X-CSRF-TOKEN: {{csrfToken}}` and the cookies. Replace the access token using the returned JSON. Postman should use the new refresh cookie. Replaying the old refresh cookie results in `401`.
6. Send `POST {{baseUrl}}/api/v1/auth/logout` with the same CSRF header and the current cookies. Expect `204` and a refresh cookie with `Max-Age=0`. A subsequent refresh returns `401`.

If Postman withholds Secure cookies on HTTP, use HTTPS. For a quick loopback-only check, you can explicitly set the `Cookie` request header using the name and value from each `Set-Cookie`, without the attributes. Update the refresh value after each rotation. Keep any captured tokens in private local variables and clear them after the test.
