# gramam-api

Backend service for Gramam (companion to [gramam-ui](https://github.com/Pradhyumna18/gramam-ui)).

| | |
|---|---|
| Language | Java 25 (LTS) |
| Framework | Spring Boot 4.1.2 (Spring Framework 7) |
| Build | Maven 3.9+ |
| Package | `com.gramam.api` |

## Prerequisites

JDK 25 (e.g. [Temurin 25](https://adoptium.net/temurin/releases/?version=25)) and Maven 3.9+. Check with `java -version` and `mvn -v`.

## Run

```bash
mvn spring-boot:run          # starts on http://localhost:8080 (override with PORT=9000)
```

Health checks:

- `GET /actuator/health`
- `GET /actuator/health/liveness`
- `GET /actuator/health/readiness`

## Test and build

```bash
mvn verify                   # compiles, runs unit tests, builds target/gramam-api-*.jar
java -jar target/gramam-api-0.0.1-SNAPSHOT.jar
```

## Schemes API

Government schemes (central and state), served from built-in **mock data** for now. The plan is to
integrate the MyScheme APIs later without changing the endpoints.

| Endpoint | Description |
|---|---|
| `GET /api/v1/schemes` | All schemes as a JSON array. No paging, filtering or search. |
| `GET /api/v1/schemes/{id}` | Full scheme detail: description, eligibility, benefits, documents required, application link. |

Notes:

- Errors are RFC 9457 problem details; an unknown id returns 404.
- The sample data is illustrative, not authoritative. Do not show it to end users as official information.

```bash
curl localhost:8080/api/v1/schemes
curl localhost:8080/api/v1/schemes/pm-kisan
```

### Layers and swapping in MyScheme

```
SchemeController  ->  SchemeService
  HTTP                  mock data lives here (SCHEMES list)
```

To integrate MyScheme, replace the `SCHEMES` list in `SchemeService` with calls to the MyScheme API
(mapping responses into `Scheme`) and keep `getAll()` and `getById()`.

## Auth API

Sign in with a **mobile number and a one-time code** (no passwords, no email). Used by `gramam-ui`.

| Endpoint | Auth | Body | Answer |
|---|---|---|---|
| `POST /api/v1/auth/otp/send` | none | `{"phone":"9876543210"}` | `{"expiresInSeconds":300,"resendAfterSeconds":30}` |
| `POST /api/v1/auth/otp/verify` | none | `{"phone":"9876543210","code":"123456"}` | `{"accessToken","refreshToken","profile","isNewUser"}` |
| `GET /api/v1/auth/me` | Bearer | | the profile |
| `PUT /api/v1/auth/profile` | Bearer | `{"name","villageKey","language"}` | the profile (once; a second time is 409) |
| `POST /api/v1/auth/refresh` | none | `{"refreshToken"}` | `{"accessToken","refreshToken","profile"}` |
| `POST /api/v1/auth/logout` | none | `{"refreshToken"}` | 204 |

The profile is `{id, phone, name, villageKey, language, profileComplete}`; `name`, `villageKey` and `language` are `null`
until it is completed. `phone` is 10 digits (first digit 6 to 9, no `+91`), `villageKey` is `name|district|state` and `language` is
`en` or `te`.

```bash
mvn spring-boot:run -Dspring-boot.run.profiles=dev        # codes are printed in this console
curl -X POST localhost:8080/api/v1/auth/otp/send -H 'Content-Type: application/json' -d '{"phone":"9876543210"}'
# console: [DEV SMS] Code for +919876543210: 482913
curl -X POST localhost:8080/api/v1/auth/otp/verify -H 'Content-Type: application/json' -d '{"phone":"9876543210","code":"482913"}'
curl localhost:8080/api/v1/auth/me -H 'Authorization: Bearer <accessToken>'
```

### Rules (set under `gramam.auth`)

| Rule | Value |
|---|---|
| Code | 6 random digits, valid 5 minutes, works once; stored only as a keyed hash |
| Resend | 30 seconds between codes, at most 5 per hour per number |
| Wrong tries | 5, then the number is locked for 15 minutes (even the right code is refused) |
| Accounts | one per mobile number |
| Access token | signed JWT, 15 minutes, holds only the user id |
| Refresh token | 30 days, **works once**; each refresh returns a new one; replaying an old one ends that sign-in chain |

### Errors

Problem details (`application/problem+json`) with a stable `code`:

```json
{"status":400,"title":"Incorrect code","detail":"The code is not correct.","code":"otp_incorrect","attemptsLeft":4}
```

| `code` | Status | When |
|---|---|---|
| `invalid_phone` | 400 | not a valid 10-digit mobile number |
| `otp_incorrect` | 400 | wrong code; `attemptsLeft` says how many tries remain |
| `otp_expired` | 400 | no code, expired, or already used |
| `too_many_requests` | 429 | too soon or too many codes; `retryAfterSeconds` and `Retry-After` |
| `locked` | 429 | too many wrong codes; `retryAfterSeconds` and `Retry-After` |
| `delivery_failed` | 502 | the SMS could not be sent (also when no provider is set up and the `dev` profile is off) |
| `token_expired` | 401 | the access token is old: call `refresh`, then retry |
| `session_expired` | 401 | missing or invalid token, or an unknown or used refresh token: sign in again |
| `duplicate` | 409 | the profile is already complete |
| `invalid_profile` | 400 | bad name (2 to 60 letters), village key or language |

### Settings

| Setting (environment variable) | Meaning |
|---|---|
| `gramam.auth.secret` (`GRAMAM_AUTH_SECRET`) | At least 32 characters; signs tokens and hashes codes. If unset, a random key is made at startup, so **every restart ends all sessions**. |
| `gramam.cors.allowed-origin-patterns` (`GRAMAM_CORS_ORIGINS`) | Browser origins allowed to call the API (a web build). The `dev` profile allows `http://localhost:*`. Native apps need none. |
| `gramam.auth.*` | `access-token-ttl`, `refresh-token-ttl`, `otp-ttl`, `otp-resend-after`, `otp-max-sends-per-hour`, `otp-max-wrong-tries`, `otp-lock-duration` |

### Before this goes anywhere real

- **Storage is in memory**: restarting the API forgets all users and sessions, and it cannot run as several copies. Implement
  `UserRepository` and `RefreshTokenRepository` on a database, and move the code state of `OtpService` to a shared store.
- **No SMS provider yet.** Implement `OtpSender` (MSG91, Twilio...), activate it with its own profile, and delete nothing else.
  Without the `dev` profile the API refuses to send, on purpose. Never log codes in production.
- Set `GRAMAM_AUTH_SECRET`, serve the API over HTTPS only, and add per-IP rate limiting (limits today are per number).
- Security is on for everything: only the sign-in endpoints, the schemes endpoints and the health endpoints are public.

### Layers

```
AuthController -> AuthService -> OtpService (rules, OtpSender)
                              -> SessionService (refresh tokens) -> TokenService (JWT)
                              -> UserRepository / RefreshTokenRepository (in memory)
SecurityConfig: stateless bearer tokens, CORS, JSON errors for 401
```

## Layout

```
src/main/java/com/gramam/api/
  schemes/{controller,service,model,exception}   schemes feature
  auth/{controller,service,model,exception,repository,sms,config}   sign-in feature
  common/web/                                                  shared error handling
src/main/resources/application.yml, application-dev.yml
src/test/java/com/gramam/api/                                  tests (mirrors main)
```

## Conventions

- Every PR adds a detailed entry to [CHANGELOG.md](CHANGELOG.md).
- New behaviour ships with unit tests.
