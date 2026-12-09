-- The database users nva-uac connects as instead of the master user. Run it as the master user,
-- or as the owner of the database outside AWS; it is safe to run again. Roles belong to the
-- cluster, so this is no Flyway migration, and the migrations never name these users.
-- uac_migrator owns the schemas and all in them; Flyway and the rehearsal run as it. uac_app
-- reads and writes rows in public and reaches no other schema, such as staging with the extract.

DO $$
BEGIN
  IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'uac_migrator') THEN
    CREATE ROLE uac_migrator LOGIN;
  END IF;
  IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'uac_app') THEN
    CREATE ROLE uac_app LOGIN;
  END IF;
  -- Only RDS and Aurora have the role, and on them the users log in with IAM tokens only
  IF EXISTS (SELECT FROM pg_roles WHERE rolname = 'rds_iam') THEN
    GRANT rds_iam TO uac_migrator, uac_app;
  END IF;
  -- Flyway creates the branch schemas, and the rehearsal creates staging
  EXECUTE format('GRANT CREATE ON DATABASE %I TO uac_migrator', current_database());
END
$$;

GRANT USAGE, CREATE ON SCHEMA public TO uac_migrator;
GRANT USAGE ON SCHEMA public TO uac_app;

-- The master user is no superuser on Aurora, so it hands objects over and sets default
-- privileges only as a member of uac_migrator
GRANT uac_migrator TO CURRENT_USER;

-- What was made before these users existed is handed over: the schemas first, since the new
-- owner of a table must be allowed to create in its schema. On a new database this finds nothing.
DO $$
DECLARE
  owned record;
BEGIN
  FOR owned IN
    SELECT nspname FROM pg_namespace
    WHERE pg_get_userbyid(nspowner) = CURRENT_USER
      AND nspname <> 'information_schema' AND nspname NOT LIKE 'pg\_%'
  LOOP
    EXECUTE format('ALTER SCHEMA %I OWNER TO uac_migrator', owned.nspname);
  END LOOP;
  -- The sequences of a table's columns follow the table
  FOR owned IN
    SELECT c.oid::regclass AS relation FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
    WHERE pg_get_userbyid(c.relowner) = CURRENT_USER AND c.relkind IN ('r', 'p', 'v')
      AND n.nspname <> 'information_schema' AND n.nspname NOT LIKE 'pg\_%'
  LOOP
    EXECUTE format('ALTER TABLE %s OWNER TO uac_migrator', owned.relation);
  END LOOP;
END
$$;

SET ROLE uac_migrator;

GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO uac_app;
GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO uac_app;

-- What Flyway makes later, in any schema; uac_app reaches only what is in public
ALTER DEFAULT PRIVILEGES GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO uac_app;
ALTER DEFAULT PRIVILEGES GRANT USAGE, SELECT ON SEQUENCES TO uac_app;

RESET ROLE;
