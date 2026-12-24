# Changelog

## 0.1.0 (draft, not yet released)

First tagged release of the self-hostable authentication service. **Unaudited:** it has not had an
independent security review.

### Added

- `POST /auth/signup`, `POST /auth/login`, `POST /auth/refresh`, `POST /auth/logout`, `GET /auth/me` and
  `GET /actuator/health`.
- BCrypt password hashing. Login returns the same `401` for an unknown email and a wrong password.
- Access tokens (JWT): 1 hour by default, 15 minutes in the `prod` profile.
- Refresh tokens: 7-day lifetime, stored only as a SHA-256 hash, rotated on every use. Replaying a revoked
  token revokes all of that user's active refresh tokens; a replay within 10 seconds of a rotation gets
  `409` and no tokens instead.
- Scheduled cleanup of long-expired refresh tokens.
- Per-IP rate limiting on signup and login, with `429` and `Retry-After`.
- One JSON error shape without stack traces or internals.
- H2 in memory for development and tests; PostgreSQL with Flyway migrations in `prod`.
- Dockerfile, Docker Compose file, Render blueprint, Swagger UI outside `prod`, and a Bruno API collection.
- Optional Next.js web portal in [`web/`](web/) with signup, login and logout.

### Known limitations

- Access tokens are signed with one shared secret. Anyone holding `JWT_SECRET` can verify and forge them.
- Access tokens cannot be revoked before they expire. Logout revokes the refresh token only.
- No TLS in the application. Terminate TLS at a reverse proxy or load balancer.
- Rate limiting is per instance and keyed on the socket address. Behind a reverse proxy all clients share
  one limit, and several replicas multiply it. There is no shared store or trusted-proxy handling.
- Signup returns `409` for an email that is already registered, so registered emails can be discovered.
- Password policy is minimal (8 characters). BCrypt strength is the library default (10).
- No password reset or email verification (`verified` is always `false`).
- No account lockout, audit logging, or access-token denylist.
- No sessions or devices API, and no roles or scopes.
- The H2 console is for local development only. It is off by default and must stay off on shared hosts.

See [README](README.md#security-notes) and [SECURITY.md](SECURITY.md) for details.
