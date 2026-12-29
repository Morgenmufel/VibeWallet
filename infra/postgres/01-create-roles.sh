#!/bin/sh
set -eu

psql -v ON_ERROR_STOP=1 \
  --username "$POSTGRES_USER" \
  --dbname "$POSTGRES_DB" \
  --set=app_user="${POSTGRES_APP_USER:-vibewallet_app}" \
  --set=app_password="${POSTGRES_APP_PASSWORD:-vibewallet_app_local_dev}" <<'EOSQL'
SELECT format(
    'CREATE ROLE %I WITH LOGIN PASSWORD %L NOSUPERUSER NOCREATEDB NOCREATEROLE',
    :'app_user',
    :'app_password'
)
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = :'app_user')
\gexec

SELECT 'CREATE ROLE vibewallet_app NOLOGIN'
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'vibewallet_app')
\gexec

SELECT format('GRANT vibewallet_app TO %I', :'app_user')
WHERE :'app_user' <> 'vibewallet_app'
\gexec
EOSQL
