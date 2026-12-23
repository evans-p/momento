# Momento — Architecture Analysis

> This document assesses Momento's architecture against widely accepted microservices practices: service boundaries, data ownership, communication, resilience, observability, security, deployment and testing. It records what the system does today, where it departs from good practice, and a prioritized plan to close the gaps.
>
> **Scope note:** token signature validation is done centrally by the API gateway (the `gateway` module, `Documentation.md` §5.5), not by the services. The analysis covers what this gateway-based trust model requires from the services behind it (§8).
>
> Companion document: [`Documentation.md`](Documentation.md) describes the services, APIs and schemas in detail.

---

## Table of Contents

1. [Executive Summary](#1-executive-summary)
2. [Current Architecture](#2-current-architecture)
3. [Scorecard](#3-scorecard)
4. [Service Decomposition & Boundaries](#4-service-decomposition--boundaries)
5. [Data Management](#5-data-management)
6. [Inter-Service Communication](#6-inter-service-communication)
7. [Event-Driven Messaging](#7-event-driven-messaging)
8. [API Gateway & Edge Concerns](#8-api-gateway--edge-concerns)
9. [Resilience & Fault Tolerance](#9-resilience--fault-tolerance)
10. [Observability](#10-observability)
11. [Security (beyond token validation)](#11-security-beyond-token-validation)
12. [Media Storage & Delivery (CDN)](#12-media-storage--delivery-cdn)
13. [API Design](#13-api-design)
14. [Caching](#14-caching)
15. [Configuration & Service Discovery](#15-configuration--service-discovery)
16. [Build, Deployment & Operations](#16-build-deployment--operations)
17. [Testing Strategy](#17-testing-strategy)
18. [Code Organization & Cross-Cutting Code](#18-code-organization--cross-cutting-code)
19. [Target Architecture](#19-target-architecture)
20. [Prioritized Roadmap](#20-prioritized-roadmap)

---

## 1. Executive Summary

Momento is a well-started microservices system. Each service has a clear purpose, is built and tested on its own, and follows a consistent internal layering. ArchUnit enforces that layering. The quality tooling is unusually strong for a project at this stage: Testcontainers, PIT mutation testing, PMD, SpotBugs, OWASP checks and Enforcer. The Kafka producer is configured correctly, with idempotence and `acks=all`. The newest service, posts, already follows several distributed-systems practices:
- It doesn't hold a database transaction open during remote calls.
- Counters are updated atomically.
- Downstream errors are translated explicitly.
- Remote calls have timeouts.

The main gaps are those typical of a system that was designed as microservices but is still run as a distributed monolith in practice:

| # | Theme | Gap | Impact |
|---|-------|-----|--------|
| 1 | **Coupling** | ✅ Largely resolved: the gateway resolves the caller's user id once (cached in Redis) and sends it as `X-User-Id`, so posts no longer calls user-management on writes. The call remains as a fallback when the header is missing. | Posts' writes now depend on user-management only when the gateway couldn't resolve the id. |
| 2 | **Data consistency** | User-management writes the follow to the database and sends a Kafka event in the same method, with no outbox. Unfollows publish no event at all. | Events can be lost, or published for changes that were rolled back. Consumers can't stay in sync. |
| 3 | **Data ownership** | ✅ Largely resolved: each service has its own database and owner role, can connect to its own database only, and migrates it with Flyway. What remains shared is the Postgres **server**. | An outage, restart or upgrade of that server affects every service, and they compete for its CPU, memory, I/O and connections. |
| 4 | **Observability** | ✅ Largely resolved: health probes, Prometheus metrics, distributed tracing (OpenTelemetry → Tempo) and structured logs in Loki, correlated by trace id, with a Grafana dashboard and alert rules. What remains: alerts are not routed anywhere (no Alertmanager), and logs still contain tokens and emails (§11 S4, S5). | Alerts are only visible in Grafana and Prometheus. Sensitive data now reaches a central log store. |
| 5 | **Media** | The "CDN" stores files on a local disk and serves them through Spring MVC with no cache headers. Posts proxies every upload through itself. | The CDN can't scale horizontally and carries load a real CDN should take. Every upload transfers the bytes twice. |
| 6 | **Edge trust** | ✅ Largely resolved in docker-compose: only the gateway is published; it validates tokens, strips client-supplied identity headers and sets `X-User-Id` / `X-User-Sub` / `X-User-Issuer`. What remains: nothing stops a container on the compose network from calling a service directly (no NetworkPolicies or service identity yet). | Gateway authentication can only be bypassed from inside the internal network. |
| 7 | **Messaging robustness** | No dead-letter topic, no event ids, a date-only event timestamp, auto-created topics and replication factor 1. | Bad messages block or vanish. Consumers can't deduplicate. |

None of these require a redesign. Sections 4–18 analyse each area and section 20 orders the fixes. The highest-value steps are:
1. ✅ Done: propagate identity from the gateway (gaps 1 and 6).
2. Add a transactional outbox (gap 2).
3. ✅ Done: Micrometer metrics, tracing and centralized logs on the Grafana stack (gap 4).
4. ✅ Done: database per service, with per-service credentials and Flyway migrations (gap 3).

---

## 2. Current Architecture

```mermaid
graph LR
    Client((Client))

    subgraph Edge
        GW[gateway :8080<br/>token validation, X-User-Id,<br/>routing, rate limiting]
        KC[Keycloak :8180]
    end

    subgraph Services["Services (no published ports)"]
        UM[user-management]
        POSTS[posts]
        CDN[cdn]
        NOTIF[notifications]
    end

    subgraph Data
        subgraph PG["PostgreSQL 14 (one server, database per service)"]
            PGU[(user_management)]
            PGP[(posts)]
            PGC[(cdn)]
        end
        REDIS[(Redis)]
        FS[/Local disk<br/>/var/cdn/storage/]
        KAFKA[[Kafka<br/>follow-topic]]
        SR[Schema Registry]
    end

    Client --> GW
    Client -. "sign in" .-> KC
    GW -. "JWKS" .-> KC
    GW --> UM & POSTS & CDN
    GW -- "resolve (iss, sub), cached" --> UM
    GW --> REDIS

    POSTS -. "sync: GET /users/v1/ (fallback only)" .-> UM
    POSTS -- "sync: POST /cdn/v1/assets/upload" --> CDN

    UM --> PGU
    POSTS --> PGP
    CDN --> PGC
    CDN --> FS
    UM --> REDIS
    UM -- "UserFollowAvro" --> KAFKA --> NOTIF
    UM -.-> SR
    NOTIF -.-> SR
```

| Service | Responsibility | Store | Sync deps | Async |
|---------|---------------|-------|-----------|-------|
| user-management | Profiles, follow graph | PG database `user_management` (role `user_management_svc`), Redis | – | Produces `follow-topic` |
| posts | Posts, likes, comments | PG database `posts` (role `posts_svc`) | cdn (user-management only as a fallback) | – |
| cdn | Image storage and delivery | PG database `cdn` (role `cdn_svc`), local disk | – | – |
| notifications | Reacts to social events | – | – | Consumes `follow-topic` (logs only) |
| gateway | Edge: token validation, identity propagation, routing, rate and size limits | Redis (rate limit buckets, user id cache) | Keycloak / Google (keys), user-management (id lookup, cached) | – |

---

## 3. Scorecard

Legend: ✅ follows the practice · 🟡 partially · ❌ missing or contrary.

| Practice | Status | Notes |
|----------|--------|-------|
| Single responsibility per service | ✅ | Clear purposes. Posts keeps likes and comments together, which is the right call (§4). |
| Database per service | ✅ | One database and one non-superuser owner role per service, each able to connect to its own database only. They share one Postgres server, a deliberate trade-off (§5.1). |
| Independent schema evolution | ✅ | Flyway per service, with its own history table in its own schema. Tests run the real migrations (§5.3). |
| Loose coupling / async where possible | 🟡 | Kafka exists, and the identity lookup on every write is gone (the gateway sends `X-User-Id`, §6.1). Uploads are still proxied synchronously through posts to the CDN (§6.2). |
| Reliable event publishing | ❌ | Database write and Kafka send are separate, with no outbox. No unfollow events (§7.1). |
| Idempotent consumers, DLQ | ❌ | No event id, no dead-letter topic (§7.3). |
| Schema / contract management | 🟡 | Avro and Schema Registry are good, but the `.avsc` is copied into two modules and the HTTP DTOs are copied by hand (§6.3, §7.2). |
| Timeouts on remote calls | 🟡 | Set in posts. Nowhere else. |
| Retries / circuit breakers / bulkheads | ❌ | None (§9). |
| Graceful degradation | 🟡 | Redis errors are tolerated (in the gateway too: no rate limiting, no id cache). Posts reads work while user-management is down, and writes too for users whose id the gateway has cached. |
| Health checks / readiness | ✅ | Actuator liveness and readiness on a separate management port, used by compose healthchecks (§10). |
| Metrics | ✅ | Micrometer + Prometheus (`/actuator/prometheus` on the management port), scraped by Prometheus. Grafana dashboard and Prometheus alert rules (§10). |
| Distributed tracing / correlation id | ✅ | Micrometer Tracing over OpenTelemetry, exported to Tempo. W3C `traceparent` propagates through MVC, Feign and Kafka (§10). |
| Structured, PII-safe logging | 🟡 | Structured (ECS JSON) with `traceId`/`spanId`, collected into Loki. Not PII-safe yet: the email is logged (§11 S5). Tokens are no longer logged. |
| Edge gateway | ✅ | Spring Cloud Gateway: multi-issuer token validation, identity headers, routing, Redis rate limits, size limits, request ids, CORS. Only the gateway is published (§8). |
| Zero-trust between services | ❌ | No network isolation, no service identity (§11). |
| Stateless services | 🟡 | All are stateless except cdn, which writes to local disk (§12). |
| Externalized config (12-factor) | 🟡 | Environment variables with defaults. `../.env` with secrets is committed (§15). |
| Containerization | 🟡 | Multi-stage builds and compose healthchecks, but the images run as root and have no `HEALTHCHECK` of their own (§16). |
| Automated quality gates | ✅ | Spotless, PMD, CPD, SpotBugs, OWASP, Enforcer, PIT, ArchUnit. |
| Integration testing with real infra | ✅ | Testcontainers. |
| Consumer-driven contract tests | ❌ | None (§17). |
| API versioning | ✅ | `/v1/` in every path. |
| Consistent error model | ✅ | A shared `ExceptionMessage` format, localized in English and Greek. |

---

## 4. Service Decomposition & Boundaries

### 4.1 Assessment

The decomposition follows business capabilities, which is the recommended approach:

- **user-management**: identity profile and social graph.
- **posts**: content and engagement.
- **cdn**: binary media.
- **notifications**: reacting to events.

✅ **Likes and comments in posts.** The README planned a separate Like/Comment service, but likes and comments have no meaning without a post, change in the same transactions as post counters, and share its lifecycle. Splitting them out would create a chatty, tightly coupled pair. Keep them in posts.

✅ **Media as its own service.** Binary storage has different scaling, storage and caching needs from metadata.

### 4.2 Gaps

1. **No user lifecycle events.** User-management publishes follows only. Other services can't react when a user registers, changes their name or picture, or is deleted. For example, posts can't remove a deleted user's posts, and a future feed can't show author names without a synchronous call per post. Publish `UserRegistered`, `UserProfileUpdated` and `UserDeleted`.
2. **No post or engagement events.** The README's feed and notification design depends on `PostCreated`, `PostLiked` and `CommentCreated` events. Posts publishes none yet. Add them through the outbox (§7.1).
3. **Feed service missing.** That's expected at this stage. When it's added, keep it read-optimized: it consumes `PostCreated` and `UserFollowed`/`Unfollowed`, keeps per-user timelines in Redis sorted sets, and serves them without calling posts on each read.
4. **Notifications is a skeleton.** It consumes and acknowledges messages but doesn't act on them. That's fine for now. It will eventually need its own store for notification state and preferences.
5. **Cross-service references.** Posts stores `ownerId` and `userId` as plain UUIDs with no foreign keys. ✅ This is correct across service boundaries. The consequence is that posts must handle the "user deleted" event (item 1) to keep its data consistent.

---

## 5. Data Management

### 5.1 Database per service

| Aspect | Today | Best practice |
|--------|-------|---------------|
| Physical instance | One Postgres server shared by all services (a deliberate trade-off for now) | Separate servers when a service's load, availability or upgrade needs justify it |
| Database | One per service ✅ (`cdn`, `user_management`, `posts`) | – |
| Schema | One per service, inside its database ✅ | – |
| Credentials | One non-superuser owner role per service (`cdn_svc`, `user_management_svc`, `posts_svc`), connect rights on its own database only ✅. Each service receives only its own credentials | – |
| DDL ownership | Each service owns its Flyway migrations and applies them on startup ✅ | – |
| Test DDL | Tests run the same migrations against an empty Testcontainers database ✅ | – |

✅ **Implemented as "one server, separate databases".** `db/init/01-service-databases.sh` creates each service's role and database on the first start of the Postgres volume and revokes the default `PUBLIC` connect right. Postgres can't query across databases, so isolation no longer depends on naming conventions: a service's role is refused by every other database. Details in `Documentation.md` §6.1.

Why one server rather than one per service: it costs nothing extra to run or operate locally. Moving a service to its own server later is a dump/restore plus a URL and credentials change, with no code change. The price is a shared failure domain and shared resources (CPU, memory, I/O, `max_connections`): an outage or upgrade of the server affects every service.

**Possible next step: separate migration and runtime roles.** Today each service's role owns its database, because Flyway (running inside the service) needs to create schemas and tables. The running service can therefore also alter or drop its own tables. To remove that, split each role in two:
- an owner role used only for migrations (`spring.flyway.user` / `spring.flyway.password`, or a manual migration step, see `Manual-Migrations.md`);
- a DML-only runtime role for the datasource, granted access to future tables with `ALTER DEFAULT PRIVILEGES` in the owner's schema.

### 5.2 Consistency of denormalized counters

User-management and posts handle the same problem in different ways:

| | user-management (follows) | posts (likes, comments) |
|-|---------------------------|-------------------------|
| Isolation | `SERIALIZABLE` | default (`READ COMMITTED`) |
| Counter update | read, modify, write the entity | atomic `UPDATE … SET n = n ± 1` |
| Under concurrency | Postgres raises serialization failures. Nothing retries them, so they return 500. | Correct. Duplicate likes hit the unique constraint and return 409. |

Adopt the posts approach in user-management. Use atomic increments with a `CHECK >= 0` guard, rely on the existing unique constraint on (`FOLLOWS_ID`, `FOLLOWED_ID`), and drop `SERIALIZABLE`. If `SERIALIZABLE` is kept, add retries for serialization failures, for example `@Retryable` on `CannotAcquireLockException` and `PessimisticLockingFailureException`.

### 5.3 Schema evolution

✅ **Done.** cdn, user-management and posts each manage their schema with Flyway (details in `Documentation.md` §6.2):
- Migrations live in each service's `src/main/resources/db/migration` and run on startup, before JPA starts.
- Each service has its own history table in its own schema (`cdn.flyway_schema_history`, …), so services migrate and deploy independently.
- The shared `db/ddl.sql` init script and the hand-copied test DDL files are gone. Testcontainers tests start from an empty database and run the real migrations.
- `spring.jpa.hibernate.ddl-auto=validate` makes a service fail on startup if an entity and the migrated schema disagree.
- Baselining is off. Flyway refuses to start on a non-empty schema that has no history table, so a misconfigured datasource pointing at some other schema fails loudly instead of being silently adopted. Local databases from the old init script must be recreated once (`docker compose down -v`).
- Schema fixes go through migrations. The first one, cdn's `V2__unique_content_hash.sql`, adds the `CONTENT_HASH` unique constraint and keeps existing duplicate rows downloadable instead of deleting them (§12).

Remaining practices to adopt as the schema evolves:
- **Expand/contract for rolling deployments.** During a rolling deployment the old and the new version run against the same schema. Make every migration backward-compatible with the previous release: add columns as nullable or with defaults, backfill, switch the code, and only drop or rename in a later release.
- **Several replicas starting together are safe.** Flyway takes a Postgres advisory lock while migrating, so only one instance applies a migration. Long-running migrations, such as large backfills or index builds, do delay startup and readiness. Run those as a pre-deploy job, or use `CREATE INDEX CONCURRENTLY` in a non-transactional migration.
- **Data-preserving fixes.** When a constraint is tightened, repair existing rows in the same migration without breaking references held by other services, as V2 does for asset file names.

### 5.4 Data lifecycle

- **Orphaned media.** An image stays in the CDN if the post insert fails, if a post is later deleted, or if a client uploads directly and never creates a post. Add a scheduled reconciliation job, as the README already plans. Better still, have the CDN track ownership state (`PENDING` → `ATTACHED`) driven by `PostCreated` and `PostDeleted` events. Images still `PENDING` after a TTL can be deleted safely.
- **User deletion (GDPR).** Nothing propagates it yet. See §4.2.

---

## 6. Inter-Service Communication

### 6.1 Synchronous identity lookup (highest-impact coupling)

Posts calls `GET /users/v1/` on user-management for **every** write, only to turn the bearer token into an internal user UUID. This creates:

- **Availability coupling.** Posts can't accept writes while user-management is down.
- **Latency.** Every write pays an extra network round-trip plus a user-management database query, which isn't cached because `getLoggedInUser` isn't cached.
- **Load amplification.** User-management handles traffic from every service's writes.

**Recommendation.** Since the gateway will validate tokens, make it the single source of identity for downstream services:

1. **Keep the internal user id in the identity provider.** At registration, user-management writes the new profile's UUID to a Keycloak user attribute, `momento_user_id`. A protocol mapper then adds that attribute to every access token issued from then on.
2. **The gateway** validates the token and forwards trusted headers, for example `X-User-Id` with the internal UUID and `X-User-Sub`. It must strip any of these headers that arrive from clients.
3. **Services** read `X-User-Id` directly, so posts no longer calls user-management. A shared argument resolver, `@CurrentUser UUID userId`, keeps controllers tidy.

During the transition, posts can keep the current lookup as a fallback when the header is missing.

**✅ Status: implemented, with one adaptation.** The gateway accepts tokens from several issuers (Keycloak and Google), and a public issuer such as Google can't carry `momento_user_id`. So:
- The gateway takes `X-User-Id` from the `momento_user_id` claim only on issuers Momento controls (Keycloak, `trust-user-id-claim`). For every other token it looks the id up once in user-management (`GET /internal/v1/users/resolve`, not routed publicly) by **(issuer, subject)**, and caches it in Redis for an hour.
- It always strips client-supplied `X-User-Id`, `X-User-Sub` and `X-User-Issuer`, and sets them from the validated token.
- Users are identified by (issuer, subject) in user-management (`V2__issuer.sql`), since a subject is only unique within its issuer.
- Posts uses `X-User-Id` and keeps the user-management call only as a fallback. It passes the id to its services in a `Caller` record rather than through an argument resolver.
- Step 1 (user-management writing `momento_user_id` to Keycloak at registration) is not done yet. The realm already maps the attribute into tokens, so once it is written, Keycloak users need no lookup at all.

### 6.2 Upload proxying

The client sends the image to posts, and posts re-sends it to the CDN through Feign. This has three costs:
- The bytes cross the network twice.
- Posts buffers up to 5 MB per request in memory.
- Posts' threads are tied up while the CDN processes the upload.

Better patterns, in order of maturity:
1. **Two-step upload through the gateway.** The client calls `POST /cdn/v1/assets/upload` and gets back an `assetId`. It then calls `POST /posts/v1/` with a JSON body containing `{assetId, caption}`. Posts checks that the asset exists and belongs to the user, either with a cheap metadata call or a local projection. Combined with `PENDING`/`ATTACHED` tracking (§5.4), this also solves orphaned uploads.
2. **Pre-signed uploads to object storage**, once S3 or GCS replaces local disk (§12).

### 6.3 Contracts

Posts redefines user-management's and the CDN's DTOs by hand (`UserProfileDto`, `AssetDto`). Nothing detects drift between them. Two ways to fix it:
- Publish OpenAPI specs from each service (springdoc is already there) and check them in CI, or generate clients from them.
- Add consumer-driven contract tests (§17).

Avoid sharing DTO jars between services: they couple release cycles.

### 6.4 Synchronous vs asynchronous

| Interaction | Today | Recommended |
|-------------|-------|-------------|
| Posts → resolve user | sync HTTP | None: identity comes from the gateway header (§6.1) |
| Posts → upload media | sync HTTP proxy | Client uploads to the CDN directly (§6.2) |
| UM → notify follow | async Kafka ✅ | Keep, via outbox |
| Posts → feed, notifications | – | async Kafka (`PostCreated`, `PostLiked`, `CommentCreated`) |
| Feed → author names | – | Local projection built from `UserProfileUpdated` events |

The guiding rule: **commands may be synchronous, but cross-service data needed to serve reads should be replicated through events**, not fetched on every request.

---

## 7. Event-Driven Messaging

### 7.1 Reliable publishing (dual write)

`UserManagementServiceImpl.follow()` saves to Postgres and then calls `kafkaTemplate.send()` inside a `SERIALIZABLE` transaction. That leads to two failure modes:

- **Commit fails after the send.** The event goes out, the follow is rolled back, and consumers act on a follow that never happened.
- **The send fails.** The error is only logged, in the `whenComplete` callback. The follow exists, but nobody downstream ever hears about it.

There is also a functional gap: **`unfollow()` publishes nothing**, so any consumer-side projection, such as a feed or follower counts, slowly drifts.

**Recommendation: transactional outbox.**
1. In the same database transaction as the business change, insert a row into `USER_MANAGEMENT.OUTBOX` with `id`, `aggregate_id`, `type`, `payload` and `created_at`.
2. A relay publishes the outbox rows to Kafka and marks them sent. The relay can be Debezium CDC (best) or a scheduled poller using `SELECT … FOR UPDATE SKIP LOCKED`.
3. Apply the same pattern in posts for its future events.

### 7.2 Event design

The current schema is `UserFollowAvro {follows: string, followed: string, date: int(date)}`.

| Issue | Recommendation |
|-------|----------------|
| No event id, so consumers can't deduplicate | Add `eventId` (UUID) |
| Date only, so the time of day is lost | Use `occurredAt` as `long` with `timestamp-millis` |
| Follow only, and unfollow is implicit or missing | Add `type: enum {FOLLOWED, UNFOLLOWED}`, or use separate event types |
| No producer or version metadata | Add `source` and `schemaVersion`, or rely on Schema Registry subjects with compatibility set to `BACKWARD` |
| Schema copied into two modules | Keep schemas in one place, for example a `schemas/` directory or a small `momento-events` artifact that contains only `.avsc` files. Generate classes from it in each service. |
| Record key is the `UserFollow.id` | Key by the aggregate whose events must stay in order. For per-recipient notifications, use `followed`, so all events for one user land in the same partition, in order. |

Naming convention: topics as `<domain>.<entity>.<event>` (for example `user.follow.events`), events in past tense.

### 7.3 Consumer robustness (notifications)

| Aspect | Today | Recommendation |
|--------|-------|----------------|
| Ack mode | Manual ✅ | – |
| Error handling | Spring Kafka's default handler: 10 attempts, then the record is logged and skipped (lost) | Configure `DefaultErrorHandler` with exponential backoff and a `DeadLetterPublishingRecoverer` publishing to `<topic>.DLT` |
| Poison messages | A deserialization failure can stall the partition | Wrap the deserializer in `ErrorHandlingDeserializer` |
| Idempotency | None | Store processed `eventId`s (or use natural keys and upserts) |
| Concurrency | 3 | No more than the partition count. With auto-created topics that is 1 partition, so concurrency 3 is wasted. |

### 7.4 Broker configuration

`KAFKA_AUTO_CREATE_TOPICS_ENABLE=true` and replication factor 1 are fine for local development, but declare topics explicitly in code with `NewTopic` beans or IaC (partitions, replication ≥ 3, retention, `min.insync.replicas=2`). Set Schema Registry compatibility per subject.

---

## 8. API Gateway & Edge Concerns

The gateway (the `gateway` module, Spring Cloud Gateway on WebFlux; details in `Documentation.md` §5.5) is the right place for:

| Concern | Notes | Status |
|---------|-------|--------|
| Token validation | Validate against the IdP's JWKS with cached keys. | ✅ Several issuers (Keycloak, Google), each with its own JWKS, issuer and audience checks |
| Identity propagation | Forward `X-User-Id` and `X-User-Sub`. **Strip** the same headers on incoming client requests (§6.1). | ✅ Plus `X-User-Issuer`; id from a trusted claim or a cached lookup |
| Routing | `/users/**` → user-management, `/posts/**` → posts, `/cdn/**` → cdn. | ✅ Nothing else is routed (`/internal/**`, `/actuator/**`); path tricks rejected by the firewall |
| Rate limiting | Per user, falling back to per IP. Spring Cloud Gateway's `RequestRateLimiter` can use the existing Redis. Use stricter limits for uploads and writes. | ✅ Three tiers (uploads, writes, reads), configurable |
| Request size limits | Reject bodies over the limit at the edge, before they reach services. | ✅ 5 MB uploads, 1 MB otherwise (by `Content-Length`) |
| Correlation id | Generate `traceparent` (W3C) / `X-Request-Id` if absent (§10). | ✅ |
| CORS | Configure once, at the gateway. | ✅ |
| TLS termination | At the gateway or ingress. | ❌ Open (ingress, once deployed) |
| Static media | Serve `/cdn/v1/assets/**` from cache (Nginx or CDN edge) without reaching Spring (§12). | ❌ Open (routed through the gateway for now) |

### 8.1 What the services must do for gateway-based trust to hold

Delegating authentication to the gateway is a standard pattern, but it only works if the gateway can't be bypassed:

1. **Don't publish service ports.** ✅ Done in `../docker-compose.yml`: only the gateway (and Keycloak) is published; `cdn`, `user-management`, `notifications` and `posts` are reachable on the compose network only. In production, only the gateway should be reachable from outside. Use an internal network, and Kubernetes `NetworkPolicy` to allow only gateway → services and the known service → service paths.
2. **Never trust identity headers from outside.** The gateway strips them, and the services only accept them from the internal network.
3. **Consider service identity later.** mTLS through a service mesh (Linkerd or Istio), or signed internal tokens, so a compromised pod can't impersonate the gateway.
4. **Authorization stays in the services.** The gateway answers "who is this?". Ownership checks ("can this user edit this post?") belong in the owning service. Posts has no edit or delete endpoints yet; when they're added, they must check `ownerId == X-User-Id`.

### 8.2 Backend-for-frontend / aggregation

Clients will need composed views, such as a post together with its author's name and picture. Don't make the frontend call posts and user-management for every item. Either:
- add an aggregation endpoint (a BFF or GraphQL layer behind the gateway), or
- denormalize author summaries into posts or feed through `UserProfileUpdated` events (§4.2). This is preferred for read-heavy paths.

---

## 9. Resilience & Fault Tolerance

| Mechanism | user-management | posts | cdn | notifications |
|-----------|-----------------|-------|-----|---------------|
| Timeouts on outbound calls | Redis 2 s ✅, Kafka defaults | Feign 2 s / 10 s ✅ | – | – |
| Retries | Kafka producer ✅ | ❌ | – | Kafka defaults |
| Circuit breaker | ❌ | ❌ | – | – |
| Bulkhead | ❌ | ❌ | – | – |
| Fallback / degradation | Redis errors tolerated ✅ | Downstream errors → clean 503 ✅ | – | – |
| Error translation | ✅ | ✅ (`RemoteServiceErrorDecoder`) | ✅ | – |

Recommendations:

- **Add Resilience4j** (`spring-cloud-starter-circuitbreaker-resilience4j`) to posts' Feign clients:
  - A circuit breaker per downstream service, so a failing user-management or CDN fails fast instead of tying up threads for the full timeout.
  - Retries with jittered backoff, **only on idempotent calls** (GETs). Never automatically retry the upload POST.
  - A bulkhead, meaning a limit on concurrent calls to each downstream, so a slow CDN can't exhaust posts' request threads.
- After §6.1 and §6.2, posts has almost no synchronous dependencies left. That is the best resilience improvement available.
- **Make write endpoints idempotent from the client's side.** Likes are already idempotent. For `POST /posts/v1/upload` (and the future create-post call), accept an `Idempotency-Key` header so client retries after a timeout don't create duplicate posts.
- **Shut down gracefully.** Set `server.shutdown=graceful` and `spring.lifecycle.timeout-per-shutdown-phase` so rolling deployments finish in-flight requests and Kafka offsets are committed cleanly.
- **Size the database pools deliberately.** User-management allows up to 20 connections. With several replicas of each service on one Postgres, the total can exceed `max_connections`. Budget pools per service, or add PgBouncer.

---

## 10. Observability

Implemented on the Grafana stack: Prometheus for metrics, Tempo for traces, Loki for logs (collected by Grafana Alloy) and Grafana to view and correlate them. Every service is instrumented the same way, and docker-compose runs the whole stack (configuration in `observability/`, details in Documentation.md §10, "Observability"). What remains is listed at the end of this section.

```mermaid
graph LR
    subgraph Services
        S[cdn · user-management<br/>posts · notifications]
    end
    S -- "OTLP/HTTP spans" --> TEMPO[Tempo]
    PROM[Prometheus] -- "scrape /actuator/prometheus<br/>(management port 8081)" --> S
    S -. "ECS JSON on stdout" .-> ALLOY[Alloy<br/>docker logs]
    ALLOY --> LOKI[Loki]
    TEMPO -- "span metrics, service graph<br/>(remote write)" --> PROM
    GRAFANA[Grafana :3000] --> PROM
    GRAFANA --> TEMPO
    GRAFANA --> LOKI
```

| Pillar | Status |
|--------|----------------|
| **Health** | ✅ Done. Every service runs Actuator on a separate management port (8081, not published) with `/actuator/health/liveness` and `/actuator/health/readiness`. Readiness includes only what the service can't work without: the database everywhere, plus the storage volume in cdn. Redis, Kafka and downstream services are left out on purpose. Compose healthchecks use readiness. Reuse the same endpoints for Kubernetes probes. |
| **Metrics** | ✅ Done. Micrometer + Prometheus registry; `/actuator/prometheus` on the management port, scraped by Prometheus. Every series carries an `application` tag (the service name), and HTTP server latency is a histogram, so p95/p99 aggregate correctly across instances. Covered: HTTP RED per endpoint, Tomcat threads and connections, the full HikariCP pool (states, timeouts, acquire/usage/creation time), Spring Data repository calls, Hibernate statistics, Feign per client, Kafka producer, consumer and listener (the custom Kafka factories register the client metrics explicitly, since Boot only instruments its own), cache hit ratio, Redis client, JVM and process. Infrastructure through exporters: PostgreSQL (as a read-only `pg_monitor` role), Redis and Kafka (broker-side consumer group lag). Not yet: business metrics such as CDN bytes served (custom meters). |
| **Tracing** | ✅ Done. Micrometer Tracing over OpenTelemetry (`spring-boot-starter-opentelemetry`), spans exported over OTLP to Tempo. W3C `traceparent` propagates through MVC, Feign (`feign-micrometer`) and Kafka (observation enabled on the `KafkaTemplate` and the listener container factory), so a follow request and the notification it triggers are one trace. Every request is sampled by default (`TRACING_SAMPLING_PROBABILITY`). Tempo also generates span metrics and the service graph. |
| **Correlation in logs** | ✅ Done. Every log line carries `traceId` and `spanId`. In Grafana, a log line links to its trace, a span links to its logs, and the latency panels carry exemplars that open the trace of a slow request. |
| **Structured logs** | ✅ Done in docker-compose: `LOGGING_STRUCTURED_FORMAT_CONSOLE=ecs`, so every service writes one ECS JSON document per line. Grafana Alloy reads every container's output through the Docker API and ships it to Loki, labelled by `service` (compose name), `application` and `level`, with the trace and span ids as structured metadata. Startup failures and the infrastructure containers' logs are captured too. Locally (outside compose) logs stay plain text. |
| **Dashboards & alerts** | ✅ Dashboards: "Momento services" (golden signals), "Momento service internals" (everything Micrometer exposes, per service) and "Momento infrastructure" (Postgres, Redis, Kafka). 🟡 Alerts: 14 Prometheus rules (service down, 5xx ratio, p99 latency, pool saturation and connection timeouts, Tomcat threads, heap, Feign errors, consumer lag, Postgres down / connections / deadlocks, Redis down), visible in Prometheus and Grafana but **not routed** anywhere (no Alertmanager or contact point yet). DLT growth waits for a dead-letter topic (§7.3). |

Remaining work:
- Route alerts (Alertmanager or Grafana contact points), and add SLOs per endpoint.
- Remove tokens and emails from the logs before they spread further (§11 S4, S5): Loki now keeps them for its retention period.
- Lower `TRACING_SAMPLING_PROBABILITY` (or sample in a collector, tail-based) once traffic is real.
- In Kubernetes, replace Alloy's Docker discovery with its Kubernetes discovery, or put an OpenTelemetry Collector between the services and the backends.
- Add database spans (`datasource-micrometer`) if query-level timing is needed; today a trace shows the HTTP, Feign and Kafka hops, not the individual SQL statements.

---

## 11. Security (beyond token validation)

Token validation is deferred to the gateway (see the scope note). The remaining findings:

| # | Finding | Severity | Recommendation |
|---|---------|----------|----------------|
| S1 | 🟡 Mostly resolved: in docker-compose only the gateway is published, so services can't be reached from outside. Anything on the compose network still can | High | §8.1: NetworkPolicies (gateway → services only) once on Kubernetes, then service identity. |
| S2 | `../.env` with database credentials is committed | High | Remove it from git (and rotate the credentials), commit a `.env.example`, and use a secret store (Kubernetes Secrets, Vault or SOPS) in deployed environments. |
| S3 | ✅ Resolved: services no longer use the Postgres superuser. Each has its own non-superuser role that owns its database and can connect to nothing else | – | Next step: split each role into a migration owner and a DML-only runtime role (§5.1). |
| S4 | ✅ Resolved: `JwtServiceImpl` logged the full token when it couldn't decode it. It now logs only the reason | – | Keep credentials out of logs. |
| S5 | PII in logs (email in `register` / `getLoggedInUser` warnings) | Medium | Log internal ids, not email. |
| S6 | Kafka PLAINTEXT, Redis without auth, Schema Registry open | Medium (prod) | SASL/TLS for Kafka, ACLs per service principal, Redis `requirepass` or ACL users with TLS, authentication on Schema Registry. |
| S7 | OpenAPI spec (`/v3/api-docs`) exposed by every REST service (there is no Swagger UI) | Low | Disable it in production (`springdoc.api-docs.enabled=false`), or publish one aggregated spec at the gateway behind authentication. |
| S8 | Containers run as root | Medium | Add a non-root `USER` to the Dockerfiles, a read-only root filesystem where possible, and drop capabilities. |
| S9 | No dependency/image scanning beyond OWASP DC | Low | Add container image scanning (Trivy) to CI. Generate an SBOM (CycloneDX plugin). |
| S10 | Input hardening | ✅ | Strong validation everywhere: CDN magic-byte checks, UUID patterns, text sanitization, size limits. Keep it up. |

---

## 12. Media Storage & Delivery (CDN)

The service called "cdn" is really a **media service**: it stores image files and their metadata. It is not a content delivery network.

| Aspect | Today | Issue | Recommendation |
|--------|-------|-------|----------------|
| Storage | Local filesystem volume | The service is stateful, so it can't be scaled horizontally or rescheduled freely. A lost volume means lost data. | Object storage (S3, GCS or MinIO for local dev) behind a `StorageService` interface. |
| Delivery | Spring MVC streams every file | Every image view uses an application thread and a database lookup. | Serve through a real CDN or an Nginx cache in front of object storage. The app only handles uploads and metadata. |
| Cache headers | None | Browsers and proxies can't cache anything. | Files are content-addressed and never change, so send `Cache-Control: public, max-age=31536000, immutable` and an `ETag` (the content hash). |
| Content-Type on GET | ✅ Fixed: derived from the file extension | – | Optionally use the `contentType` already stored in the `ASSET` row, so there is a single source of truth. |
| Deduplication | Global MD5 across all users | Two users share one asset. Deleting one user's image would affect the other. MD5 is collision-prone. | Deduplicate the stored bytes (keyed by SHA-256), but give each upload its own asset record with its own owner and lifecycle. |
| Upload path | Proxied through posts | §6.2 | Upload directly (or with pre-signed URLs). Track `PENDING` → `ATTACHED`. |
| Image processing | None | Clients download full-size originals. | Later: generate thumbnails and responsive sizes asynchronously after upload, triggered by an `AssetUploaded` event. |
| Metadata uniqueness | ✅ `CONTENT_HASH` unique constraint added by the `V2` migration | When two identical uploads race, the second gets a `500`. A retry deduplicates normally. | Optionally catch the constraint violation in the upload path and return the winning asset. |

---

## 13. API Design

| Aspect | Status | Notes |
|--------|--------|-------|
| Versioning in path (`/v1/`) | ✅ | Keep `v1` stable. Introduce `v2` only for breaking changes. |
| Consistent error envelope + i18n | ✅ | Consider aligning with RFC 9457 (`application/problem+json`, which Spring supports natively) while keeping the `messages` map as an extension field. |
| Resource-oriented verbs | 🟡 | Action URLs (`POST /{id}/like`, `POST /{id}/unlike`, `POST /{id}/follow`) work but are RPC-style. The REST-style equivalent is `PUT /posts/v1/{id}/likes/me` and `DELETE /posts/v1/{id}/likes/me`, and likewise for follows. Both are naturally idempotent. Optional, but decide before clients depend on the current form. |
| Status codes | 🟡 | Creation returns `200`. `201 Created` with a `Location` header is more conventional. `400` is used for "unknown URL" in cdn and user-management (posts uses `404`). |
| Pagination | 🟡 | Offset paging returning a bare JSON array. For feeds and timelines, use **cursor-based** paging (`?after=<createdAt,id>`), which stays stable while new items are inserted and is cheap on large tables. Return a page envelope (`items`, `nextCursor`). |
| Upload API | 🟡 | Multipart to posts. See §6.2 for the two-step alternative. |
| Mutation endpoints | 🟡 | No post deletion or editing yet. When added, they need ownership checks (§8.1) and should emit `PostDeleted` / `PostUpdated` events. |
| API documentation | ✅ | springdoc in every REST service. Aggregate the specs at the gateway. |

---

## 14. Caching

| Cache | Assessment |
|-------|------------|
| user-management `userCache` (Redis) | 🟡 It caches **JPA entities** (`UserProfile`) serialized with the Hibernate module. That ties the cache format to the entity and risks lazy-loading surprises. Cache the DTO (`UserProfileDto`) instead. Follow and unfollow change the counts but don't evict the entry, so cached profiles go stale for up to 60 minutes. Evict or update both affected users in `follow` and `unfollow`, or keep counts out of the cached object. `getLoggedInUser`, the hottest call (made by posts on every write), isn't cached. After §6.1 that call goes away. |
| Error tolerance | ✅ A custom `CacheErrorHandler` makes Redis outages non-fatal. Good practice. |
| HTTP caching | ❌ None for media (§12). Add `ETag` / `Cache-Control` to `GET /posts/v1/{id}` too, if read traffic grows. |
| Future feed | Redis sorted sets per user, as planned. Use fan-out on write for normal users and fan-out on read for very high-follower accounts (hybrid). |

---

## 15. Configuration & Service Discovery

- ✅ Configuration comes from environment variables with defaults (`${KAFKA_BOOTSTRAP_SERVERS:kafka:19092}`, `${CDN_URL:…}`), in line with 12-factor.
- 🟡 Some values are hard-coded in properties files (`spring.data.redis.host=redis`, notifications' `bootstrap-servers: kafka:19092`). Move them all to placeholders with defaults.
- 🟡 The README plans **Eureka** and **Spring Cloud Config**. If the target is **Kubernetes** (also in the README), both are redundant:
  - Kubernetes `Service` DNS provides discovery and load balancing (Feign's `url` property already supports this).
  - ConfigMaps and Secrets provide configuration. Spring Boot reads them through environment variables or `spring.config.import=configtree:`.

  Adding Eureka and Config Server would mean running and securing two more components for no gain. Use them only if you deploy outside Kubernetes.
- ❌ Secrets in a committed `../.env` file. See S2.

---

## 16. Build, Deployment & Operations

| Aspect | Status | Recommendation |
|--------|--------|----------------|
| Monorepo, one parent POM | ✅ (for this size) | Consistent versions and shared plugin config. CI rebuilds every module on every change. Use path filters per module once build times grow. |
| Multi-stage Dockerfiles, JRE Alpine runtime | ✅ | Use Spring Boot layered jars (`java -Djarmode=tools … extract`) for better layer caching. Add a non-root `USER`. Use `HEALTHCHECK` (or Kubernetes probes) against Actuator. |
| Image builds copy every module's POM | 🟡 | Required by the reactor. Acceptable. |
| docker-compose `depends_on` | 🟡 | `db` has a `pg_isready` healthcheck, and cdn, user-management and posts wait for it, which they need because they migrate on startup. Posts also waits for cdn and user-management to be ready. Kafka, Schema Registry and Redis are still only waited on until started: add healthchecks to them too. |
| Host-specific volume (`C:/var/cdn/storage`) | ❌ | Use a named volume. It goes away entirely with object storage. |
| CI pipeline | ✅ | Strong gates, and all of them pass (Spotless, PMD, CPD, SpotBugs, Enforcer). Add an image build and scan stage, and a contract-test stage. |
| Deployment target | Planned: Kubernetes | Deployments with ≥ 2 replicas for stateless services, `PodDisruptionBudget`, resource requests and limits, HPA on CPU or request rate, and readiness and liveness probes. The CDN can only scale once it uses object storage. |
| Database migrations at deploy time | ✅ | Flyway on startup per service (§5.3). Move long-running migrations to a pre-deploy job when they appear. |
| Monitoring stack | ✅ (local) | docker-compose runs Prometheus, Tempo, Loki, Alloy and Grafana with provisioned data sources, dashboard and alert rules (§10). For a deployed environment, run the same stack (or Grafana Cloud) with Kubernetes discovery, persistent storage sized for retention, and routed alerts. |

---

## 17. Testing Strategy

| Layer | Status | Notes |
|-------|--------|-------|
| Unit tests | ✅ | Validators and the error decoder. |
| Integration tests (real Postgres, Kafka, Redis) | ✅ | Testcontainers in cdn, user-management and posts. The database schema comes from the real Flyway migrations, and Hibernate validates the entities against it. |
| Architecture tests | ✅ | ArchUnit layering, naming and DI rules in every module. Excellent. |
| Mutation testing | ✅ | PIT with thresholds. |
| **Contract tests** | ❌ | The posts ↔ user-management and posts ↔ cdn contracts are untested. Posts' tests mock the Feign clients, so a field rename in user-management would break production while every test stays green. Use Spring Cloud Contract (producer-side stubs) or Pact (consumer-driven), and add contract tests for the Avro events too (Schema Registry compatibility checks in CI). |
| Messaging tests | 🟡 | The producer is tested in user-management. There is no consumer test in notifications. |
| End-to-end / smoke | ❌ | A small suite against `docker compose up` covering register → upload → like → comment, run in CI before a release. |
| Load tests | ❌ | Gatling is on the README's TODO list. Prioritize the feed and media paths. |
| Resilience tests | ❌ | Once Resilience4j is in place, use Testcontainers Toxiproxy to inject latency and failures into downstream calls. |

---

## 18. Code Organization & Cross-Cutting Code

- ✅ Identical internal layering in every service: controller → service → repository, with `*ControllerAPI` interfaces holding the OpenAPI annotations. This makes the code easy to navigate.
- 🟡 **Duplication across services.** `GlobalExceptionHandler`, `ExceptionMessage`, `MessagesConfiguration`, `AbstractException`, page/paging validators, UUID validators and the ArchUnit test are copy-pasted, with small drifts (for example, 400 vs 404 for unknown URLs). In microservices, **some duplication is preferable to coupling services through shared business code.** Purely technical, stable building blocks are a reasonable exception. Options:
  - Extract a small `momento-commons-web` library (error model, exception handler base, validators, `@CurrentUser` resolver), versioned and released separately. Services upgrade on their own schedule. It must contain no domain types.
  - Or accept the duplication and keep the copies aligned with an ArchUnit/CI check.
- 🟡 All services share the base package `gr.evansp.momento`. It works, because they're separate deployables, but per-service packages (`gr.evansp.momento.posts`) make logs, stack traces and any future shared library unambiguous.
- ✅ Generated Avro classes are excluded from PMD. Consider generating them into `target/generated-sources` instead of committing them under `src/main/java`.

---

## 19. Target Architecture

```mermaid
graph LR
    Client((Client))

    subgraph Edge
        CDNEDGE[CDN edge / Nginx cache]
        GW[API Gateway<br/>JWT validation · X-User-Id · rate limit · tracing]
    end

    subgraph Services["Services (internal network only)"]
        UM[user-management]
        POSTS[posts]
        MEDIA[media / cdn]
        FEED[feed]
        NOTIF[notifications]
    end

    subgraph Data
        PGU[(PG: user_mgmt role)]
        PGP[(PG: posts role)]
        PGM[(PG: media role)]
        OBJ[(Object storage)]
        REDIS[(Redis<br/>cache · feeds · rate limits)]
        KAFKA[[Kafka<br/>user.* · post.* · media.*<br/>+ DLTs]]
    end

    Client -- "GET images" --> CDNEDGE --> OBJ
    Client --> GW
    GW --> UM & POSTS & MEDIA & FEED & NOTIF

    UM --> PGU
    POSTS --> PGP
    MEDIA --> PGM
    MEDIA --> OBJ
    FEED --> REDIS
    UM --> REDIS

    UM -- "outbox: UserRegistered/Updated/Deleted,<br/>UserFollowed/Unfollowed" --> KAFKA
    POSTS -- "outbox: PostCreated/Deleted,<br/>PostLiked, CommentCreated" --> KAFKA
    MEDIA -- "AssetUploaded" --> KAFKA
    KAFKA --> FEED & NOTIF
    KAFKA -- "PostCreated/Deleted" --> MEDIA
    KAFKA -- "UserDeleted" --> POSTS
```

Key properties of the target:
- **No synchronous service-to-service calls on the hot path.** Identity comes from the gateway. Cross-service data arrives as events.
- **Every state change that others care about is published reliably** through an outbox, with versioned and deduplicable events.
- **Each service owns its data and migrations**, with least-privilege credentials.
- **Media is served from object storage through an edge cache.** The media service handles only uploads, metadata and lifecycle.
- **Every service is observable**: health, metrics, traces and structured logs correlated by trace id.

---

## 20. Prioritized Roadmap

### Phase 1: Foundations (low effort, high value)

| # | Action | Sections | Status |
|---|--------|----------|--------|
| 1 | Add Actuator (liveness and readiness), Micrometer + Prometheus, and Micrometer Tracing (OTel) with `traceId` in logs, to all services | §10 | ✅ Done: Actuator, Prometheus metrics, OTel tracing to Tempo, ECS logs to Loki, Grafana dashboard and alert rules |
| 2 | Stop logging tokens and emails. Remove `../.env` from git, rotate the credentials, add `.env.example` | §11 S2, S4, S5 | 🟡 Tokens no longer logged. Emails and `.env` open |
| 3 | Unpublish service ports in compose except for local debugging. Add healthchecks and `condition: service_healthy` | §8.1, §16 | 🟡 Ports unpublished (only the gateway and Keycloak are). Service and Postgres healthchecks done. Kafka and Redis healthchecks open |
| 4 | One Postgres role per service. Flyway migrations per service, used by Testcontainers too | §5.1, §5.3 | ✅ Done: database and owner role per service on one Postgres server, Flyway per service. Optional: separate migration/runtime roles |
| 5 | Fix the CDN content type, add immutable `Cache-Control` and `ETag`, add the `CONTENT_HASH` unique constraint | §12 | 🟡 Content type fixed. Unique constraint done (cdn `V2` migration). Cache headers open |

### Phase 2: Decoupling & reliability

| # | Action | Sections |
|---|--------|----------|
| 6 | ✅ Done: gateway identity propagation (`X-User-Id` from a trusted claim or a cached lookup). Posts calls user-management only as a fallback. Open: user-management writing `momento_user_id` to Keycloak | §6.1, §8 |
| 7 | Transactional outbox in user-management. Publish unfollows. Version the event schema (`eventId`, `occurredAt`, `type`). Keep schemas in one place | §7.1, §7.2 |
| 8 | Notifications: `DefaultErrorHandler` + DLT, `ErrorHandlingDeserializer`, idempotent processing. Declare topics explicitly | §7.3, §7.4 |
| 9 | User-management: atomic counter updates (drop `SERIALIZABLE` or add retries). Cache DTOs and evict on follow/unfollow | §5.2, §14 |
| 10 | Resilience4j circuit breakers and bulkheads on the remaining Feign calls. Graceful shutdown | §9 |
| 11 | Contract tests (Spring Cloud Contract or Pact), plus Schema Registry compatibility checks in CI | §17 |

### Phase 3: Scale & features

| # | Action | Sections |
|---|--------|----------|
| 12 | Object storage for media, an edge cache for delivery, and a two-step or pre-signed upload with `PENDING` → `ATTACHED` lifecycle | §6.2, §12 |
| 13 | Post and user lifecycle events (`PostCreated/Deleted`, `PostLiked`, `CommentCreated`, `UserRegistered/Updated/Deleted`) through the outbox | §4.2 |
| 14 | Feed service (Redis sorted sets, hybrid fan-out), cursor-based pagination | §4.2, §13, §14 |
| 15 | Kubernetes manifests (probes, HPA, PDB, NetworkPolicies). Skip Eureka and Config Server | §15, §16 |
| 16 | End-to-end smoke tests, Gatling load tests, Toxiproxy resilience tests | §17 |
