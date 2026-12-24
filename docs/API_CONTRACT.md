# API Contract

## Overview

Auth Platform exposes stateless HTTP endpoints for user authentication and identity. All requests require `Content-Type: application/json`. All responses are JSON.

**Public endpoints** (no token required): `/auth/signup`, `/auth/login`, `/auth/refresh`, `/auth/logout`, `/actuator/health`  
**Protected endpoints** (require `Authorization: Bearer <token>`): `/auth/me`, all others

---

## Endpoints

### POST /auth/signup

Register a new user and receive a token pair.

**Request:**
```json
{
  "email": "user@example.com",
  "password": "SecurePassword123!"
}
```

**Validation:**
- `email`: required, valid email format, must be unique
- `password`: required, minimum 8 characters

**Response (200 OK):**
```json
{
  "token": "eyJhbGciOiJIUzI1NiJ9...",
  "tokenType": "Bearer",
  "refreshToken": "550e8400-e29b-41d4-a716-446655440000"
}
```

**Errors:**

| Status | Message | Cause |
|--------|---------|-------|
| 400 | Validation failed | Missing/invalid field |
| 409 | Email already registered | Email exists in database |
| 429 | Too many signup attempts | Rate limit exceeded — see [Rate Limiting](#rate-limiting) |
| 500 | An unexpected error occurred | Server error |

**Example:**
```bash
curl -X POST http://localhost:8080/auth/signup \
  -H "Content-Type: application/json" \
  -d '{"email":"user@example.com","password":"SecurePassword123!"}'
```

---

### POST /auth/login

Authenticate an existing user and receive a token pair.

**Request:**
```json
{
  "email": "user@example.com",
  "password": "SecurePassword123!"
}
```

**Validation:**
- `email`: required, valid email format
- `password`: required, non-empty

**Response (200 OK):**
```json
{
  "token": "eyJhbGciOiJIUzI1NiJ9...",
  "tokenType": "Bearer",
  "refreshToken": "550e8400-e29b-41d4-a716-446655440000"
}
```

**Errors:**

| Status | Message | Cause |
|--------|---------|-------|
| 400 | Validation failed | Missing/invalid field |
| 401 | Invalid credentials | Email not found or wrong password (non-enumerating) |
| 429 | Too many login attempts | Rate limit exceeded — see [Rate Limiting](#rate-limiting) |
| 500 | An unexpected error occurred | Server error |

**Example:**
```bash
curl -X POST http://localhost:8080/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"user@example.com","password":"SecurePassword123!"}'
```

---

### POST /auth/refresh

Exchange a valid refresh token for a new token pair (rotates the refresh token).

**Auth:** Not required (refresh token is the credential)

**Request:**
```json
{
  "refreshToken": "550e8400-e29b-41d4-a716-446655440000"
}
```

**Validation:**
- `refreshToken`: required, non-blank

**Response (200 OK):**
```json
{
  "token": "eyJhbGciOiJIUzI1NiJ9...",
  "tokenType": "Bearer",
  "refreshToken": "new-uuid-here"
}
```

The submitted refresh token is immediately revoked; the response contains a new pair. Do not reuse the old refresh token.

A replay of a token that was rotated in the last 10 seconds (`app.refresh-token.reuse-grace-ms`) returns 409 and no tokens: a parallel request already refreshed the session, so use the pair it received. A later replay returns 401 and revokes all of the user's refresh tokens (reuse detection).

**Errors:**

| Status | Message | Cause |
|--------|---------|-------|
| 400 | Validation failed | Missing refreshToken field |
| 401 | Invalid credentials | Token not found, already revoked, or expired |
| 409 | Refresh already in progress | Token was rotated moments ago by a parallel request; the session is still active |
| 500 | An unexpected error occurred | Server error |

**Example:**
```bash
curl -X POST http://localhost:8080/auth/refresh \
  -H "Content-Type: application/json" \
  -d '{"refreshToken":"550e8400-e29b-41d4-a716-446655440000"}'
```

---

### POST /auth/logout

Revoke a refresh token, ending the session.

**Auth:** Not required (refresh token is the credential)

**Request:**
```json
{
  "refreshToken": "550e8400-e29b-41d4-a716-446655440000"
}
```

**Response (204 No Content):** Success — refresh token revoked.

The active JWT access token is NOT revoked (it expires naturally per `app.jwt.expiration-ms`, default 1 hour). Clients should discard the access token on logout.

**Errors:**

| Status | Message | Cause |
|--------|---------|-------|
| 400 | Validation failed | Missing refreshToken field |
| 401 | Invalid credentials | Token not found in database (including a purged one, see [Refresh Token](#refresh-token)) |
| 500 | An unexpected error occurred | Server error |

**Note:** Logout with an already-revoked token returns 204 (idempotent — the session was already ended), until the token is purged.

**Example:**
```bash
curl -X POST http://localhost:8080/auth/logout \
  -H "Content-Type: application/json" \
  -d '{"refreshToken":"550e8400-e29b-41d4-a716-446655440000"}'
```

---

### GET /auth/me

Return the authenticated user's profile from the database.

**Request:**
```
GET /auth/me
```

**Headers:**
```
Authorization: Bearer <token>
```

**Query Parameters:** None

**Auth:** Required — valid JWT Bearer token

**Response (200 OK):**
```json
{
  "id": 42,
  "email": "user@example.com",
  "verified": false,
  "createdAt": "2024-06-19T12:00:00Z"
}
```

**Fields:**
- `id`: User's numeric database ID (JWT subject)
- `email`: User's email address (lowercased)
- `verified`: Whether the user has verified their email (always `false` — email verification not yet implemented)
- `createdAt`: ISO 8601 UTC timestamp of account creation

**Errors:**

| Status | Error | Cause |
|--------|-------|-------|
| 401 | Unauthorized | Missing, invalid, or expired token |
| 500 | An unexpected error occurred | Server-side exception |

**Example curl:**
```bash
curl http://localhost:8080/auth/me \
  -H "Authorization: Bearer <token>"
```

---

### GET /actuator/health

Health check endpoint for load balancers, monitoring, and orchestration systems.

**Auth:** Not required

**Response (200 OK):**
```json
{
  "groups": ["liveness", "readiness"],
  "status": "UP"
}
```

Full component details (DB status, etc.) are shown only to authenticated requests (`management.endpoint.health.show-details=when-authorized`).

**Response (503 Service Unavailable):** If database or other critical components are down.

**Example:**
```bash
curl http://localhost:8080/actuator/health
```

**Use cases:** Docker `HEALTHCHECK`, Kubernetes liveness probes, load balancer health checks.

---

## JWT Access Token Format

**Type:** Bearer token — include in `Authorization` header for protected endpoints

**Algorithm:** HS256 (HMAC SHA-256)

**Payload:**
```json
{
  "sub": "42",
  "email": "user@example.com",
  "iat": 1750000000,
  "exp": 1750003600
}
```

- `sub`: user ID (string)
- `email`: custom claim
- `iat` / `exp`: Unix timestamps (seconds)
- Default TTL: 1 hour (`app.jwt.expiration-ms=3600000`)

**Authorization header:**
```
Authorization: Bearer eyJhbGciOiJIUzI1NiJ9...
```

---

## Refresh Token

An opaque UUID v4. Stored as a SHA-256 hash in the database. TTL: 7 days (`app.refresh-token.ttl-ms=604800000`).

- Rotate on every `/auth/refresh` call — always use the latest token
- Revoked on `/auth/logout`
- Revoked tokens cannot be used again (returns 401, or 409 within 10 seconds of a rotation)
- A scheduled job (`app.refresh-token.purge-interval-ms`, default 1 hour) deletes tokens that have been expired for longer than one token lifetime (`app.refresh-token.ttl-ms`). Replaying a deleted token returns 401 without revoking the user's other tokens

---

## Error Response Format

All errors return a standardized JSON object:

```json
{
  "success": false,
  "error": "Human-readable error message"
}
```

Validation errors include a `details` array:

```json
{
  "success": false,
  "error": "Validation failed",
  "details": [
    "email: must be a well-formed email address",
    "password: size must be between 8 and 2147483647"
  ]
}
```

**Fields:**
- `success`: always `false` for error responses
- `error`: short error message (safe to display to end users)
- `details`: array of field-level messages (validation errors only, omitted otherwise)

---

## Authentication for Protected Routes

For endpoints that require authentication (currently only `GET /auth/me`), include the JWT access token in the header:

```
Authorization: Bearer <access-token>
```

| Condition | Response |
|-----------|----------|
| Valid token | 200 (or endpoint's normal response) |
| Missing header | 401 `{"success":false,"error":"Unauthorized"}` |
| Invalid / expired token | 401 `{"success":false,"error":"Unauthorized"}` |

---

## Rate Limiting

### POST /auth/login

**Policy:** 10 requests per 10 minutes per client IP address.

When the limit is exceeded the server returns:

```
HTTP/1.1 429 Too Many Requests
Retry-After: <seconds>
Content-Type: application/json
```

```json
{
  "success": false,
  "error": "Too many login attempts. Please try again later."
}
```

The `Retry-After` header value is the number of seconds until the rate limit window resets. Clients should respect it before retrying.

**Keying:** Requests are keyed by `remoteAddr` (the direct TCP client IP). Behind a reverse proxy that address is the proxy's, so all clients share one bucket. **Do not set `server.request.header.forwarded.strategy=framework` to work around this:** it takes the client address from `X-Forwarded-For` without checking who sent the header, so anyone who sends a different value per request bypasses the limit. The service ships with `server.request.header.forwarded.strategy=none`, so forwarded headers are ignored on every host; if the property is left unset, Spring Boot turns header handling on by itself on some platforms (such as Kubernetes). Trusted-proxy handling is not supported yet ([#32](https://github.com/tirth6851/auth-service-java/issues/32)).

**Configuration** (overridable via environment):
- `app.ratelimit.login.capacity` — max attempts per window (default: `10`)
- `app.ratelimit.login.refill-period-seconds` — window length in seconds (default: `600`)

### POST /auth/signup

**Policy:** 10 requests per 10 minutes per client IP address. This uses the same Bucket4j mechanism as `/auth/login` but tracks a separate bucket per IP, so exhausting one endpoint's limit does not block the other.

When the limit is exceeded the server returns:

```
HTTP/1.1 429 Too Many Requests
Retry-After: <seconds>
Content-Type: application/json
```

```json
{
  "success": false,
  "error": "Too many signup attempts. Please try again later."
}
```

The `Retry-After` header value is the number of seconds until the rate limit window resets. Clients should respect it before retrying.

**Keying:** Requests are keyed by `remoteAddr` (the direct TCP client IP), same as `/auth/login`.

**Configuration** (overridable via environment):
- `app.ratelimit.signup.capacity` — max attempts per window (default: `10`)
- `app.ratelimit.signup.refill-period-seconds` — window length in seconds (default: `600`)

**Other endpoints** (`/auth/refresh`, `/auth/logout`, `/auth/me`, `/actuator/health`) are not rate-limited.

---

## Data Types

- `string`: JSON string (quoted)
- `integer`: JSON number (unquoted integer)
- `timestamp`: ISO 8601 UTC string (see `spring.jackson.datatype.datetime.write-dates-as-timestamps=false`)

A request body must be a single JSON value: anything after it gets `400 Malformed request body`. The order of fields in responses is not significant.

---

## CORS

Configured via `app.cors.allowed-origins` (comma-separated list).

**Defaults:**
- Allowed origins: `http://localhost:3000`, `http://localhost:5173`
- Allowed methods: `GET, POST, PUT, DELETE, OPTIONS`
- Allowed headers: `Authorization, Content-Type`
- Credentials: allowed

Override per environment:
```properties
# application-prod.properties
app.cors.allowed-origins=https://your-frontend-domain.com
```

---

## Security Headers

The API sends `Strict-Transport-Security: max-age=31536000` on every response. It does not wait for the request to look secure, because TLS usually ends at a proxy and the service ignores forwarded headers. `includeSubDomains` is not set, so other subdomains are unaffected. Browsers ignore this header over plain HTTP, so local development is unaffected. It also sends `X-Content-Type-Options: nosniff` and `X-Frame-Options: SAMEORIGIN`.

The web portal sends these on every route (`web/next.config.ts`):

| Header | Value |
|--------|-------|
| `X-Frame-Options` | `DENY` |
| `Content-Security-Policy` | `frame-ancestors 'none'` |
| `Strict-Transport-Security` | `max-age=31536000` |
| `X-Content-Type-Options` | `nosniff` |
| `Referrer-Policy` | `strict-origin-when-cross-origin` |

---

## Content Negotiation

- **Request**: `Content-Type: application/json`
- **Response**: `Content-Type: application/json`

---

## Versioning

API is at v1 (implicit). Future versions may use path prefix `/api/v2/auth/...` or header-based versioning.
