# Momento — Proposal: Run Flyway Migrations Manually Only

> **Status: proposal, not implemented.** Today every database-backed service (cdn, user-management, posts) applies its own Flyway migrations on startup (see [`Documentation.md`](Documentation.md) §6.2). This document describes what would change so that migrations are applied **only** by an explicit, manual step, and the options for doing it.
>
> Related: [`Architecture.md`](Architecture.md) §5.1 (per-service database roles) and §5.3 (schema evolution).

---

## Table of Contents

1. [Why](#1-why)
2. [Current Behaviour](#2-current-behaviour)
3. [Running Migrations Manually Today](#3-running-migrations-manually-today)
4. [Change 1: Stop the Services from Migrating](#4-change-1-stop-the-services-from-migrating)
5. [Change 2: Keep Migrating in Tests](#5-change-2-keep-migrating-in-tests)
6. [Change 3: docker-compose Needs a Migration Step](#6-change-3-docker-compose-needs-a-migration-step)
7. [Optional: Separate Database Roles](#7-optional-separate-database-roles)
8. [Optional: Configure the Flyway Maven Plugin](#8-optional-configure-the-flyway-maven-plugin)
9. [Documentation to Update](#9-documentation-to-update)
10. [Recommendation](#10-recommendation)

---

## 1. Why

Migrating on startup is convenient, but it ties schema changes to application deployments:

- The running service needs DDL rights on its schema, so a compromised or buggy service can alter or drop its own tables.
- A schema change happens whenever an instance starts, not at a moment someone chose. Long migrations delay startup and readiness.
- Reviewing or approving a schema change separately from the code that uses it isn't possible.

Running migrations as a separate, explicit step makes the schema change visible and controllable, and lets the services connect with data-only (DML) credentials.

---

## 2. Current Behaviour

| Aspect | Today |
|--------|-------|
| Who migrates | Each service, on startup, before JPA starts (`spring-boot-starter-flyway`) |
| Schemas / history tables | `cdn`, `user_management`, `post_management`, each with its own `flyway_schema_history` |
| Startup check | Flyway validates checksums of applied migrations. Hibernate `ddl-auto=validate` checks tables, columns and types |
| Tests | Testcontainers starts an empty Postgres, and the service migrates it on startup |
| docker-compose | On first start, `db/init` creates an empty database and owner role per service, and each service creates its schema and tables on its first startup |
| Credentials | Database per service: one owner role per service (`cdn_svc`, `user_management_svc`, `posts_svc`), used both to migrate and to serve (`Documentation.md` §6.1) |

---

## 3. Running Migrations Manually Today

This already works without any POM changes, through the Flyway Maven plugin's full coordinates (the version matches the Flyway that Spring Boot 4.2 manages). It has been tested on cdn: `info` → `migrate` → `info`.

```bash
mvn compile org.flywaydb:flyway-maven-plugin:12.11.0:migrate -pl cdn \
  -Dflyway.url=jdbc:postgresql://localhost:5432/cdn \
  -Dflyway.user=cdn_svc -Dflyway.password=cdn_svc_password \
  -Dflyway.schemas=cdn \
  -Dflyway.locations=classpath:db/migration
```

| Service | `-pl` | Database (end of `-Dflyway.url`) | `-Dflyway.user` / password | `-Dflyway.schemas` |
|---------|-------|----------------------------------|----------------------------|--------------------|
| cdn | `cdn` | `cdn` | `cdn_svc` / `cdn_svc_password` | `cdn` |
| user-management | `user-management` | `user_management` | `user_management_svc` / `user_management_svc_password` | `user_management` |
| posts | `posts` | `posts` | `posts_svc` / `posts_svc_password` | `post_management` |

With database per service, each service is migrated in **its own database, as its own role** (the values in `.env`). The role owns the database, so it can create the schema and history table. Other roles, including other services', are refused.

- `compile` comes first so `db/migration` is in `target/classes`, where `classpath:db/migration` finds it.
- `-Dflyway.schemas` **must** match `spring.flyway.schemas` in the service's `application.properties`. Otherwise the history table is created in a different schema from the one the service checks.
- Useful goals besides `migrate`:
  - `info` lists applied and pending migrations.
  - `validate` checks checksums without changing anything.
  - `baseline` is the one-time adoption of an existing database (see below).
- **Avoid `clean`.** It drops everything in the schema.
- Don't pass `-q`. Flyway logs at INFO level, so its output would be hidden.

**Adopting an existing database** created by the old `db/ddl.sql` (tables present, no history table): back it up, check that its schema matches `V1`, run the `baseline` goal with `-Dflyway.baselineVersion=1`, then `migrate`.

---

## 4. Change 1: Stop the Services from Migrating

Applies to cdn, user-management and posts. Notifications has no database.

### Option A: Disable Flyway in the services

```properties
spring.flyway.enabled=false
```

| Pros | Cons |
|------|------|
| One line per service, no code | The service starts even if a migration is **pending**, as long as Hibernate's table/column check happens to pass (for example a missing constraint or index goes unnoticed) |
| Flyway never touches the database from the app | Edited migrations (checksum mismatches) are no longer detected |
| | The app no longer even needs the Flyway dependency, which makes it easy to forget the manual step |

### Option B: Validate on startup, never migrate (recommended)

Keep Flyway enabled, but replace its "migrate" step with "validate" using a `FlywayMigrationStrategy` bean in each service's `configuration` package:

```java
package gr.evansp.momento.configuration;

import org.flywaydb.core.Flyway;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Migrations are applied manually: on startup the schema is only validated, never changed. */
@Configuration
public class FlywayConfiguration {

  @Bean
  @ConditionalOnProperty(
      name = "momento.flyway.migrate-on-startup",
      havingValue = "false",
      matchIfMissing = true)
  FlywayMigrationStrategy validateOnly() {
    return Flyway::validate;
  }
}
```

With no `FlywayMigrationStrategy` bean, Spring Boot migrates as it does today. The property only exists so the tests can switch the old behaviour back on (§5).

(In Spring Boot 4 the interface lives in `org.springframework.boot.flyway.autoconfigure`, part of the `spring-boot-flyway` module.)

| Pros | Cons |
|------|------|
| The service **refuses to start** if a migration is pending or an applied one was edited, with a clear Flyway error | A small configuration class per service (three copies, the same trade-off as the other shared configuration) |
| The service never changes the schema | |
| Works with a DML-only database role (§7) | |

Note: by default `validate` treats a pending migration as an error ("Detected resolved migration not applied to database"), which is what makes the startup check useful. Migrations that exist in the database but not in the code (`*:future`) are ignored by default, so an instance of the previous release keeps starting during a rolling deployment after the schema has been migrated ahead of it.

---

## 5. Change 2: Keep Migrating in Tests

The integration tests depend on startup migrations to build the empty Testcontainers database, so they have to keep the current behaviour.

| Module | Where to switch it on |
|--------|-----------------------|
| cdn, posts | `registry.add("momento.flyway.migrate-on-startup", () -> "true");` in `AbstractIntegrationTest`'s `@DynamicPropertySource` |
| user-management | `momento.flyway.migrate-on-startup=true` in `src/test/resources/application.properties` (or the same `registry.add` call) |

Don't add a `src/test/resources/application.properties` to cdn or posts. It would **replace** the main `application.properties` on the test classpath, which is why user-management's test copy duplicates its main configuration.

With option A, the equivalent is `registry.add("spring.flyway.enabled", () -> "true")`.

---

## 6. Change 3: docker-compose Needs a Migration Step

After Change 1, a fresh `docker compose up` would fail: nothing creates the schemas, so the services either fail validation (option B) or fail Hibernate's schema check (option A).

### Option 1: One-shot migration containers in compose (recommended)

One `flyway/flyway` container per service, with that service's migrations mounted. Each service waits for its migration to finish:

```yaml
  cdn-migrations:
    image: flyway/flyway:12
    container_name: cdn-migrations
    command: >
      -url=jdbc:postgresql://db:5432/${CDN_DB_NAME}
      -user=${CDN_DB_USER} -password=${CDN_DB_PASSWORD}
      -schemas=cdn -locations=filesystem:/flyway/sql
      migrate
    volumes:
      - ./cdn/src/main/resources/db/migration:/flyway/sql:ro
    depends_on:
      db:
        condition: service_healthy

  cdn:
    # ...
    depends_on:
      db:
        condition: service_healthy
      cdn-migrations:
        condition: service_completed_successfully
```

The same applies to `user-management-migrations` (schema `user_management`) and `posts-migrations` (schema `post_management`). `docker compose up` keeps working, and the migration is still a separate, visible step: it can be run on its own with `docker compose run --rm cdn-migrations`.

> Untested sketch: check the exact `flyway/flyway` image tag matching Flyway 12.11 before use.

### Option 2: Migrate by hand before `up`

Start `db` first (`docker compose up -d db`), run the Maven command from §3 for each of the three services, then `docker compose up`. This needs no compose changes, but it's easy to forget, and a fresh checkout no longer starts with a single command.

---

## 7. Optional: Separate Database Roles

This is where manual migration pays off most. It's the "separate migration and runtime roles" next step from `Architecture.md` §5.1.

Database per service already gives each service its own database and an **owner role** (`cdn_svc`, …), created by `db/init/01-service-databases.sh`. Today the running service uses that owner role, because it migrates on startup. With manual migrations, the owner role is only needed by the migration step, and the service can run with a new, weaker role:

| Role | Used by | Rights |
|------|---------|--------|
| `<service>_svc` (exists today, for example `cdn_svc`) | The manual migration step only | Owns the database and schema: DDL, creates the history table |
| `<service>_app` (new, for example `cdn_app`) | The running service's datasource | `CONNECT` on its database, `USAGE` on the schema, `SELECT/INSERT/UPDATE/DELETE` on its tables, plus `SELECT` on `flyway_schema_history` for the startup validation (option B) |

Grant the app role access to tables created by future migrations once, as the owner:

```sql
ALTER DEFAULT PRIVILEGES FOR ROLE cdn_svc IN SCHEMA cdn
  GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO cdn_app;
```

The `_app` roles and their `CONNECT` grants would be added to `db/init/01-service-databases.sh`, next to the owner roles. Their credentials go in `.env` (for example `CDN_DB_APP_USER` / `CDN_DB_APP_PASSWORD`), and compose would pass the service only the `_app` credentials, and the migration step only the owner credentials. The schema itself only exists after the first migration, so the `USAGE` and `ALTER DEFAULT PRIVILEGES` grants belong in a migration run as the owner, or in the migration step.

---

## 8. Optional: Configure the Flyway Maven Plugin

Declaring the plugin once in the parent POM (`pluginManagement`, version `${flyway.version}`) and per module (with its schema and `classpath:db/migration` location) shortens the manual command to:

```bash
mvn compile flyway:migrate -pl cdn -Dflyway.url=... -Dflyway.user=... -Dflyway.password=...
```

Keep the credentials out of the POMs: pass them on the command line or through Flyway's own environment variables (`FLYWAY_URL`, `FLYWAY_USER`, `FLYWAY_PASSWORD`).

---

## 9. Documentation to Update

If this is implemented:

| Document | Sections |
|----------|----------|
| `Documentation.md` | §6.1 (runtime vs owner roles, if §7 is done), §6.2 (who migrates, the startup check, the manual command), §10 (new property, migration credentials), §11 (compose migration step, first-run instructions), §12 (tests still migrate) |
| `Architecture.md` | §5.1 (roles, if §7 is done), §5.3 (migration flow), §16 ("Database migrations at deploy time" row) |
| This document | Change the status to implemented, or remove it and fold the result into `Documentation.md` §6.2 |

---

## 10. Recommendation

| Decision | Recommended | Why |
|----------|-------------|-----|
| Service startup | **Option B**, validate only | Never changes the schema, but refuses to run against a pending or tampered migration history |
| Tests | Keep migrating on startup | Tests stay self-contained and exercise the real migrations |
| docker-compose | **Option 1**, one-shot migration containers | `docker compose up` keeps working, and migration stays an explicit, separate step |
| Database roles (§7) | Do it together with, or soon after, this change | This is what turns "manual migrations" into a real security boundary |
| Maven plugin config (§8) | Optional | Convenience only |
