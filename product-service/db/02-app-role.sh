#!/bin/sh
# Cuenta de ejecucion: solo lee y escribe filas. El administrador (POSTGRES_USER) crea el esquema.
set -e
psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB" -v clave="$APP_PASSWORD" <<'SQL'
CREATE ROLE product_app LOGIN PASSWORD :'clave';
GRANT USAGE ON SCHEMA public TO product_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO product_app;
GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO product_app;
SQL
