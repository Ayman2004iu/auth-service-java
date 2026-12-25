# Environments & Configuration

## 1. Configuration Hierarchy

Properties are loaded in this order (later overrides earlier):

1. `application.properties` (default, bundled).
2. `application-{profile}.properties` (environment-specific, bundled, e.g., `dev`, `prod`).
3. Environment variables (highest priority, injected at runtime).

The active profile is controlled by `SPRING_PROFILES_ACTIVE` (or `--spring.profiles.active`).

---

## 2. Local Development

**Profile:** `default` (no profile suffix) or `dev`.

### `application.properties`

```properties
spring.application.name=auth-platform
server.port=8080

# Ignore forwarded headers
server.request.header.forwarded.strategy=none

# H2 Database
spring.datasource.url=jdbc:h2:mem:authdb
spring.datasource.driver-class-name=org.h2.Driver
spring.datasource.username=sa
spring.datasource.password=

# JPA - dev uses ddl-auto, not Flyway migrations
spring.jpa.hibernate.ddl-auto=update
spring.jpa.show-sql=false
spring.flyway.enabled=false

# H2 Console (disabled by default; enable via dev profile)
spring.h2.console.enabled=false

# JWT - HS256 requires >=32 char secret
app.jwt.secret=${JWT_SECRET}
app.jwt.expiration-ms=3600000

# Refresh token & rate limiting defaults
app.refresh-token.ttl-ms=604800000
app.refresh-token.reuse-grace-ms=10000
app.refresh-token.purge-interval-ms=3600000
app.cors.allowed-origins=http://localhost:3000,http://localhost:5173
spring.jackson.datatype.datetime.write-dates-as-timestamps=false

app.ratelimit.login.capacity=10
app.ratelimit.login.refill-period-seconds=600
app.ratelimit.signup.capacity=10
app.ratelimit.signup.refill-period-seconds=600

# Actuator - Health check endpoint
management.endpoints.web.exposure.include=health
management.endpoint.health.show-details=when-authorized
```

### `application-dev.properties`

```properties
spring.h2.console.enabled=true
spring.h2.console.path=/h2-console
```

### Startup

```bash
export JWT_SECRET="dev-secret-minimum-32-characters-1234"

mvn spring-boot:run

# Or
java -jar target/auth-platform-0.0.1-SNAPSHOT.jar
```

### Access

| Resource | URL |
|---|---|
| API | `http://localhost:8080` |
| H2 Console (when dev profile is active) | `http://localhost:8080/h2-console` |

**H2 Database Credentials:**

- JDBC URL: `jdbc:h2:mem:authdb`
- Username: `sa`
- Password: Empty (no password).

---

## 3. Testing (CI/CD)

No `application-test.properties` file exists in `src/main/resources`.

The `src/test/resources/application.properties` file already defines a test JWT secret, so no `JWT_SECRET` environment variable needs to be exported when running tests.

### Run Tests

```bash
mvn test
```

---

## 4. Production

**Profile:** `prod`.

### Environment Variables

```bash
SPRING_PROFILES_ACTIVE=prod
JWT_SECRET=<strong-random-secret-min-32-chars>

POSTGRES_JDBC_URL=jdbc:postgresql://<host>:5432/<db>
POSTGRES_USER=<db-user>
POSTGRES_PASSWORD=<db-password>
```

### `application-prod.properties`

```properties
spring.application.name=auth-platform
server.port=8080

# OpenAPI / Swagger - disabled in production
springdoc.api-docs.enabled=false
springdoc.swagger-ui.enabled=false

# PostgreSQL Database
spring.datasource.url=${POSTGRES_JDBC_URL}
spring.datasource.driver-class-name=org.postgresql.Driver
spring.datasource.username=${POSTGRES_USER}
spring.datasource.password=${POSTGRES_PASSWORD}

# HikariCP
spring.datasource.hikari.maximum-pool-size=${HIKARI_MAX_POOL_SIZE:5}
spring.datasource.hikari.connection-timeout=${HIKARI_CONNECTION_TIMEOUT_MS:20000}
spring.datasource.hikari.max-lifetime=${HIKARI_MAX_LIFETIME_MS:1500000}

# JPA & Flyway
spring.jpa.hibernate.ddl-auto=validate
spring.jpa.show-sql=false
spring.flyway.enabled=true
spring.flyway.locations=classpath:db/migration

# JWT
app.jwt.secret=${JWT_SECRET}
app.jwt.expiration-ms=900000

# Refresh token
app.refresh-token.ttl-ms=604800000

# Actuator - Health check endpoint
management.endpoints.web.exposure.include=health
management.endpoint.health.show-details=when-authorized
```

### Startup

```bash
java -jar auth-platform-0.0.1-SNAPSHOT.jar --spring.profiles.active=prod
```

### Production Assumptions

- **Reverse Proxy:** Nginx enforces HTTPS and handles SSL/TLS termination.
- **Secrets Management:** Secrets are managed through HashiCorp Vault, AWS Secrets Manager, or an equivalent solution.
- **Database:** Persistent PostgreSQL database or managed PostgreSQL service.
- **H2:** Not used in production.
- **Horizontal Scaling:** The application is stateless, allowing any instance to validate JWTs.

---

## 5. Production HikariCP Connection Pool

The `prod` profile uses a conservative database connection pool.

These three settings are configurable through environment variables. Defaults apply when an override is not supplied.

| Property | Environment Variable | Default | Purpose |
|---|---|---|---|
| `spring.datasource.hikari.maximum-pool-size` | `HIKARI_MAX_POOL_SIZE` | `5` | Maximum connections per application instance. |
| `spring.datasource.hikari.connection-timeout` | `HIKARI_CONNECTION_TIMEOUT_MS` | `20000 ms (20 s)` | Maximum wait to acquire a connection. |
| `spring.datasource.hikari.max-lifetime` | `HIKARI_MAX_LIFETIME_MS` | `1500000 ms (25 min)` | Maximum lifetime of a pooled connection. |

### Pool Tuning Guidelines

- Tune the pool size based on query load, PostgreSQL's connection budget, and the number of application instances.
- Set `max-lifetime` below database or proxy connection limits.
- These overrides only apply when the `prod` profile is active.

---

## 6. Configuration Reference

### Core Properties

| Property | Default | Type | Description |
|---|---|---|---|
| `spring.application.name` | `auth-platform` | string | Application name. |
| `server.port` | `8080` | int | HTTP port. |
| `server.request.header.forwarded.strategy` | `none` | string | Ignore `X-Forwarded-*` headers. Keep it `none` until trusted-proxy handling exists (#32). Was `server.forward-headers-strategy` before Boot 4.2; remove any override of the old name (including `SERVER_FORWARD_HEADERS_STRATEGY`), because startup fails when both are set. |
| `app.jwt.secret` | `${JWT_SECRET}` | string | HS256 secret, minimum 32 characters. |
| `app.jwt.expiration-ms` | `3600000` (900000 in prod) | long | Access token TTL in milliseconds. |
| `app.refresh-token.ttl-ms` | `604800000` | long | Refresh token TTL in milliseconds (7 days). Defined in `application.properties`. |
| `app.refresh-token.reuse-grace-ms` | `10000` | long | Grace window for rotated refresh token replays. |
| `app.refresh-token.purge-interval-ms` | `3600000` | long | Delay between runs of the job that deletes refresh tokens expired for longer than one `app.refresh-token.ttl-ms`, in milliseconds. Must be greater than 0. First run is 60 seconds after startup. |
| `app.cors.allowed-origins` | `http://localhost:3000,http://localhost:5173` | string | Comma-separated allowed CORS origins. |
| `app.ratelimit.login.capacity` | `10` | int | Login rate-limit bucket capacity. |
| `app.ratelimit.login.refill-period-seconds` | `600` | int | Login rate-limit refill window in seconds. |
| `app.ratelimit.signup.capacity` | `10` | int | Signup rate-limit bucket capacity. |
| `app.ratelimit.signup.refill-period-seconds` | `600` | int | Signup rate-limit refill window in seconds. |
| `spring.jpa.hibernate.ddl-auto` | `update` (validate in prod) | string | Schema handling mode. |
| `spring.flyway.enabled` | `false` (`true` in prod) | boolean | Flyway migration execution. |

**Forwarded Headers Note:**

The configuration uses `server.request.header.forwarded.strategy`.

The previous property name was `server.forward-headers-strategy` before Boot 4.2. Remove any override of the old name, including `SERVER_FORWARD_HEADERS_STRATEGY`, because startup fails when both are set.

### Database & API Documentation Properties

| Property | Default / Production | Type | Description |
|---|---|---|---|
| `spring.datasource.url` | `jdbc:h2:mem:authdb` / `${POSTGRES_JDBC_URL}` | string | JDBC connection URL. |
| `spring.datasource.driver-class-name` | `org.h2.Driver` / `org.postgresql.Driver` | string | JDBC driver class. |
| `spring.datasource.username` | `sa` / `${POSTGRES_USER}` | string | Database username. |
| `spring.datasource.password` | Empty / `${POSTGRES_PASSWORD}` | string | Database password. |
| `springdoc.api-docs.enabled` | Default / `false` (prod) | boolean | OpenAPI specification exposure. |
| `springdoc.swagger-ui.enabled` | Default / `false` (prod) | boolean | Swagger UI exposure. |

---

## 7. Secret Management

### Development

- Provide a value of at least 32 characters through `JWT_SECRET`.
- Never use production secrets locally.

### Production

- Never commit real secrets to Git.
- Store secrets in HashiCorp Vault, AWS Secrets Manager, or a similar service.
- Inject secrets at runtime through environment variables.
- Rotate secrets periodically by updating Vault and restarting the application.

### Example: Vault Injection (HashiCorp)

Retrieve the production secret:

```bash
vault kv get secret/auth-platform/prod
```

Example output:

```text
key=JWT_SECRET, value=<actual-secret>
```

Export the secret and start the application:

```bash
export JWT_SECRET=$(vault kv get -field=JWT_SECRET secret/auth-platform/prod)

java -jar auth-platform.jar --spring.profiles.active=prod
```

---

## 8. Database Migration

### Default / Development

```properties
spring.flyway.enabled=false
spring.jpa.hibernate.ddl-auto=update
```

### Production

```properties
spring.flyway.enabled=true
spring.flyway.locations=classpath:db/migration
spring.jpa.hibernate.ddl-auto=validate
```

**Important:** Flyway migrations run automatically when the application starts with the `prod` profile active. There is no need to run database migrations manually before deploying new application code.

---

## 9. Deployment Assumptions

| Component | Deployment Approach |
|---|---|
| Container | Docker/Kubernetes or VM-based deployment. |
| Reverse Proxy | Nginx/HAProxy terminates HTTPS. |
| Load Balancer | Directs traffic to multiple application instances. |
| Logging | Centralized logging (ELK, CloudWatch, DataDog). |
| Monitoring | Health checks at `/actuator/health`. |
| Database | Managed PostgreSQL service. |

---

## 10. Actuator Configuration

Spring Boot Actuator health endpoint is configured in:

- `application.properties`
- `application-prod.properties`

### Exposed Endpoints

Only the `health` endpoint is exposed.

```properties
management.endpoints.web.exposure.include=health
management.endpoint.health.show-details=when-authorized
```

### Health Check Endpoint

```bash
curl http://localhost:8080/actuator/health
```

**Example Response (anonymous caller):**

```json
{
  "status": "UP"
}
```

Health details and component information are only shown to authorized callers because `management.endpoint.health.show-details` is set to `when-authorized`.
