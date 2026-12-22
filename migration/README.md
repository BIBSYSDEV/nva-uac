# migration

The rehearsed migration from Cristin (D2), in two halves.

1. **Extract**: Cristin's database into the `staging` schema of the target database, with
   standard SQL tools. The queries in `extract/units/`, run against Cristin's database, produce
   one CSV file per staging table, and `StageUnits` reads the files into the tables. The mapping
   from Cristin's schema is in `extract/units/README.md`.
2. **Load**: `staging` into the real tables. Every staged row is turned into a domain value
   first, so a load that completes has only inserted what the domain accepts, and a
   reconciliation report proves the counts and the hierarchy afterwards.

## One rehearsal, from Cristin to the real tables

1. **Extract, by hand.** The four queries in `extract/units/` are run against Cristin's
   database and exported to `unit.csv`, `unit_name.csv`, `unit_part.csv` and
   `unit_replacement.csv`.
2. **Upload.** The files are copied to `nva-uac/extract/units/` in the pipeline's bucket.
   Cristin's database is reached from a developer's machine and the target database only from
   inside the VPC; the bucket is where the two meet.
3. **Stage.** The rehearsal project fetches the files. `ExtractFile` checks each one, and
   `StageUnits` replaces what the staging tables held, all four files or nothing.
4. **Load.** `LoadUnits` reconciles what is staged, loads it into the real tables through the
   domain, and reconciles again.
5. **Report.** Both steps write to `rehearsal-units.md`, kept as the build's artefact. The
   rehearsal fails unless the report is clean.

The staging tables hold the extract untouched, so what was sent can be compared with what was
loaded. A rehearsal replaces what the real tables hold, so it can run again in the same
environment. It makes them equal to what is staged, so a shorter extract removes units; the report
says how many. Start it after a deploy has finished: the load is one transaction, so a migration
that alters `unit` meanwhile waits for it, and the function's reads queue behind the migration.

## The parts

`src/main/resources/staging/units.sql` creates the staging tables: `unit` with each unit's own
claim of a parent, `unit_name`, `unit_part` with each parent's listing of its parts, and
`unit_replacement` with the change log of units. `UnitLoader` replaces the units, their names and
the change log in one transaction, parents before children by the `partOf` relation; nothing is
read from the identifiers (ADR 0003). It deletes rather than truncates, so the function reads the
old units until the commit.
`UnitReconciliation` compares the counts, finds what cannot be loaded, and fails the rehearsal
when the two directions disagree (ADR 0004). Cristin's database holds the hierarchy once, so both
directions are extracted from the same columns, and the comparison guards the extract and the
transfer, not the source (`extract/units/README.md`). The tests run against PostgreSQL in Docker.

The files are `unit.csv`, `unit_name.csv`, `unit_part.csv` and `unit_replacement.csv`: UTF-8,
comma-separated, a header row naming the table's columns in order, an empty field where a value is
missing, and double quotes around a field that needs them. `./gradlew :migration:stageUnits`, with
the connection variables below and `MIGRATION_EXTRACT` naming the directory that holds the files,
replaces what is staged with their rows, in one transaction. Give the directory by its absolute
path: the task runs in `migration/`.

`./gradlew :migration:loadUnits`, with `MIGRATION_URL`, `MIGRATION_USER` and
`MIGRATION_PASSWORD` set in the environment, runs one rehearsal step: print the reconciliation of
what is staged, load, reconcile again, print that report, and fail unless it is clean. The report
before the load is printed first, so a load that fails still leaves a record naming what stopped
it. `buildspec.rehearse.yml` runs both from CodeBuild inside the VPC, with the files fetched from
`nva-uac/extract/units/` in the pipeline's bucket, and keeps the report as an artefact, so every
rehearsal leaves a record.
