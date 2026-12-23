# Changelog

All notable changes are recorded here. Every PR adds an entry under **Unreleased**.

## [Unreleased]

### Added
- **Auth API: sign in with a mobile number and a one-time code** (no passwords, no email). It replaces the app's
  test mode: `gramam-ui` now signs in through these endpoints.
  - Endpoints under `/api/v1/auth`: `POST otp/send`, `POST otp/verify`, `POST refresh`, `POST logout` (public) and
    `GET me`, `PUT profile` (need `Authorization: Bearer <accessToken>`). Details and examples are in the README.
  - **Rules enforced by the API** (all configurable under `gramam.auth`): a code is 6 random digits, valid 5 minutes and
    usable once; 30 seconds between codes and at most 5 per hour per number; 5 wrong codes lock the number for 15 minutes;
    one account per number. Codes are stored only as a keyed hash (HMAC-SHA256 bound to the number) and compared in constant time.
  - **Sessions**: a 15-minute access token (signed JWT, HS256; it carries only the user id) and a 30-day refresh token
    that works once. Each refresh returns a new refresh token; replaying an old one ends that whole sign-in chain.
    Refresh tokens are stored as SHA-256 hashes. `logout` ends the sign-in and never fails.
  - **Errors** are RFC 9457 problem details with a stable `code` (`invalid_phone`, `otp_incorrect`, `otp_expired`,
    `too_many_requests`, `locked`, `delivery_failed`, `token_expired`, `session_expired`, `duplicate`, `invalid_profile`)
    plus `retryAfterSeconds` (also the `Retry-After` header) and `attemptsLeft` where they apply. An expired access
    token is `token_expired` (refresh and retry); a missing or bad one is `session_expired`.
  - **SMS**: the `OtpSender` interface is the one place for a real provider. With the `dev` profile
    (`mvn spring-boot:run -Dspring-boot.run.profiles=dev`) `LoggingOtpSender` prints `[DEV SMS] Code for +91...` in the
    console. Without it, `UnconfiguredOtpSender` refuses to send (502 `delivery_failed`) so nobody is told a code was
    sent when it was not, and codes can never reach a production log.
  - **Storage is in memory** (`InMemoryUserRepository`, `InMemoryRefreshTokenRepository`, and the code state in
    `OtpService`): restarting the API forgets every user and ends every session. The repositories are interfaces to
    swap for a database.
  - `GRAMAM_AUTH_SECRET` (at least 32 characters) signs tokens and hashes codes. When it is not set, a random key is
    made at startup (and a warning is logged), which is fine for development.
  - CORS: `GRAMAM_CORS_ORIGINS` (or `gramam.cors.allowed-origin-patterns`) lists browser origins; the `dev` profile allows
    `http://localhost:*` and `http://127.0.0.1:*` for the app's web build. Native apps do not need CORS.
  - Dependencies: `spring-boot-starter-security`, `spring-boot-starter-security-oauth2-resource-server` and, for tests,
    `spring-boot-starter-security-test`.
  - Tests (52 new, 66 in all): code rules (`OtpServiceTests`), accounts, profile validation and refresh-token rotation and
    replay (`AuthServiceTests`), and the whole flow over HTTP with real security and a controllable clock
    (`AuthApiIntegrationTests`: error shapes, expired tokens, protected-by-default paths, CORS, the code never in a response).
  - Checked by hand against a running API and the app's web build: wrong code, real code from the console, profile, log out and
    back in as a returning user, API stopped (app keeps the saved session and says so), API restarted (app signs out quietly).

### Changed
- **Security is now on for the whole API.** Everything needs a valid access token except the sign-in endpoints,
  `GET /api/v1/schemes` and `GET /api/v1/schemes/{id}` (still public, as before) and `/actuator/health` and `/actuator/info`.
  A new endpoint is protected until it is added to the allow-list in `SecurityConfig` on purpose.
- `ApiExceptionHandler` renders `AuthException` (status from the error code, `code` member, `Retry-After`).
- `application.yml` has the `gramam.auth` and `gramam.cors` settings; `application-dev.yml` is new.
- `SchemeControllerTests` import the real security configuration, so they also prove schemes stay public.

### Not included yet
- A real SMS provider (MSG91, Twilio...), a database, a village list (the API only checks that a village key looks like
  `name|district|state`), per-IP rate limiting, and "sign out everywhere".

### Changed
- **Schemes API simplified** (follow-up to the mock schemes API):
  - `GET /api/v1/schemes` now returns every scheme as a plain JSON array. Paging (`page`, `size`, the `PagedResponse` wrapper) and the `level`, `state`, `category` and `q` filters are removed.
  - Removed `GET /api/v1/schemes/categories`; it only existed to populate filter dropdowns.
  - Mock data now lives in `SchemeService` instead of a separate `MockSchemeProvider` class. `SchemeProvider`, `MockSchemeProvider`, `SchemeQuery`, `SchemeSummary` and `PagedResponse` are deleted, as is the `gramam.schemes.provider` setting.
  - To integrate MyScheme, replace the sample list in `SchemeService` and keep `getAll()` and `getById()`.
  - Tests rewritten for the smaller surface: service (data integrity, lookup, not found), controller slice, and end-to-end MockMvc (schemes tests go from 32 to 11).
  - README updated for the two endpoints and the new layering.

### Added
- **Schemes API (mock data)**: `GET /api/v1/schemes` (filters `level`, `state`, `category`, `q`; paging `page`, `size`), `GET /api/v1/schemes/{id}` and `GET /api/v1/schemes/categories`.
  - Layers: `SchemeController`, `SchemeService` and `SchemeProvider` under `com.gramam.api.schemes` (superseded by the simplification above).
  - `MockSchemeProvider` serves 12 sample schemes (8 central, 4 state: Karnataka, Tamil Nadu, Maharashtra, Telangana). It is selected by `gramam.schemes.provider: mock` (the default). The data is illustrative and not authoritative.
  - A `state` filter returns that state's schemes plus central schemes; combine with `level=STATE` for the state's own schemes only.
  - Models: `Scheme` (detail), `SchemeSummary` (list item), `SchemeQuery` (filters; blank values are ignored), `PagedResponse<T>`.
  - `ApiExceptionHandler` returns RFC 9457 problem details: 404 for an unknown scheme id, 400 for an invalid `level` or out-of-range paging (`page` < 0, `size` outside 1-100).
  - README: endpoint reference and how to add the MyScheme provider.
  - Tests (32 new): provider filters and sorting, service paging edge cases (past the end, integer overflow, empty), controller parameters and error responses, and end-to-end MockMvc tests.
- Initial Spring Boot 4.1.2 service on Java 25 (LTS), built with Maven.
- Dependencies: `spring-boot-starter-webmvc`, `spring-boot-starter-validation`, `spring-boot-starter-actuator`.
- `application.yml`: virtual threads enabled, graceful shutdown, `PORT` env override (default 8080), actuator `health` and `info` exposed with liveness/readiness probes.
- Tests: application context load, and `/actuator/health` plus liveness/readiness probes report `UP`.
- README with run, test and build instructions.
