#!/bin/bash
# Monitoring role for the Prometheus Postgres exporter (postgres-exporter in docker-compose.yml).
#
# Run by the postgres image only when its data directory is empty, after 01-service-databases.sh.
# pg_monitor is the built-in read-only monitoring role: it can read every pg_stat_* view and the
# database sizes, but no table data. The role connects to the administrative "postgres" database
# only, which 01-service-databases.sh closed to PUBLIC.
#
# For an existing volume, run the same statements once by hand (see docs/Documentation.md §10).
set -euo pipefail

echo "Creating monitoring role '${MONITORING_DB_USER:?}'"
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres \
  -v role="$MONITORING_DB_USER" -v password="${MONITORING_DB_PASSWORD:?}" <<'EOSQL'
CREATE ROLE :"role" WITH LOGIN PASSWORD :'password';
GRANT pg_monitor TO :"role";
GRANT CONNECT ON DATABASE postgres TO :"role";
EOSQL
