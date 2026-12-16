#!/bin/bash
# Database per service: creates one database and one owner role per service.
#
# Run by the postgres image only when its data directory is empty (first start of a new volume).
# Creates no tables: each service creates its schema and tables in its own database with Flyway
# on startup. Credentials come from the environment (see .env).
#
# Isolation: every database is owned by its service's role, and the default PUBLIC connect right is
# revoked, so a service's role can connect to its own database only. Postgres cannot query across
# databases, so no service can read or write another service's tables.
set -euo pipefail

create_service_database() {
  local database="$1" role="$2" password="$3"

  echo "Creating database '${database}' owned by role '${role}'"
  psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres \
    -v database="$database" -v role="$role" -v password="$password" <<'EOSQL'
CREATE ROLE :"role" WITH LOGIN PASSWORD :'password';
CREATE DATABASE :"database" OWNER :"role";
REVOKE ALL ON DATABASE :"database" FROM PUBLIC;
EOSQL
}

create_service_database "${CDN_DB_NAME:?}" "${CDN_DB_USER:?}" "${CDN_DB_PASSWORD:?}"
create_service_database "${USER_MANAGEMENT_DB_NAME:?}" "${USER_MANAGEMENT_DB_USER:?}" "${USER_MANAGEMENT_DB_PASSWORD:?}"
create_service_database "${POSTS_DB_NAME:?}" "${POSTS_DB_USER:?}" "${POSTS_DB_PASSWORD:?}"

# Service roles have no business in the administrative database either.
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres \
  -c "REVOKE CONNECT ON DATABASE postgres FROM PUBLIC;"
