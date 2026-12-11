-- Initialisation script executed by the Postgres container on first start.
-- The database, user and password are created from POSTGRES_* env vars in
-- docker-compose.yml; this script is a safe no-op that documents the schema owner.

DO $$
BEGIN
  IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'dependencyx') THEN
    CREATE ROLE dependencyx LOGIN PASSWORD 'dependencyx';
  END IF;
END
$$;

GRANT ALL PRIVILEGES ON DATABASE dependencyx TO dependencyx;
