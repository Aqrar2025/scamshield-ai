#!/usr/bin/env bash
# Usage: ADMIN_URL=postgres://postgres@localhost:5432/postgres supabase/tests/run.sh
set -euo pipefail
cd "$(dirname "$0")/.."
psql -q "$ADMIN_URL" -v ON_ERROR_STOP=1 -c "drop database if exists scamshield_sb" -c "create database scamshield_sb" -c "do \$\$ declare r text; begin foreach r in array array['scamshield_api','scamshield_daily'] loop execute 'drop role if exists ' || r; end loop; foreach r in array array['anon','authenticated','service_role'] loop if not exists (select 1 from pg_roles where rolname = r) then execute 'create role ' || r; end if; end loop; end \$\$"
export SUPABASE_DB_URL="${ADMIN_URL%/*}/scamshield_sb"
for f in migrations/*.sql; do psql -q "$SUPABASE_DB_URL" -v ON_ERROR_STOP=1 -f "$f"; done
deno test --unstable-raw-imports -A tests/parity.test.ts tests/api.test.ts
