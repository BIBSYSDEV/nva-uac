# The unit extract from Cristin

Three queries against Cristin's database give three CSV files, one per staging table
(`../../src/main/resources/staging/units.sql`). This note is the mapping from Cristin's schema
to the unit model that the plan asks for (section 9, step 1).

## Mapping

Everything comes from the table `FRIDA.STED`.

| nva-uac | Cristin | Note |
| --- | --- | --- |
| `identifier` | `INSTITUSJONSNR`, `AVDNR`, `UNDAVDNR`, `GRUPPENR` | Joined with dots. Kept as it is (D4). |
| `parent_identifier` | the four `..._ORG_UNDER` columns | Missing when the unit points at itself, which makes it a root. |
| `acronym` | `STEDAKRONYM` | Missing when the value is blank. |
| name in `nb` | `STEDNAVN_BOKMAL` | Required in the source. |
| name in `nn` | `STEDNAVN_NYNORSK` | No row when the name is missing. |
| name in `en` | `STEDNAVN_ENGELSK` | No row when the name is missing. |

| File | Query | Columns |
| --- | --- | --- |
| `unit.csv` | `unit.sql` | `identifier,parent_identifier,acronym` |
| `unit_name.csv` | `unit_name.sql` | `identifier,language,text` |
| `unit_part.csv` | `unit_part.sql` | `parent_identifier,child_identifier` |

## Choices

- **Every unit is extracted**, whatever its status flags and validity dates say. nva-uac becomes
  the source when Cristin closes, the identifiers are kept, and old affiliations point at closed
  units. A filter could also leave a unit without its parent.
- **A root gets no parent.** The parent is required in the source, so a root points at itself,
  and nva-uac refuses a unit that is its own parent.
- **Values are copied as they are.** Names and acronyms are not trimmed. Only a value that is
  blank is left out, by the test nva-uac applies. One exception: a line break inside a value is
  read as a line feed, also when the source holds a carriage return and a line feed.
- **The hierarchy is one relation in Cristin.** `unit_part.csv` is the parent of `unit.csv` read
  the other way. The reconciliation of the two directions can therefore not find a fault in the
  source, only in the extract and the transfer.
- **Left out:** contact fields, addresses, URLs, country, institution type, organisational
  level, status flags, validity dates and the successor (`..._ERSTATTES_AV`). The unit model has
  no place for them yet.

## Counts, 3 December 2026

The counts are from Cristin's test database, which every environment except prod takes its
extract from (NP-52597).

| File | Rows expected |
| --- | --- |
| `unit.csv` | 33 228, of which 29 119 are roots without a parent |
| `unit_name.csv` | 50 038: 33 228 in `nb`, 412 in `nn`, 16 398 in `en` |
| `unit_part.csv` | 4 109 |

Every unit is reached from a root, and the hierarchy is six levels deep. 323 units have an
acronym of spaces only. The counts were made with `TRIM`, which removes spaces only; values of
other blank characters alone would give a few rows less.

## Making the files

1. Run each query in IntelliJ's database tool and export the whole result (Export Data) in the
   format **CSV** to a file named after the query (`unit.csv` and so on), all in one directory.
   Git ignores CSV files under `migration/extract/`.
2. Tick **Add column header** in the export dialog. The format has no header row by default, and
   the staging refuses a file without one.
3. Leave the format CSV at its defaults: comma, an empty field for `NULL`, quotes when needed and
   no trimming. Checked on 4 December 2026 against IntelliJ IDEA 2026.3: what the format writes,
   `ExtractFile` reads back unchanged.
4. Compare the row counts with the table above. `wc -l` gives one more because of the header,
   and more still if a value holds a line break. A root looks like this: `185.90.0.0,,UIO`.
5. Copy the files to `nva-uac/extract/units/` in the pipeline's bucket, which deletes objects
   after 90 days, and start the rehearsal:

   ```
   aws s3 cp <directory>/ s3://<bucket>/nva-uac/extract/units/ --recursive --exclude "*" --include "*.csv"
   aws codebuild start-build --project-name <stack>-rehearsal
   ```

## Open questions

- **Spaces and control characters in the values.** It is not known whether names and acronyms
  have spaces first or last, or line breaks and tabs inside, nor whether the Cristin API tidies
  them today. This query gives counts only:

  ```sql
  SELECT SUM(CASE WHEN stedakronym <> TRIM(stedakronym) THEN 1 ELSE 0 END)           AS acronym,
         SUM(CASE WHEN stednavn_bokmal <> TRIM(stednavn_bokmal) THEN 1 ELSE 0 END)   AS bokmal,
         SUM(CASE WHEN stednavn_nynorsk <> TRIM(stednavn_nynorsk) THEN 1 ELSE 0 END) AS nynorsk,
         SUM(CASE WHEN stednavn_engelsk <> TRIM(stednavn_engelsk) THEN 1 ELSE 0 END) AS english,
         SUM(CASE
                 WHEN REGEXP_LIKE(stedakronym || stednavn_bokmal || stednavn_nynorsk
                                      || stednavn_engelsk, '[[:cntrl:]]')
                     THEN 1
                 ELSE 0 END)                                                         AS control
  FROM frida.sted;
  ```

- **Closed units and successors.** 551 units are marked as not in use, and 64 have expired but
  are still in use. Whether nva-uac shows them as the Cristin API does today, and whether the
  successor joins the model, is decided in Phase 1.
