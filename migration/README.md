# migration

The rehearsed migration from Cristin (D2), in two halves.

1. **Extract**: Cristin's database into the `staging` schema of the target database, with
   standard SQL tools. The queries in `extract/units/`, run against Cristin's database, produce
   one CSV file per staging table, and `StageUnits` reads the files into the tables. The mapping
   from Cristin's schema is in `extract/units/README.md`.
2. **Load**: `staging` into the real tables. Every staged row is turned into a domain value
   first, so a load that completes has only inserted what the domain accepts, and a
   reconciliation report proves the counts and the hierarchy afterwards.

`src/main/resources/staging/units.sql` creates the staging tables: `unit` with each unit's own
claim of a parent, `unit_name`, and `unit_part` with each parent's listing of its parts, which
Cristin serves from a different field. `UnitLoader` loads units and their names in one
transaction into an empty target, parents before children by the `partOf` relation; nothing is
read from the identifiers (ADR 0003). `UnitReconciliation` compares the counts, finds what
cannot be loaded, and fails the rehearsal when the two directions disagree (ADR 0004). The tests
run against PostgreSQL in Docker.

The files are `unit.csv`, `unit_name.csv` and `unit_part.csv`: UTF-8, comma-separated, a header
row naming the table's columns in order, an empty field where a value is missing, and double
quotes around a field that needs them. `./gradlew :migration:stageUnits`, with the connection
variables below and `MIGRATION_EXTRACT` naming the directory that holds the files, replaces what
is staged with their rows, in one transaction. Give the directory by its absolute path: the task
runs in `migration/`.

`./gradlew :migration:loadUnits`, with `MIGRATION_URL`, `MIGRATION_USER` and
`MIGRATION_PASSWORD` set in the environment, runs one rehearsal step: print the reconciliation of
what is staged, load, reconcile again, print that report, and fail unless it is clean. The report
before the load is printed first, so a load that fails still leaves a record naming what stopped
it. `buildspec.rehearse.yml` runs both from CodeBuild inside the VPC, with the files fetched from
`nva-uac/extract/units/` in the pipeline's bucket, and keeps the report as an artefact, so every
rehearsal leaves a record.
