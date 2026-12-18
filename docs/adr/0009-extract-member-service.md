# ADR-0009: Extract Member Service as the First Microservice

## Status

Accepted

## Context

Phase 3 starts splitting the monolith. Member is the first candidate: it has no outgoing dependencies and only one caller inside the monolith. Before this change, `OrderService` called `MemberRepository.existsById()` directly, sharing one process, one transaction and one database with Member.

We want to see what changes when that in-process repository call becomes a network call.

## Decision

- Add `member-service` as a separate Gradle module and Spring Boot application on port **8081**. Move the Member controller, service, domain, DTOs, repository, data initializer and API tests there (`com.minicommerce.member`). Public API contracts are unchanged:
  - `POST /api/v1/members`
  - `GET /api/v1/members/{memberId}`
  - `POST /api/v1/members/login` (mock login)
- `commerce-monolith` stays on port **8080** and no longer contains any Member entity, repository or JPA access.
- **Data ownership:** member-service owns `~/mini-commerce-member`. The monolith keeps `~/mini-commerce`. Both run on the same local H2 TCP server but are separate databases; no shared tables, no foreign keys.
- `common` is shared only for the `ApiResponse` / `ErrorResponse` contract.
- `OrderService.create()` and `findAllByMemberId()` call `MemberClient.verifyMemberExists()`, a small Spring `RestClient` wrapper for `GET /api/v1/members/{id}`.
  - Address is static (`member-service.base-url`), not discovered.
  - `connect-timeout: 1s`, `read-timeout: 2s`, configurable.
  - No retry, no fallback, no circuit breaker.
- **Error policy:**

| member-service result | monolith response |
|---|---|
| 200 | continue |
| 404 with body `error.code = MEMBER_NOT_FOUND` | 404 `MEMBER_NOT_FOUND` |
| 404 without that code (wrong URL or route) | 503 `MEMBER_SERVICE_UNAVAILABLE` |
| connection refused, timeout, 5xx, other errors | 503 `MEMBER_SERVICE_UNAVAILABLE` |

  "Service down" or "wrong address" must never be reported as "member not found": the monolith simply does not know.
- The member check runs first in `create()`, before any stock change, so a failed check leaves no local changes.

## Why the remote call is not part of the Order transaction

A DB transaction covers only the monolith's database connection. The HTTP request to member-service is a separate process with its own transaction that has already committed (or never started) by the time we get the response. A local rollback cannot undo anything there, and member-service cannot join our transaction. The member check is therefore only a precondition read, not part of an atomic unit.

So `OrderService.create()` is not `@Transactional`. It calls member-service first, with no transaction open, and then opens the order transaction with `TransactionTemplate` for the stock and order writes. Otherwise a slow member-service would hold a DB connection for up to connect + read timeout on every order, and enough slow requests would exhaust the connection pool for every other API.

## Local setup

Prerequisite: an H2 TCP server on port 9092 that may create new databases (needed once for `~/mini-commerce-member`):

```bash
java -cp <h2-2.4.240.jar> org.h2.tools.Server -tcp -tcpPort 9092 -ifNotExists
```

Then, in separate terminals:

```bash
./gradlew :member-service:bootRun      # 8081
./gradlew :commerce-monolith:bootRun   # 8080
```

The monolith boots even when member-service is down: no remote call happens at startup.

Tests use in-memory H2 (`application-test.yaml`) and need no external server.

### Existing data

`~/mini-commerce` still contains the old `members` table. It is not deleted or migrated and is **no longer authoritative**: the monolith never reads it. member-service starts with an empty database and seeds `hiro@example.com` outside the `test` profile. Existing orders keep their `memberId` values, which may not match IDs in the new member database.

## Consequences

Positive:

- Member has its own process, code and data; the monolith can no longer reach into Member tables.
- The member-service failure mode is explicit and distinguishable (404 vs 503).

Negative / trade-offs:

- Every order creation and order listing now depends on member-service being up. If it is down, ordering stops (503).
- A network round trip and timeouts are added to each call.
- A slow member-service still makes each order request slow (up to connect + read timeout), even though it no longer holds a DB connection.
- The existence check is not atomic with order creation: a member deleted right after the check still gets an order.
- Base URL is hardcoded per environment.

Watch later:

- Phase 4: route external traffic through a custom gateway.
- Phase 5/6: multiple member-service instances, load balancing and discovery instead of a static URL.
- Phase 10: retry, circuit breaker and fallback for this call.

## Alternatives Considered

- Keep sharing the database and only move code: hides the real separation problem.
- Proxy `/api/v1/members` through the monolith: unnecessary before the gateway phase.
- Map every failure to `MEMBER_NOT_FOUND`: wrong; a down service is not proof of a missing member.
