# CURRENT TASK

## Phase
Phase 3-1 - Extract Member Service from Modular Monolith

## Goal
Extract the existing Member domain into exactly one independently runnable `member-service`, then replace the monolith's direct member-repository access with synchronous REST calls. Preserve existing business behavior while demonstrating the first cross-process failure mode.

## Verified Starting Point (main)
- `settings.gradle.kts` currently includes `common` and `commerce-monolith` only.
- `commerce-monolith` contains Member, Product, Order, Payment, and Notification packages.
- `OrderService.create()` and `OrderService.findAllByMemberId()` directly call `MemberRepository.existsById()`.
- Existing Member HTTP APIs: `POST /api/v1/members`, `GET /api/v1/members/{memberId}`, `POST /api/v1/members/login` (mock login).
- `MemberDataInitializer` seeds `hiro@example.com` outside the test profile.
- The monolith's current dev database is H2 TCP at `jdbc:h2:tcp://localhost/~/mini-commerce` (inspect the actual local H2 server requirement before changing config).
- `commerce-monolith` is the only executable application; `common` is a library.

## Learning Questions
1. What changes when an in-process repository call becomes an HTTP request?
2. Can Order access Member's database or JPA entity after extraction? It must not.
3. What happens if member-service is down, times out, or returns 404?
4. How do separate transactions and test fixtures affect the build?

## Scope
Allowed:
- Add `member-service` as a new Gradle Kotlin DSL Spring Boot executable module.
- Move (not duplicate) member controller, DTO, application, domain, persistence, initialization, tests, and member-specific errors to the new module; preserve HTTP behavior.
- Change `commerce-monolith` minimally to replace Member repository/entity usage with a `MemberClient`/small interface backed by Spring `RestClient`.
- Change monolith integration tests that currently persist Member entities directly. Add focused member-service tests and HTTP client behavior tests.
- Small compatible changes to shared response/error handling, configuration and Gradle files if needed.
- Document a small ADR and record results / unresolved problems.

Not allowed:
- Extract Product, Order, Payment, or Notification services.
- Have the monolith access the member-service DB (directly, via JPA, shared DB tables, or foreign keys).
- Change Payment, Order, Notification business rules unrelated to member validation.

## Required Architecture
```text
Client ---> commerce-monolith:8080 ---> MemberClient (RestClient)
                 |                           |
                 |                           +-- HTTP GET /api/v1/members/{memberId}
                 |                                       |
                 v                                       v
           commerce DB                            member-service:8081
                                                          |
                                                          v
                                                      member DB
```
- `common` may remain a dependency of both processes for response/error contracts. Do not share JPA `Member` entities or repository interfaces.
- Use distinct data stores. For local development, because the repo currently uses H2 TCP, you may preserve that operating model **with separate DB paths** (e.g. `~/mini-commerce` vs `~/mini-commerce-member`). Inspect `application-test.yaml`; tests must not unexpectedly require the external TCP server.
- Do not silently delete or migrate existing `~/mini-commerce` data. Document how member records are populated in the new DB and that old H2 member rows are not authoritative after separation.
- Static member-service URL in config (`http://localhost:8081` by default), NOT service discovery.
- Explicit, configurable connection and response timeouts. Do not introduce retry/circuit-breaker yet.

## Functional Requirements
1. `member-service` launches independently (suggested port 8081), preserves existing signup, member lookup, and mock-login API contracts; seed data only in appropriate development profiles as before.
2. `commerce-monolith` continues to launch independently (suggested port 8080), with existing Product/Order/Payment/Notification behavior intact.
3. On `OrderService.create()` and `findAllByMemberId()`, replace direct `MemberRepository` access with a remote member lookup via `MemberClient` or equivalent small abstraction.
4. Map HTTP 404 from member-service to existing `MEMBER_NOT_FOUND` behavior. Distinguish connectivity errors, timeouts and upstream 5xx from `MEMBER_NOT_FOUND`: return an appropriate service-unavailable response (prefer HTTP 503, `MEMBER_SERVICE_UNAVAILABLE`) using existing common response format. Never return 'member not found' just because the service is down.
5. Do not decrease product stock or create an order if member validation fails (404 or service unavailable). Keep all existing local Order transactions; explain why the remote Member request is not part of the local DB transaction.
6. Avoid eager remote calls at application startup so that monolith can boot even when member-service is temporarily down.
7. Preserve existing Member API functionality in the NEW service; the monolith is not required to proxy `/api/v1/members` in this task.

## Tests & Experiments
- Member API tests (signup, lookup, mock login, duplicate email, invalid requests) pass in `member-service`.
- Existing Order tests use isolated/fake member lookup rather than old `MemberRepository`, and still validate order creation and stock behavior.
- Focused HTTP client tests cover member 200, 404, timeout/connection failure/5xx mapping. Use existing Spring testing facilities where possible; don't add a large dependency stack.
- End-to-end manual smoke check: start both services, register or use a member on member-service, create order via monolith.
- Stop member-service, send a new order request, capture response, logs and confirm no new order / no stock decrease; restart and verify recovery. Don't add retries or fallbacks during this experiment.
- Document running both processes and the separate DB setup.

## Do Not
- No API Gateway, Custom Load Balancer, Eureka, Kafka, Redis, Saga, Outbox, CQRS, Event Sourcing, gRPC, Docker Compose, Kubernetes, @Async, Resilience4j, or premature circuit breaker.
- No new auth design/JWT; mock login remains explicitly non-production.
- No blanket catch that turns server failures into `MEMBER_NOT_FOUND`.
- Do not change `docs/ROADMAP.md` merely to align implementation if the roadmap already covers Phase 3.

## Verification
```bash
./gradlew test
./gradlew build
./gradlew :member-service:bootRun
./gradlew :commerce-monolith:bootRun
```
Run bootRun commands in separate terminals; ensure the documented H2 server prerequisite is satisfied if retaining H2 TCP mode. Manually check successful and failing HTTP flows.

## Done When
- `member-service` is runnable and owns Member persistence.
- `commerce-monolith` has NO direct Member JPA/repository access and calls the member-service over REST.
- Two services use distinct database paths.
- Member 404 and service outage are distinguishable.
- Existing tests adapted, new tests pass and build succeeds.
- A service-down experiment produces concrete logs/response evidence for blog post 5.
- Changed files, test results, actual constraints, architecture decision and problems deferred are reported in Korean.

## Report Format
```
Summary
Changed files
Verification (commands and actual results)
Architecture before/after
Failure experiment (404 vs connection failure vs timeout)
Not done / risks
Next suggested task
```
