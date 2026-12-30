#!/usr/bin/env bash
# Usage: ADMIN_URL=postgres://postgres@localhost:5432/postgres neon/tests/run.sh
set -euo pipefail
cd "$(dirname "$0")/.."
psql -q "$ADMIN_URL" -v ON_ERROR_STOP=1 -c "drop database if exists scamshield_neon" -c "create database scamshield_neon" -c "do \$\$ declare r text; begin foreach r in array array['scamshield_api','scamshield_daily','scamshield_web'] loop execute 'drop role if exists ' || r; end loop; if not exists (select 1 from pg_roles where rolname = 'stranger') then create role stranger; end if; end \$\$"
export DATABASE_URL="${ADMIN_URL%/*}/scamshield_neon"
for f in migrations/*.sql; do psql -q "$DATABASE_URL" -v ON_ERROR_STOP=1 -f "$f"; done
psql -q "$DATABASE_URL" -f tests/app_sign_in.sql > /dev/null && echo "app sign-in: all checks passed"
node build.mjs tests
node --test --test-force-exit ../out/neon/tests/parity.mjs ../out/neon/tests/mmbert.mjs ../out/neon/tests/api.mjs
