#!/bin/sh
set -eu

psql -v ON_ERROR_STOP=1 \
  --username "$POSTGRES_USER" \
  --dbname "$POSTGRES_DB" \
  --set=app_user="${POSTGRES_APP_USER:-vibewallet_app}" \
  --set=app_password="${POSTGRES_APP_PASSWORD:-vibewallet_app_local_dev}" <<'EOSQL'
SELECT set_config('vibewallet.runtime_database_user', :'app_user', false) AS configured_runtime_role
\gset

DO $validate_runtime_role$
DECLARE
    runtime_database_user text := current_setting('vibewallet.runtime_database_user');
BEGIN
    IF runtime_database_user IN (current_user, 'vibewallet_readonly') THEN
        RAISE EXCEPTION 'Runtime user must differ from the bootstrap user and read-only role';
    END IF;

    IF EXISTS (
        SELECT 1
          FROM pg_roles AS configured_role
          JOIN pg_roles AS elevated_role
            ON pg_has_role(configured_role.oid, elevated_role.oid, 'MEMBER')
         WHERE configured_role.rolname IN (runtime_database_user, 'vibewallet_app')
           AND (elevated_role.rolsuper OR elevated_role.rolcreatedb OR elevated_role.rolcreaterole
                OR elevated_role.rolreplication OR elevated_role.rolbypassrls)
    ) THEN
        RAISE EXCEPTION 'An application role has elevated PostgreSQL privileges';
    END IF;

    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = runtime_database_user AND NOT rolcanlogin) THEN
        RAISE EXCEPTION 'The configured runtime role must allow login';
    END IF;
END;
$validate_runtime_role$;

SELECT format(
    'CREATE ROLE %I WITH LOGIN PASSWORD %L INHERIT NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS',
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
