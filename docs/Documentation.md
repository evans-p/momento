# Momento — Project Documentation

> Momento is a social-media-style application (image posts, follows, likes, comments, notifications) built as a set of Java 21 / Spring Boot 4.2 microservices.

This document describes the project **as it currently exists in the code**, and where useful, compares it with the target architecture described in [`../README.md`](../README.md) and [`diagrams`](diagrams/overview.drawio).

---

## Table of Contents

1. [Overview](#1-overview)
2. [Repository Layout](#2-repository-layout)
3. [Architecture](#3-architecture)
4. [Technology Stack](#4-technology-stack)
5. [Services](#5-services)
   - [5.1 CDN](#51-cdn-service-cdn)
   - [5.2 User Management](#52-user-management-service-user-management)
   - [5.3 Notifications](#53-notifications-service-notifications)
   - [5.4 Posts](#54-posts-service-posts)
6. [Database Schema](#6-database-schema)
7. [Messaging (Kafka + Avro)](#7-messaging-kafka--avro)
8. [Caching (Redis)](#8-caching-redis)
9. [Error Handling & Internationalization](#9-error-handling--internationalization)
10. [Configuration](#10-configuration)
11. [Building & Running](#11-building--running)
12. [Testing](#12-testing)
13. [Code Quality & CI](#13-code-quality--ci)
14. [Roadmap / Planned Architecture](#14-roadmap--planned-architecture)
15. [Known Issues & Observations](#15-known-issues--observations)

---

## 1. Overview

| Item            | Value                                          |
|-----------------|------------------------------------------------|
| Group / Artifact| `gr.evansp:momento` (`0.0.1-SNAPSHOT`)         |
| Language        | Java 21                                        |
| Framework       | Spring Boot 4.2.0 (Spring Framework 7.1), Spring Cloud 2026.0.0 |
| Build           | Maven multi-module (packaging `pom`)           |
| License         | MIT                                            |
| Base package    | `gr.evansp.momento` (shared by every module)   |

**Implemented today**

- **CDN** – upload and serve PNG/JPEG images with content validation and deduplication.
- **User Management** – register users from an external identity provider's JWT, view and update profiles, follow and unfollow users, paginated follower/following lists. Follow events are published to Kafka. User lookups are cached in Redis.
- **Notifications** – consumes follow events from Kafka. For now it only logs and acknowledges them.
- **Posts** – create image posts (uploaded through the CDN) with captions, like and unlike posts and comments, comment on posts, and list posts and comments with paging. Users are resolved through user-management.

---

## 2. Repository Layout

```
momento/
├── pom.xml                  # Parent POM: dependency/plugin management, quality gates
├── docker-compose.yml       # Local stack: services + Postgres, Kafka, Schema Registry, Redis, SonarQube
├── .env                     # Postgres admin + per-service database credentials consumed by docker-compose
├── db/init/01-service-databases.sh  # Postgres init: one database + owner role per service (no tables)
├── pmd-ruleset.xml          # PMD rules (bestpractices, errorprone, multithreading, performance, security)
├── spotbugs-exclude.xml     # SpotBugs filter shared by all modules (generated Avro, JPA entities)
├── dependency-check-suppressions.xml  # OWASP Dependency-Check suppressions
├── docs/                    # This document, Architecture.md, diagrams/overview.drawio
├── assets/logo.png
├── .github/workflows/main.yml  # CI pipeline
│
├── cdn/                     # Media upload/serving service
├── user-management/         # Users, profiles, follows (Kafka producer, Redis cache)
├── notifications/           # Kafka consumer for follow events
└── posts/                   # Posts, likes, comments (Feign clients to cdn + user-management)
```

Each service follows the same layered package structure:

```
gr.evansp.momento
├── Momento<Service>.java   # @SpringBootApplication entry point
├── annotation/             # Custom Bean Validation annotations
├── validator/              # ConstraintValidator implementations
├── bean(s)/                # Internal records (e.g. ExceptionMessage)
├── configuration/          # Spring @Configuration (messages, Kafka, Redis)
├── constant(s)/            # Message keys, cache names
├── controller/             # REST controllers + *ControllerAPI interfaces holding OpenAPI annotations
├── dto/                    # API request/response records
├── exception/              # Custom exceptions + GlobalExceptionHandler
├── model/                  # JPA entities
├── repository/             # Spring Data JPA repositories
└── service/                # Business logic (interface + Impl)

src/main/resources/
├── application.properties
├── db/migration/           # Flyway migrations (cdn, user-management, posts)
└── messages_*.properties, ValidationMessages_*.properties
```

ArchUnit tests enforce the layering (`Controller → Service → Repository`). See [Testing](#12-testing).

---

## 3. Architecture

### 3.1 Current runtime topology (docker-compose)

```mermaid
graph LR
    Client((Client))

    subgraph Services
        CDN[cdn<br/>:8080]
        UM[user-management<br/>:8082]
        NOTIF[notifications<br/>:8083]
        POSTS[posts<br/>:8084]
    end

    subgraph Infrastructure
        subgraph PG["PostgreSQL 14 (:5432)"]
            PGC[(database cdn)]
            PGU[(database user_management)]
            PGP[(database posts)]
        end
        KAFKA[[Kafka 7.5 KRaft<br/>:9092]]
        SR[Schema Registry<br/>:8081]
        REDIS[(Redis 7.4<br/>:6379)]
        FS[/Volume<br/>/var/cdn/storage/]
    end

    Client --> CDN
    Client --> UM
    Client --> POSTS
    CDN -- "role cdn_svc" --> PGC
    CDN --> FS
    UM -- "role user_management_svc" --> PGU
    UM --> REDIS
    UM -- "follow-topic (Avro)" --> KAFKA
    KAFKA --> NOTIF
    UM -. schema .-> SR
    NOTIF -. schema .-> SR
    POSTS -- "role posts_svc" --> PGP
    POSTS -- "Feign: resolve user" --> UM
    POSTS -- "Feign: upload image" --> CDN
```

**Database per service:** one PostgreSQL server holds a separate **database** for each service (`cdn`, `user_management`, `posts`). Each database is owned by that service's own role, and a service's role can connect to its own database only. Inside its database, each service creates and migrates its schema itself with Flyway on startup. See [Database Schema](#6-database-schema).

### 3.2 Target topology (from the diagram and README)

`diagrams` shows an **API Gateway** in front of three backend services (**CDN**, **User Management**, **Posts**), each with its own DB. The database part is implemented (one database per service, see §3.1); the gateway isn't yet. The README also plans a Feed service, a service registry (Eureka), Spring Cloud Config, rate limiting, and WebSockets/SSE. See [Roadmap](#14-roadmap--planned-architecture).

```mermaid
graph TD
    CLIENT --> GATEWAY[API Gateway]
    GATEWAY --> CDN --> DB1[(DB)]
    GATEWAY --> UM[User Management] --> DB2[(DB)]
    GATEWAY --> POSTS[Posts] --> DB3[(DB)]
```

---

## 4. Technology Stack

| Concern              | Technology                                                                    |
|----------------------|-------------------------------------------------------------------------------|
| Runtime              | Java 21, Spring Boot 4.2.0 / Spring Framework 7.1 (Web MVC, Data JPA, Validation, Actuator) |
| Persistence          | PostgreSQL 14, Hibernate 7.4, HikariCP                                        |
| Schema migrations    | Flyway 12.11 (`spring-boot-starter-flyway` + `flyway-database-postgresql`)    |
| Messaging            | Apache Kafka (Confluent 7.5 broker, KRaft mode), Spring Kafka 4.2             |
| Serialization        | Apache Avro 1.12 + Confluent Schema Registry / `kafka-avro-serializer` 8.0; Jackson 3.2 for JSON |
| Caching              | Redis 7.4 via Spring Cache + Lettuce                                          |
| Auth (token parsing) | Auth0 `java-jwt` 4.1                                                          |
| Input sanitization   | OWASP Java Encoder, OWASP Java HTML Sanitizer                                 |
| API docs             | springdoc-openapi 3.2 (`-webmvc-api` starter: OpenAPI JSON only, no Swagger UI) |
| Boilerplate          | Lombok                                                                        |
| Inter-service HTTP   | Spring Cloud OpenFeign 5.1 (`posts` → `cdn`, `user-management`)               |
| Testing              | JUnit 5, Spring Boot Test, Testcontainers 2.0 (Postgres, Kafka, Redis), ArchUnit, PIT, JaCoCo |
| Quality              | Spotless (google-java-format), PMD/CPD, SpotBugs, OWASP Dependency-Check, Maven Enforcer, SonarQube (local) |
| Containers           | Docker (multi-stage builds), docker-compose                                   |

---

## 5. Services

### 5.1 CDN Service (`cdn`)

Stores image files on the local filesystem and their metadata in Postgres.

- **Entry point:** `MomentoCDN`
- **Base path:** `/cdn/v1/assets/`
- **Schema:** `CDN`
- **Storage directory:** `cdn.storage.location=/var/cdn/storage`
- **Upload limit:** 5 MB (`spring.servlet.multipart.max-file-size` / `max-request-size`)
- **Supported media:** `image/png` (`.png`), `image/jpeg` (`.jpg`, `.jpeg`). Upper-case extensions are also accepted.

#### Endpoints

| Method | Path                           | Description                         | Success | Errors                    |
|--------|--------------------------------|-------------------------------------|---------|---------------------------|
| POST   | `/cdn/v1/assets/upload`        | Upload a file (multipart field `file`) | 200 + `AssetDto` | 413, 422, 500 |
| GET    | `/cdn/v1/assets/{fileName}`    | Download the stored file            | 200 + binary | 404, 422, 500        |

`AssetDto` response:

```json
{
  "fileName": "fb2ae93f-4c57-45dd-adce-8a9194b62254-fcdcc20a.png",
  "contentType": "image/png",
  "fileSize": 45366,
  "uploadDate": "2025-05-06T22:55:49.997508047"
}
```

#### Upload flow (`AssetServiceImpl.uploadAsset`)

1. `@ValidFile` (`FileValidator`) checks the file in this order:
   - It is not empty and is at least 4 bytes → `empty.file`.
   - The original filename has a non-blank extension → `faulty.file.name`.
   - The declared content type is PNG or JPEG → `invalid.content.type`.
   - The extension matches the content type → `type.mismatch`.
   - `ImageIO` can decode the bytes, **and** the magic bytes (`FF D8 FF` for JPEG, `89 50 4E 47` for PNG) match the declared type → `invalid.file.content`.
2. The service computes an **MD5** hash of the content. If an asset with that hash already exists, it returns the existing asset's metadata (**deduplication**). `CONTENT_HASH` has a unique constraint, so there is at most one asset per hash.
3. Otherwise it writes the file as `<random-UUID>-<first 8 hash chars>.<ext>` into the storage directory.
4. `AssetMetadataServiceImpl.storeAssetMetadata` saves the `Asset` row in a **new transaction** (`REQUIRES_NEW`, `SERIALIZABLE`). If the save fails, it deletes the file it just wrote and throws `InternalServiceException(file.process.failed)`. This includes the rare case where two identical files are uploaded at the same moment: the second insert hits the unique constraint and gets a `500`, and retrying it returns the first upload's asset.

#### Download flow (`getFileByName`)

1. `@ValidFileName` (`FileNameValidator`) checks the name against `^<uuid>-<8 alnum>\.(png|PNG|jpg|jpeg|JPG|JPEG)$`.
2. The service looks up the metadata by file name, then checks that the file exists on disk. If either is missing, it returns `404 file.not.found`.
3. It streams the file back as a `FileSystemResource` with `Content-Type` and `Content-Length` set.

---

### 5.2 User Management Service (`user-management`)

Manages user profiles and the follow graph.

- **Entry point:** `MomentoUserManagement` (`@EnableCaching`)
- **Base path:** `/users/v1/`
- **Schema:** `USER_MANAGEMENT`
- **Authentication model:** The client signs in with an external identity provider (Google, Facebook, LinkedIn, and Keycloak tokens are used in the tests). It then sends the provider's ID token as `Authorization: Bearer <jwt>`. `JwtServiceImpl` **decodes** the token and reads these claims:

| Profile field              | JWT claim(s) tried                         | Required |
|----------------------------|--------------------------------------------|----------|
| `authenticationProviderId` | `sub`                                      | yes      |
| `firstName`                | `given_name`, `first_name`, `firstName`    | yes      |
| `lastName`                 | `family_name`, `last_name`, `lastName`     | yes      |
| `email`                    | `email`                                    | yes      |
| `profilePictureUrl`        | `picture`                                  | no       |

If a required claim is missing, or the token can't be decoded, the service returns `400 invalid.token`.

> ⚠️ The service decodes the token but does not verify its signature. See [Known Issues](#15-known-issues--observations).

#### Endpoints

| Method | Path                               | Auth | Description                                         | Response              |
|--------|------------------------------------|------|-----------------------------------------------------|-----------------------|
| POST   | `/users/v1/register`               | ✔    | Create a profile from the JWT claims                | `UserProfileDto`      |
| GET    | `/users/v1/`                       | ✔    | Get the logged-in user's profile                    | `UserProfileDto`      |
| PUT    | `/users/v1/`                       | ✔    | Update first name, last name, profile picture URL   | `UserProfileDto`      |
| GET    | `/users/v1/followers?page&size`    | ✔    | Users who follow the logged-in user                 | `List<UserProfileDto>`|
| GET    | `/users/v1/follows?page&size`      | ✔    | Users the logged-in user follows                    | `List<UserProfileDto>`|
| GET    | `/users/v1/{userId}`               | –    | Get a user by id (cached)                           | `UserProfileDto`      |
| GET    | `/users/v1/{userId}/followers?page&size` | – | Followers of a user                             | `List<UserProfileDto>`|
| GET    | `/users/v1/{userId}/follows?page&size`   | – | Users that a user follows                       | `List<UserProfileDto>`|
| POST   | `/users/v1/{userId}/follow`        | ✔    | Follow a user (idempotent)                          | `UserFollowDto`       |
| POST   | `/users/v1/{userId}/unfollow`      | ✔    | Unfollow a user (idempotent)                        | `200` empty           |

Paging defaults are `page=0` and `size=10`.

**DTOs**

```java
record UserProfileDto(String id, String firstName, String lastName,
                      String profilePictureUrl, Long followsCount, Long followedCount)
record UpdateUserProfileDto(String firstName, String lastName, String profilePictureUrl)
record UserFollowDto(UserProfileDto follows, UserProfileDto followed)
```

#### Validation rules

| Annotation                   | Rule                                                                                       | Error key |
|------------------------------|--------------------------------------------------------------------------------------------|-----------|
| `@ValidUserId`               | UUID-shaped string (`8-4-4-4-12` alphanumerics)                                            | `invalid.user.id` |
| `@ValidPage`                 | `page >= 0`                                                                                | `invalid.page` |
| `@ValidPaging`               | `1 <= size <= 30`                                                                          | `invalid.paging` |
| `@ValidUpdateUserProfileDto` | Names: not blank, under 512 chars, and unchanged by both the OWASP HTML sanitizer and `Encode.forHtml` (blocks markup and special HTML chars). Picture URL: optional; if present it must not be blank, must be under 2048 chars, must match an RFC-3987 IRI regex, and must have a valid domain host. | `first/last.name.*`, `invalid.url`, `url.too.long`, `invalid.domain.address`, `invalid.input` |

#### Business rules (`UserManagementServiceImpl`)

- **Register** (`SERIALIZABLE`): rejects a provider id that is already registered (`user.already.registered`) and an email that is already in use (`email.already.registered`).
- **Follow** (`SERIALIZABLE`):
  - Following yourself returns `cannot.follow.self`.
  - If the follow already exists, it is returned unchanged.
  - Otherwise the service creates a `UserFollow`, increments `followsCount` on the follower and `followedCount` on the followed user, and publishes a `UserFollowAvro` event to Kafka.
- **Unfollow** (`SERIALIZABLE`): does nothing if no follow exists. Otherwise it decrements both counters and deletes the relation. It does **not** publish an event.
- **Update profile:** sets `updatedAt` and refreshes the user cache (`@CachePut`).
- **Naming convention:** a `UserFollow` row means "`follows` follows `followed`". The `followers` endpoints read by `followed`. The `follows` endpoints read by `follows`.

#### Service layering

`UserManagementController` → `UserService` (maps entities to DTOs) → `UserManagementService` (validation, transactions, caching, domain logic) → repositories / `JwtService` / `FollowProducerService`.

---

### 5.3 Notifications Service (`notifications`)

- **Entry point:** `MomentoNotifications`
- **Consumes:** topic `follow-topic`, consumer group `event-consumer-group`.
- **Consumer configuration** (`KafkaAvroConsumerConfiguration`):
  - `KafkaAvroDeserializer` with `specific.avro.reader=true`, producing generated `UserFollowAvro` objects.
  - `auto.offset.reset=earliest`, auto-commit disabled, **manual acknowledgment** (`AckMode.MANUAL`).
  - `max.poll.records=100`, listener concurrency 3.
- **Behaviour today:** `FollowConsumerServiceImpl.consumeUserFollow` logs the partition, offset, key and timestamp, then acknowledges the message. It does not deliver any notification yet.
- There are no REST endpoints and no database.

---

### 5.4 Posts Service (`posts`)

Image posts, likes and comments. It implements the endpoints from `overview.drawio`.

- **Entry point:** `MomentoPosts` (`@EnableFeignClients`)
- **Base path:** `/posts/v1/`
- **Schema:** `POST_MANAGEMENT`
- **Downstream services** (Spring Cloud OpenFeign, `client` package):
  - `UserManagementClient` → `GET /users/v1/`. It resolves the logged-in user by forwarding the caller's `Authorization` header unchanged. The posts service doesn't parse tokens itself.
  - `CdnClient` → `POST /cdn/v1/assets/upload`. It forwards the uploaded image. The stored `imageUrl` is `posts.cdn.asset-base-url` (default `/cdn/v1/assets/`) followed by the CDN file name.

#### Endpoints

| Method | Path                                                   | Auth | Description                                    | Response           |
|--------|--------------------------------------------------------|------|------------------------------------------------|--------------------|
| POST   | `/posts/v1/upload`                                     | ✔    | Multipart `file` (required) + `caption` (optional). Uploads to the CDN, then creates the post | `PostDto` |
| GET    | `/posts/v1/{postId}`                                   | –    | Get a post                                     | `PostDto`          |
| GET    | `/posts/v1/user/{userId}?page&size`                    | –    | A user's posts, newest first                   | `List<PostDto>`    |
| POST   | `/posts/v1/{postId}/like`                              | ✔    | Like a post (idempotent)                       | `PostDto`          |
| POST   | `/posts/v1/{postId}/unlike`                            | ✔    | Remove a like (idempotent)                     | `PostDto`          |
| GET    | `/posts/v1/{postId}/comments?page&size`                | –    | Comments, oldest first                         | `List<CommentDto>` |
| POST   | `/posts/v1/{postId}/comments`                          | ✔    | Body `{"content": "..."}`                      | `CommentDto`       |
| POST   | `/posts/v1/{postId}/comments/{commentId}/like`         | ✔    | Like a comment (idempotent)                    | `CommentDto`       |
| POST   | `/posts/v1/{postId}/comments/{commentId}/unlike`       | ✔    | Remove a comment like (idempotent)             | `CommentDto`       |

Paging defaults are `page=0` and `size=10`. The like and unlike endpoints return the updated counters.

```java
record PostDto(String id, String ownerId, String imageUrl, String caption,
               Long likesCount, Long commentsCount, OffsetDateTime createdAt, OffsetDateTime updatedAt)
record CommentDto(String id, String postId, String userId, String content,
                  Long likesCount, OffsetDateTime createdAt)
record CreateCommentDto(String content)
```

#### Domain model

| Entity        | Table          | Fields                                                                                     |
|---------------|----------------|--------------------------------------------------------------------------------------------|
| `Post`        | `POST`         | `id`, `ownerId`, `imageUrl`, `caption`, `likesCount`, `commentsCount`, `createdAt`, `updatedAt` |
| `Like`        | `POST_LIKE`    | `id`, `post`, `userId`, `createdAt`. Unique (`POST_ID`, `USER_ID`). The table isn't called `LIKE` because that's a reserved word in Postgres |
| `Comment`     | `COMMENT`      | `id`, `post`, `userId`, `content`, `likesCount`, `createdAt`                               |
| `CommentLike` | `COMMENT_LIKE` | `id`, `comment`, `userId`, `createdAt`. Unique (`COMMENT_ID`, `USER_ID`)                    |

Owner and user ids are user-management UUIDs. They are not foreign keys, since that data lives in another service's schema.

#### Validation rules

| Annotation             | Rule                                                                                  | Error key |
|------------------------|---------------------------------------------------------------------------------------|-----------|
| `@ValidPostId`, `@ValidCommentId`, `@ValidUserId` | UUID format                                                | `invalid.post.id`, `invalid.comment.id`, `invalid.user.id` |
| `@ValidPage` / `@ValidPaging` | `page >= 0` / `1 <= size <= 30`                                                | `invalid.page` / `invalid.paging` |
| `@ValidFile`           | File present and not empty. Type, size and content are checked by the CDN             | `empty.file` |
| `@ValidCaption`        | Optional (blank is stored as `null`). At most 2048 chars. No `<`, `>` or control characters other than tab and line breaks | `caption.too.long`, `caption.contains.invalid.characters` |
| `@ValidCommentContent` | Required. At most 1024 chars. Same character rules as captions                        | `comment.cannot.be.empty`, `comment.too.long`, `comment.contains.invalid.characters` |

Captions and comments are stored as written, so apostrophes, `&` and emoji are allowed. Clients must escape them when rendering.

#### Design notes

- **Layering:** `PostController` → `PostService` → `PostManagementService` → repositories and `CdnClient`.
  - `PostService` resolves the user through user-management and maps entities to DTOs.
  - `PostManagementService` validates input and owns the transactions.
  - The user is resolved before any transaction starts, so the HTTP call doesn't hold a database connection open. `createPost` is not transactional for the same reason: the CDN upload happens first, then a single insert.
- **Validation before upload:** the file and caption are validated before the CDN is called, so an invalid request doesn't leave an orphan image.
- **Counters:** likes and comments counters change through atomic `UPDATE ... SET x = x ± 1` queries, and decrements never go below 0. This runs at the default isolation level, so concurrent likes don't lose updates and don't hit serialization failures. The unique constraints block duplicate likes. If two concurrent requests race to create the same like, the loser gets `409 concurrent.modification`.
- **Downstream errors** (`RemoteServiceErrorDecoder`, `FeignConfiguration`):
  - A 4xx response with a Momento `ExceptionMessage` body is returned to the client with the same status and messages. Examples: `400 invalid.token` and `404 user.not.found` from user-management, `422 invalid.file.content` and `413` from the CDN.
  - 5xx responses, unreadable bodies, connection failures and timeouts become `503 service.unavailable`.
  - The caller's `Accept-Language` header is forwarded, so downstream messages are localized too.
- **Comment ownership:** a comment is looked up together with its post. A comment id used with the wrong post returns `404 comment.not.found`.

---

## 6. Database Schema

Every timestamp is `TIMESTAMP(6) WITH TIME ZONE`, and every id is a `UUID` generated by Hibernate (`GenerationType.UUID`).

### 6.1 Database per service

Each service has its **own database and its own credentials** on one shared PostgreSQL server:

| Service | Database | Role (owner) | Schema inside it |
|---------|----------|--------------|------------------|
| cdn | `cdn` | `cdn_svc` | `cdn` |
| user-management | `user_management` | `user_management_svc` | `user_management` |
| posts | `posts` | `posts_svc` | `post_management` |
| notifications | – (no database) | – | – |

- **Created by `db/init/01-service-databases.sh`.** The Postgres image runs it the first time its volume is initialised. It creates each role (`LOGIN`, not a superuser, can't create databases or roles) and a database owned by it, and **revokes the default `PUBLIC` connect right** on every database, including the administrative `postgres` one. Names and passwords come from `.env` (`<SERVICE>_DB_NAME`, `_DB_USER`, `_DB_PASSWORD`). The script creates **no tables**.
- **Isolation is enforced by Postgres.** A service's role can connect to its own database only; any other database refuses it with "User does not have CONNECT privilege". Postgres can't query across databases anyway, so no service can read or write another's data, and cross-service data must go through APIs or events.
- **Least privilege.** Services never use the `postgres` superuser, which is now only used to initialise the server. Each service owns its database, which is exactly what Flyway needs to create the schema and tables.
- **Each service gets only its own credentials.** In docker-compose, each service receives only its own `SPRING_DATASOURCE_URL/USERNAME/PASSWORD`. The services no longer load the whole `.env`.
- **Schemas are kept.** Each service still uses its named schema inside its database (`@Table(schema = "CDN")` etc.), so the move needed no code or migration changes.
- **Moving a service to its own Postgres server later** (for load or availability isolation) is a dump/restore plus a URL and credentials change. Nothing in the code changes.
- **Shared server, shared limits.** The three databases still share the server's CPU, memory, I/O and `max_connections`, and an outage of the server affects all services.

### 6.2 Migrations (Flyway)

Each service manages its schema with [Flyway](https://documentation.red-gate.com/flyway). Spring Boot runs the migrations on startup, before the JPA `EntityManagerFactory` is created, so a service never starts against an out-of-date schema. There is no shared init script and no hand-copied DDL any more.

| Service | Schema | Migrations | History table |
|---------|--------|------------|---------------|
| cdn | `cdn` | `cdn/src/main/resources/db/migration` | `cdn.flyway_schema_history` |
| user-management | `user_management` | `user-management/src/main/resources/db/migration` | `user_management.flyway_schema_history` |
| posts | `post_management` | `posts/src/main/resources/db/migration` | `post_management.flyway_schema_history` |
| notifications | – (no database) | – | – |

Every service has its own history table inside its own schema and database, so services migrate and deploy independently. Flyway connects as the service's own role, which owns the database and so can create the schema.

| Setting (in each `application.properties`) | Why |
|---|---|
| `spring.flyway.schemas=<schema>` | Flyway creates the schema if it's missing and keeps its history table there. The name is **lower case** on purpose: Flyway quotes schema names, while Postgres folds the unquoted names used in the SQL and the JPA mappings (`@Table(schema = "CDN")`) to lower case. |
| `spring.jpa.hibernate.ddl-auto=validate` | Hibernate checks on startup that every entity matches the migrated schema (tables, columns and types, but not constraints or indexes), so a missing migration fails fast instead of at the first query. |

Baselining is deliberately **off**. Flyway refuses to start on a schema that already has tables but no history table, rather than guessing which version it is at. A database created by the old `db/ddl.sql` init script is therefore not adopted: recreate it with `docker compose down -v`.

**Current migrations:**

| Service | Migration | Content |
|---------|-----------|---------|
| cdn | `V1__initial_schema.sql` | `ASSET` table, as the old `db/ddl.sql` created it |
| cdn | `V2__unique_content_hash.sql` | Unique constraint on `CONTENT_HASH` (replacing the plain index). Existing duplicates aren't deleted, because posts reference assets by file name and a deleted row would break that post's image. The oldest row per hash keeps the real hash; later duplicates get `<hash>-duplicate-<id>`, still download by name, and are no longer used for deduplication. |
| user-management | `V1__initial_schema.sql` | `USER_PROFILE`, `USER_FOLLOW`, as the old `db/ddl.sql` created them |
| posts | `V1__initial_schema.sql` | `POST`, `POST_LIKE`, `COMMENT`, `COMMENT_LIKE`, as the old `db/ddl.sql` created them |

**Adding a change:**
1. Add `V<next>__<description>.sql` to the service's `db/migration` folder. Use schema-qualified names (`CDN.ASSET`).
2. Never edit a migration that has been applied anywhere. Flyway checksums applied migrations and refuses to start if one changes.
3. Update the JPA entity in the same change; `validate` catches a mismatch.
4. Run the integration tests: Testcontainers starts an empty Postgres and the service applies all migrations to it, so the tests exercise the real migration path.

**Running migrations manually:** see [`Manual-Migrations.md`](Manual-Migrations.md) for the Maven command, and a proposal to make manual migration the only path.

**Resetting a local database:** `docker compose down -v` removes the Postgres volume. On the next `up` the init script recreates the databases and roles, and each service recreates its schema.

### 6.3 Tables

```mermaid
erDiagram
    CDN_ASSET {
        UUID ID PK
        VARCHAR FILE_NAME "indexed"
        VARCHAR CONTENT_TYPE
        VARCHAR CONTENT_HASH UK "MD5"
        BIGINT FILE_SIZE
        TIMESTAMPTZ UPLOAD_TIME
    }

    USER_PROFILE {
        UUID ID PK
        VARCHAR FIRST_NAME
        VARCHAR LAST_NAME
        VARCHAR EMAIL UK
        TIMESTAMPTZ CREATED_AT
        TIMESTAMPTZ UPDATED_AT
        VARCHAR PROFILE_PICTURE_URL
        VARCHAR AUTHENTICATION_PROVIDER_ID UK
        BIGINT FOLLOWS_COUNT "CHECK >= 0"
        BIGINT FOLLOWED_COUNT "CHECK >= 0"
    }

    USER_FOLLOW {
        UUID ID PK
        UUID FOLLOWS_ID FK
        UUID FOLLOWED_ID FK
        TIMESTAMPTZ CREATED_AT
    }

    USER_PROFILE ||--o{ USER_FOLLOW : "follows (FOLLOWS_ID)"
    USER_PROFILE ||--o{ USER_FOLLOW : "is followed (FOLLOWED_ID)"
```

- `CDN.ASSET` has a unique constraint on `CONTENT_HASH` (`CONTENT_HASH_UNIQUE`) and a plain index on `FILE_NAME`.
- `USER_FOLLOW` has a unique constraint on (`FOLLOWS_ID`, `FOLLOWED_ID`) and indexes on both columns.
- `POST_MANAGEMENT`:
  - `POST` (owner index on `OWNER_ID, CREATED_AT DESC`), `POST_LIKE`, `COMMENT` (index on `POST_ID, CREATED_AT`) and `COMMENT_LIKE`.
  - Likes and comments use foreign keys with `ON DELETE CASCADE`.
  - Unique (`POST_ID`, `USER_ID`) and (`COMMENT_ID`, `USER_ID`).
  - Counters have `CHECK >= 0`.

---

## 7. Messaging (Kafka + Avro)

| Topic          | Producer          | Consumer       | Key            | Value             |
|----------------|-------------------|----------------|----------------|-------------------|
| `follow-topic` | user-management   | notifications  | `UserFollow.id`| `UserFollowAvro`  |

Schema (`src/main/avro/UserFollowAvro.avsc`, identical in both modules):

```json
{
  "type": "record",
  "name": "UserFollowAvro",
  "namespace": "gr.evansp.momento.avro",
  "fields": [
    {"name": "follows",  "type": "string"},
    {"name": "followed", "type": "string"},
    {"name": "date",     "type": {"type": "int", "logicalType": "date"}}
  ]
}
```

- `avro-maven-plugin` generates the Java class into `src/main/java/gr/evansp/momento/avro/` during `generate-sources`. The generated class is committed, and PMD excludes it.
- **Producer settings:** `acks=all`, idempotence enabled, `retries=3`, `linger.ms=1`, schema auto-registration with `use.latest.version=true`. Sends are asynchronous. A failed send is only logged.
- **Broker:** single-node Confluent Kafka in KRaft mode. Containers use the internal listener `kafka:19092`; the host uses `localhost:9092`. Topics are auto-created.

---

## 8. Caching (Redis)

Redis caching is used only in user-management.

| Cache       | Populated by                                    | Key            |
|-------------|-------------------------------------------------|----------------|
| `userCache` | `register` (`@Cacheable`), `getUser` (`@Cacheable`), `updateProfile` (`@CachePut`) | user id |

- **TTL:** 60 minutes. Null values are not cached.
- **Serialization:** values are stored as JSON via `GenericJacksonJsonRedisSerializer` (Jackson 3, which handles `java.time` natively), with the `Hibernate7Module` registered and lazy loading not forced.
- **Failure handling:** a custom `CacheErrorHandler` logs Redis errors and does not rethrow them, so a Redis outage degrades the service instead of failing requests.
- **Connection:** Lettuce pool (8 connections), 2 s connect and command timeouts.

---

## 9. Error Handling & Internationalization

Every service with a REST API has a `@ControllerAdvice GlobalExceptionHandler`. Errors use one response shape:

```json
{ "messages": { "<message.key>": "<localized message>" } }
```

| Exception                               | HTTP |
|-----------------------------------------|------|
| `ConstraintViolationException` (Bean Validation) | 422 (one entry per violation) |
| `ResourceNotFoundException`             | 404  |
| `LogicException` (user-management)      | 400  |
| `InternalServiceException` (cdn)        | 500  |
| `MaxUploadSizeExceededException` (cdn)  | 413  |
| `MissingRequestHeaderException` (user-management) | 400 `authorization.header.not.present` |
| `HttpRequestMethodNotSupportedException`| 405  |
| `NoResourceFoundException`, `MethodArgumentTypeMismatchException`, `HttpMessageNotReadableException`, `HttpMediaTypeNotSupportedException` | 400 |
| `RemoteServiceException` (posts)        | status and messages of the downstream 4xx response |
| `ServiceUnavailableException`, `FeignException` (posts) | 503 `service.unavailable` |
| `DataIntegrityViolationException` (posts) | 409 `concurrent.modification` |
| `MethodArgumentNotValidException` (posts, `@Valid` bodies) | 422 (one entry per violation) |
| any other `Exception`                   | 500 `internal.server.error` |

The posts handler returns **404** for `NoResourceFoundException`. cdn and user-management return 400.

**i18n:** Messages are resolved from the request `Accept-Language` header.

- `messages_{en,el}.properties` hold exception messages.
- `ValidationMessages_{en,el}.properties` hold Bean Validation messages.
- English and Greek are supported.

---

## 10. Configuration

### Environment (`../.env`, used by docker-compose)

| Variable | Purpose | Used by |
|----------|---------|---------|
| `POSTGRES_USER`, `POSTGRES_PASSWORD` | Postgres server administrator. Only initialises the server, never used by a service | `db` |
| `CDN_DB_NAME`, `CDN_DB_USER`, `CDN_DB_PASSWORD` | cdn's database, role and password (`cdn` / `cdn_svc`) | `db` init script; `cdn` as `SPRING_DATASOURCE_URL/USERNAME/PASSWORD` |
| `USER_MANAGEMENT_DB_NAME`, `USER_MANAGEMENT_DB_USER`, `USER_MANAGEMENT_DB_PASSWORD` | user-management's database, role and password | `db` init script; `user-management` |
| `POSTS_DB_NAME`, `POSTS_DB_USER`, `POSTS_DB_PASSWORD` | posts' database, role and password | `db` init script; `posts` |

docker-compose passes each service **only its own** three values, mapped to `SPRING_DATASOURCE_URL` (`jdbc:postgresql://db:5432/<SERVICE>_DB_NAME`), `SPRING_DATASOURCE_USERNAME` and `SPRING_DATASOURCE_PASSWORD`. The services don't load `.env` themselves. The init script reads the `*_DB_*` values only when the Postgres volume is first initialised: after changing them, recreate it with `docker compose down -v`.

### Notable application properties

| Service          | Property                                         | Default                       |
|------------------|--------------------------------------------------|-------------------------------|
| cdn, user-management, posts | `spring.flyway.schemas`               | `cdn` / `user_management` / `post_management` |
| cdn, user-management, posts | `spring.jpa.hibernate.ddl-auto`       | `validate`                    |
| cdn              | `cdn.storage.location`                           | `/var/cdn/storage`            |
| cdn              | `spring.servlet.multipart.max-file-size`         | `5MB`                         |
| user-management  | `spring.kafka.bootstrap-servers`                 | `${KAFKA_BOOTSTRAP_SERVERS:kafka:19092}` |
| user-management  | `spring.kafka.producer.properties.schema.registry.url` | `${KAFKA_SCHEMA_REGISTRY:http://schema-registry:8081}` |
| user-management  | `spring.kafka.follow.topic`                      | `follow-topic`                |
| user-management  | `spring.data.redis.host` / `port`                | `redis` / `6379`              |
| user-management  | HikariCP pool                                    | min 5 / max 20, leak detection 60 s |
| notifications    | `spring.kafka.consumer.group-id`                 | `event-consumer-group`        |
| posts            | `posts.clients.user-management.url` / `posts.clients.cdn.url` | `${USER_MANAGEMENT_URL:http://user-management:8080}` / `${CDN_URL:http://cdn:8080}` |
| posts            | `posts.cdn.asset-base-url`                       | `${CDN_ASSET_BASE_URL:/cdn/v1/assets/}` |
| posts            | Feign timeouts                                   | connect 2 s, read 10 s |
| posts            | `spring.datasource.*`                            | from `SPRING_DATASOURCE_*` (no defaults) |

### Ports (docker-compose)

| Container        | Host port |
|------------------|-----------|
| cdn              | 8080      |
| schema-registry  | 8081      |
| user-management  | 8082      |
| notifications    | 8083      |
| posts            | 8084      |
| postgres         | 5432      |
| redis            | 6379      |
| kafka            | 9092 (external), 9093 (controller) |
| sonarqube        | 9000      |

The OpenAPI description comes from springdoc and is served as JSON at `/v3/api-docs` on cdn, user-management and posts (for example `http://localhost:8080/v3/api-docs` for the CDN). The services use the `springdoc-openapi-starter-webmvc-api` starter, so there is no Swagger UI.

### Management endpoints (Spring Boot Actuator)

Every service serves Actuator on a separate management port, `8081` inside the container (`MANAGEMENT_PORT`). That port is not published by docker-compose and must never be routed through the gateway. Nothing under `/actuator` is served on the application port.

| Endpoint | Purpose |
|----------|---------|
| `/actuator/health/liveness` | Is the process healthy? Only reflects the application itself, never remote dependencies, so an outage of Postgres or Kafka never restarts every instance at once. |
| `/actuator/health/readiness` | Can this instance serve traffic right now? Used by the compose `healthcheck` (and later Kubernetes readiness probes). |
| `/actuator/health` | Overall status. Details are hidden (`show-details=never`). |
| `/actuator/info` | Build information (artifact, version, build time) from the `build-info` goal. |

What each service's readiness checks:

| Service | Readiness includes | Deliberately left out |
|---------|-------------------|-----------------------|
| cdn | `db`, `diskSpace` (on `cdn.storage.location`) | – |
| user-management | `db` | `redis` (cache errors are tolerated), Kafka |
| posts | `db` | user-management, cdn (a downstream outage must not take posts out of rotation) |
| notifications | application state only | Kafka (consumption just pauses) |

From inside the compose network: `docker exec posts wget -qO- http://localhost:8081/actuator/health/readiness`.

---

## 11. Building & Running

### Prerequisites

- JDK 21+ and Maven 3.9+. The Maven Enforcer plugin requires both when it is enabled.
- Docker and Docker Compose. They are also needed to run the integration tests (Testcontainers).

### Build

```bash
mvn clean install                       # compile + package; tests and quality gates are skipped by default
mvn clean install -DskipTests=false     # run unit + integration tests
```

Every quality gate is **off by default** and turned on with a flag:

| Flag                          | Enables                     |
|-------------------------------|-----------------------------|
| `-DskipTests=false`           | Surefire tests              |
| `-DskipPitest=false`          | PIT mutation testing        |
| `-DskipSpotless=false`        | Spotless format check/apply |
| `-DskipPmd=false`             | PMD + CPD                   |
| `-DskipSpotbugs=false`        | SpotBugs                    |
| `-DskipEnforcer=false`        | Maven Enforcer rules        |
| `-DskipDependencyCheck=false` | OWASP Dependency-Check (needs `-DnvdApiKey=...`) |

### Run the stack

```bash
docker compose up --build
```

- Each service image is a multi-stage build: `maven:3.9-eclipse-temurin-21` builds the jar, and `eclipse-temurin:21-jre-alpine` runs it. The build context is the repo root, because every module's POM is needed to resolve the reactor.
- The CDN mounts the host directory `C:/var/cdn/storage` at `/var/cdn/storage`. Change it to a suitable path on non-Windows hosts.
- On first start, Postgres runs `db/init/01-service-databases.sh`, which creates one empty database and one owner role per service. `db` has a `pg_isready` healthcheck over TCP, which passes only after that script has finished, and cdn, user-management and posts wait for it (`condition: service_healthy`). Each service then runs its Flyway migrations in its own database.
- To start from a clean database, run `docker compose down -v`. You **must** do this once if your local Postgres volume predates database-per-service (it was created by the old `db/ddl.sql`, or by the single shared `db` database). Init scripts only run on an empty volume, so the service databases and roles wouldn't exist, and the services would fail to connect.

### Run a service locally (outside Docker)

The services expect the Docker hostnames `kafka`, `schema-registry` and `redis`. Either override them, for example:

```bash
KAFKA_BOOTSTRAP_SERVERS=localhost:9092 KAFKA_SCHEMA_REGISTRY=http://localhost:8081 \
SPRING_DATA_REDIS_HOST=localhost \
SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5432/user_management \
SPRING_DATASOURCE_USERNAME=user_management_svc SPRING_DATASOURCE_PASSWORD=user_management_svc_password \
mvn -pl user-management spring-boot:run
```

or add those hostnames to your hosts file. For the CDN, create the storage directory first (`/var/cdn/storage`), as the CI pipeline does. A service started this way also applies its own migrations to the database it points at.

---

## 12. Testing

| Module          | Test classes                                                                                          | Tests run (incl. parameterized and ArchUnit) |
|-----------------|-------------------------------------------------------------------------------------------------------|---------------|
| cdn             | `TestCDNController`, `TestAssetService`, `TestAssetMetadataService`, `TestAssetRepository`, `TestAsset`, `TestFileValidator`, `TestFileNameValidator`, `TestFileContentTypes`, `TestExceptions`, `TestGlobalExceptionHandler`, `TestActuatorEndpoints`, `ArchitectureTest` | 144 |
| user-management | `TestUserManagementController(Unit)`, `TestUserManagementService(Unit)`, `TestJwtService`, `TestJwtServiceClaims`, `TestFollowProducerService`, `TestUserProfileRepository`, `TestModels`, exception and validator tests, `TestActuatorEndpoints`, `ArchitectureTest` | 198 |
| notifications   | `TestFollowConsumerService`, `ArchitectureTest`                                                       | 48 |
| posts           | `TestPostController`, `TestPostManagementService` (Testcontainers Postgres; the Feign clients are `@MockitoBean`s), `TestModels`, `TestValidators`, `TestValidatorsWithMockedContext`, `TestRemoteServiceErrorDecoder`, `TestGlobalExceptionHandler`, `TestActuatorEndpoints`, `ArchitectureTest` | 136 |

- **Integration tests** extend `AbstractIntegrationTest`, which starts Testcontainers once per JVM:
  - **cdn, posts:** Postgres 14.
  - **user-management:** Postgres 14, Kafka (KRaft), Schema Registry and Redis on a shared network.
  - The Postgres container starts **empty**. The service's own Flyway migrations create the schema when the Spring context starts, and Hibernate validates the entities against it. There is no test-only DDL to keep in sync.
  - Properties are wired in with `@DynamicPropertySource`. Tables are cleaned before and after each test.
- **Actuator tests** (`TestActuatorEndpoints`) check the liveness, readiness and info endpoints on the management port.
- **Test data:** sample PNG/JPEG images (cdn) and sample JWTs from Google, Facebook, LinkedIn and Keycloak (user-management, `src/test/resources/util/`).
- **ArchUnit** (`ArchitectureTest`) enforces:
  - Strict layering: Controller → Service → Repository.
  - The model does not depend on the controller, service, repository or DTO layers.
  - Controllers do not touch persistence APIs.
  - Services do not depend on the web or servlet layer.
  - …and more naming and placement rules.
- **Mutation testing:** PIT with JUnit 5. The build fails below these thresholds: mutation 60%, line coverage 70%, test strength 70%. JaCoCo produces coverage reports.

---

## 13. Code Quality & CI

### Static analysis configured in the parent POM

- **Spotless:** google-java-format 1.19.2 (GOOGLE style), import ordering, unused-import removal.
- **PMD:** `../pmd-ruleset.xml` (bestpractices, errorprone, multithreading, performance, security). Fails on priority ≤ 3. Tests and generated Avro code are excluded. **CPD** (copy-paste detection) also runs.
- **SpotBugs:** effort Max, threshold Medium, fails on error.
- **OWASP Dependency-Check:** fails on CVSS ≥ 7. Uses the NVD API, hence the README notice.
- **Maven Enforcer:**
  - Requires Maven ≥ 3.9 and Java ≥ 21.
  - Bans snapshots, dynamic versions and duplicate dependency versions.
  - Requires dependency convergence and upper-bound dependencies.
  - Bans `commons-logging`, log4j 1, `junit:junit` and `javax.servlet-api`.
- **SonarQube:** available locally through docker-compose on port 9000.

### GitHub Actions (`../.github/workflows/main.yml`)

Runs on pushes to `main` and on manual dispatch. In-progress runs for the same ref are cancelled.

```mermaid
graph LR
    build[Build<br/>mvn clean install] --> test[Tests<br/>-DskipTests=false]
    build --> pit[Mutation tests<br/>PIT]
    test --> spotless[Spotless]
    test --> owasp[OWASP Dependency Check]
    test --> pmd[PMD]
    test --> cpd[CPD]
    test --> enforcer[Enforcer]
    test --> spotbugs[SpotBugs]
```

All jobs run on `ubuntu-latest` with Temurin JDK 21 and a Maven cache. The test and mutation jobs create `/var/cdn/storage` first. The OWASP job needs the `NVD_API_KEY` repository secret.

---

## 14. Roadmap / Planned Architecture

The README describes the target system:

- **Services:** User, Post, **Feed** (aggregates followed users' posts, using Redis sorted sets), Notification, Like/Comment, and Media Storage (object storage + CDN).
- **API Gateway** (Spring Cloud Gateway or Nginx): routing, authentication and authorization, rate limiting, load balancing.
- **Service registry** (Eureka) and **centralized configuration** (Spring Cloud Config).
- **Events:** post creation, likes and comments published to Kafka. Feed and Notification services subscribe to them.
- **Real-time delivery:** WebSockets/SSE for feeds and notifications, plus possible Firebase push notifications.
- **Search:** Elasticsearch for users and posts.
- **Deployment:** Kubernetes.

Open TODOs listed in the README:

- Finish Redis caching, including caching at the repository level.
- Review locking (optimistic vs. pessimistic), transaction isolation levels and propagation.
- Run an FMEA. Rethink date handling.
- Restructure the project. Clean up the POMs.
- Enhance `UserFollowAvro`. Design notifications (WebSockets).
- Add Gatling stress tests and Spring Modulith.
- Add a batch job that deletes CDN files not referenced by any post.
- Add chat and post tags.
- Add profiles for local, Docker and production environments.

Done since the README list was started: Spring Boot Actuator health probes, Flyway migrations per service, and database per service (one database and role per service on one Postgres server).

> Note: the README mentions **Protocol Buffers** for serialization, but the implementation uses **Avro** with Confluent Schema Registry.

---

## 15. Known Issues & Observations

I found these while reviewing the code. They are recorded here as reference for future work.

### Security

1. **JWT signatures are not verified.** `JwtServiceImpl` uses `JWT.decode(...)`, which only parses the token. Anyone can forge a token with any `sub` or `email` and act as that user. The service should verify tokens against the provider's JWKS, or rely on a gateway or Keycloak that does.
2. **`../.env` is committed to git.** It contains database credentials. Consider adding it to `../.gitignore` and committing a `.env.example` instead.
3. **Posts trusts user-management for authentication.** Posts forwards the token to user-management, so it inherits issue 1. Once user-management verifies signatures, posts is covered too.

### Correctness

4. **Stale user cache after follow/unfollow.** `follow` and `unfollow` change `followsCount` and `followedCount` but do not evict or update `userCache`. `GET /users/v1/{userId}` can return outdated counts for up to 60 minutes.
5. **Concurrent identical uploads: the second one gets a 500.** With the `CONTENT_HASH` unique constraint, if two uploads of the same file race past the deduplication lookup, the second insert fails. Its file is cleaned up and it gets `500 file.process.failed`. A retry returns the existing asset. It could instead catch the constraint violation and return the winning asset directly.
6. **`unfollow` on yourself returns `cannot.follow.self`.** It works, but the message is about following, not unfollowing.
7. **`NoResourceFoundException` returns 400** in cdn and user-management, not 404. Posts returns 404.
8. **Posts by an unknown user return an empty list**, not 404. `GET /posts/v1/user/{userId}` doesn't call user-management, so reading posts keeps working while user-management is down.
9. **Images can be orphaned in the CDN.** If the CDN upload succeeds but the post insert fails, the image stays in the CDN. The README's planned clean-up batch job would cover this.

### Completeness

10. Posts can't be deleted or edited yet. The README mentions it, but the diagram doesn't. Like and comment events aren't published to Kafka yet either (README plan).
11. `notifications` only logs and acknowledges events. Unfollow events are not published at all.
12. The CDN volume in `../docker-compose.yml` uses a Windows host path (`C:/var/cdn/storage`).
13. The service databases share one Postgres **server**. Data and credentials are isolated, but an outage, restart or upgrade of that server affects all services at once, and they share its CPU, memory, I/O and `max_connections`. This is a deliberate trade-off for now; any service can be moved to its own server with only a URL and credentials change (see `Architecture.md` §5.1).

### Resolved since the previous review

- **CDN served JPEGs as `image/png`.** `FileContentTypes.getContentType` now strips the dot from the extension, so the content type matches.
- **Shared init script and copied test DDL.** `db/ddl.sql` and the `src/test/resources/sql/ddl.sql` copies have been replaced by per-service Flyway migrations, which the tests run too.
- **Shared database and superuser.** Each service now has its own database and owner role on the Postgres server, can connect to its own database only, and receives only its own credentials. The superuser is no longer used by any service (§6.1).
- **Content-hash uniqueness differed between entity and schema.** The cdn `V2__unique_content_hash.sql` migration adds the unique constraint the `Asset` entity declares.
- **SpotBugs failed on `user-management`.** The root `spotbugs-exclude.xml` now excludes generated Avro code and the JPA-entity `EI_EXPOSE_REP` patterns in every module, and SpotBugs passes everywhere. The redundant `posts/spotbugs-exclude.xml` has been removed, so every module uses the root filter.
