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

## Layout

```
src/main/java/com/gramam/api/
  schemes/{controller,service,model,exception}   schemes feature
  common/web/                                                  shared error handling
src/main/resources/application.yml
src/test/java/com/gramam/api/                                  tests (mirrors main)
```

## Conventions

- Every PR adds a detailed entry to [CHANGELOG.md](CHANGELOG.md).
- New behaviour ships with unit tests.
