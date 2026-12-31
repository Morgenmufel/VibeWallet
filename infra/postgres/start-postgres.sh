#!/bin/sh
set -eu

runtime_database_user=${POSTGRES_APP_USER:-vibewallet_app}

case "$POSTGRES_USER" in
    "$runtime_database_user"|vibewallet_app|vibewallet_readonly)
        echo "PostgreSQL bootstrap user must differ from the runtime user and reserved application roles." >&2
        exit 1
        ;;
esac

if [ "$runtime_database_user" = vibewallet_readonly ]; then
    echo "PostgreSQL runtime user cannot be the reserved read-only role." >&2
    exit 1
fi

exec docker-entrypoint.sh "$@"
