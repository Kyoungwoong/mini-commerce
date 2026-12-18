# Prompt 007 - Extract the First Member Microservice

## Current Phase
Phase 3-1 - Service Separation: Member

## Goal
Extract ONLY the Member domain from `commerce-monolith` into an independently running `member-service`. Make `OrderService` verify members using REST instead of `MemberRepository`. Preserve the monolith as the home of Product, Order, Payment, Notification.

## Context
Repo: `Kyoungwoong/mini-commerce`.
Actual main-branch findings:
- Root Gradle includes only `common` and `commerce-monolith`.
- MemberController provides POST `/api/v1/members`, GET `/api/v1/members/{memberId}`, POST `/api/v1/members/login`.
- `OrderService` directly uses `MemberRepository.existsById()` in `create()` and `findAllByMemberId()`.
- `MemberDataInitializer` creates a demo account outside the test profile.
- Current dev H2 URL uses `jdbc:h2:tcp://localhost/~/mini-commerce`.

Read BEFORE making changes:
- `AGENTS.md`
- `docs/ROADMAP.md`
- `docs/CODE_REVIEW_RULES.md`
- `tasks/CURRENT_TASK.md` (authoritative detailed specification)
- relevant ADRs, Member/Order source, app configuration and ALL affected integration tests

## Scope
Modify the minimum necessary set of:
- `settings.gradle.kts`, relevant Gradle files and configuration
- new `member-service/**`
- Member-related code under `commerce-monolith/**` (move/remove old ownership)
- monolith `OrderService` and a small REST integration adapter
- affected tests, an ADR and concise test/run instructions

Do not alter unrelated domains.

## Requirements
1. Add executable `member-service` on an independent port (prefer 8081) and a separate database. Move the existing Member implementation and tests without changing public API contracts unnecessarily.
2. Keep `commerce-monolith` on its own port (prefer 8080). Remove any direct runtime/dependency access from it to Member Repository / JPA entities. Keep `common` as shared API response model only.
3. Implement a minimal configurable `MemberClient` based on Spring `RestClient` for `GET /api/v1/members/{id}`. Replace both Order member existence checks with it.
4. Distinguish member 404 (preserve MEMBER_NOT_FOUND) from member service unreachable/timeout/upstream failure (prefer 503 MEMBER_SERVICE_UNAVAILABLE). Add sensible explicit connect/read timeouts, but no automatic retry.
5. The Order creation transaction remains local. Perform member check before product stock changes. Never perform direct queries to the separate Member database from the monolith.
6. Current app uses H2 TCP: keep separate physical DB paths, don't silently delete/change local user data, and make the H2 server prerequisite explicit. Tests must not require manually running the external server.
7. Update legacy Order integration tests currently writing Member entities directly. Provide focused remote-client response/error tests, Member API tests in new module, and a short manual two-process smoke-test procedure.
8. Make an ADR explaining the split, ownership, REST contract, timeout/error policy, tradeoffs and reasons this is an intentional first learning step.
9. Capture blog evidence: before/after call graph; successful HTTP order; member-service-down order response; why Order DB transaction cannot include remote Member lookup.

## Do Not
- Do NOT extract `product-service`, `order-service`, `payment-service`, `notification-service` now.
- No gateway, Eureka, Kafka, Redis, Saga, Outbox, gRPC, Docker Compose, load balancer, circuit breaker, or async.
- Do not redesign mock login/JWT or rewrite order/payment state logic.
- Do not claim unit tests alone prove two independently running services work.

## Implementation Strategy
1. Inspect actual repository, list all member entity/repository imports and Member API usages, and briefly describe the planned migration.
2. Extract member module + data ownership; compile and test it.
3. Replace monolith MemberRepository dependency with REST MemberClient; update tests.
4. Run tests/build, then if possible run both applications and do member-200/member-404/member-down smoke checks.
5. Report exact changes and observations; no need for approval between straightforward in-scope steps.

## Verification
```bash
./gradlew test
./gradlew build
```
Confirm executable Gradle tasks for each service; document additional commands and DB prerequisites. If a command fails, diagnose and fix in scope; otherwise report the blocker precisely.

## Done When
All detailed conditions in `tasks/CURRENT_TASK.md` are satisfied.

## Report Format
Respond in KOREAN:
```
Summary
Changed files
Verification (actual command results)
Architecture before/after
Failure experiment and observed status/errors
Risks / deferred issues
Next suggested task
```
