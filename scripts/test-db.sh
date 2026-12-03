#!/bin/sh
# Tests mit Wegwerf-PostgreSQL (nur 127.0.0.1, wird danach gelöscht). Braucht initdb/pg_ctl.
set -e
cd "$(dirname "$0")/.."
T=$(mktemp -d); PORT=54329
trap 'pg_ctl -D "$T/db" -m immediate stop >/dev/null 2>&1; rm -rf "$T"' EXIT
initdb -D "$T/db" -U postgres -A trust >/dev/null
pg_ctl -D "$T/db" -o "-p $PORT -k $T -h 127.0.0.1" -l "$T/log" -w start >/dev/null
q() { psql -q -v ON_ERROR_STOP=1 -h 127.0.0.1 -p $PORT -U postgres "$@"; }
q -c "create database deathroute"
q -d deathroute -c "create table eintraege (id text primary key, art text not null, daten jsonb not null, geaendert double precision not null, geloescht boolean not null default false);
  insert into eintraege values ('ziel-1','ziel','{\"name\":\"daheim\"}',1,false), ('tankung-beide','tankung','{\"ort\":\"neu vom Desktop\"}',9,false)"
q -d deathroute -f server/handy-zugang.sql
q -d deathroute -f server/haushalt.sql
VDT_TESTPORT=$PORT GRADLE_USER_HOME="${GRADLE_USER_HOME:-$HOME/Dev/.gradle}" ./gradlew --no-daemon --max-workers=2 -q testDebugUnitTest --rerun-tasks
