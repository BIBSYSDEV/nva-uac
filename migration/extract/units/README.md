# The unit extract from Cristin

Four queries against Cristin's database give four CSV files, one per staging table
(`../../src/main/resources/staging/units.sql`). This note is the mapping from Cristin's schema
to the unit model that the plan asks for (section 9, step 1).

## Mapping

Everything comes from the table `FRIDA.STED`, except the country of a unit that has none,
which comes from `FRIDA.INSTITUSJON`, and where a unit went, which is Cristin's change log,
`FRIDA.STED_ENDRINGSLOGG`.

| nva-uac | Cristin | Note |
| --- | --- | --- |
| `identifier` | `INSTITUSJONSNR`, `AVDNR`, `UNDAVDNR`, `GRUPPENR` | Joined with dots. Kept as it is (D4). |
| `parent_identifier` | the four `..._ORG_UNDER` columns | Missing when the unit points at itself, which makes it a root. |
| `acronym` | `STEDAKRONYM` | Missing when the value is blank. |
| `country` | `LANDKODE`, else the institution's `LANDKODE` | Two letters. Required by the load. |
| `active` | `STATUS_SKAL_LISTES` | `true` for `J`, `false` for `N`, missing otherwise. Required by the load. |
| name in `nb` | `STEDNAVN_BOKMAL` | Required in the source. |
| name in `nn` | `STEDNAVN_NYNORSK` | No row when the name is missing. |
| name in `en` | `STEDNAVN_ENGELSK` | No row when the name is missing. |
| replacement `identifier` | the four `..._FRA` columns of the log | Joined with dots. Need not be a unit. |
| replacement `replaced_by` | the four `..._TIL` columns of the log | Joined with dots. Need not be a unit. |
| replacement `replaced_at` | `DATO_ENDRING_GJFORT` | Date and time of day, Cristin's local time without a zone. |

| File | Query | Columns |
| --- | --- | --- |
| `unit.csv` | `unit.sql` | `identifier,parent_identifier,acronym,country,active` |
| `unit_name.csv` | `unit_name.sql` | `identifier,language,text` |
| `unit_part.csv` | `unit_part.sql` | `parent_identifier,child_identifier` |
| `unit_replacement.csv` | `unit_replacement.sql` | `identifier,replaced_by,replaced_at` |

## Choices

- **Every unit is extracted**, whatever its status flags and validity dates say. nva-uac becomes
  the source when Cristin closes, the identifiers are kept, and old affiliations point at closed
  units. A filter could also leave a unit without its parent.
- **A root gets no parent.** The parent is required in the source, so a root points at itself,
  and nva-uac refuses a unit that is its own parent.
- **Values are copied as they are.** Names and acronyms are not trimmed. Only a value that is
  blank is left out, by the test nva-uac applies. One exception: a line break inside a value is
  read as a line feed, also when the source holds a carriage return and a line feed.
- **A unit without a country gets its institution's.** On 11 December 2026 three units in
  production had no code of their own: `11720217.0.0.0`, `48420143.0.0.0` and `48420144.0.0.0`,
  whose institutions have `FR`, `CN` and `CN`. The test database had none. The Cristin API leaves
  `country` out for these three today; nva-uac gives every unit a country, and the load refuses a
  unit without one (decided 14 December 2026).
- **A unit is active when Cristin lists it.** The end date and the other two status flags are
  not used, as in the Cristin API today. On 11 December 2026 production had 706 units that were
  not listed and the test database 562, and no unit had a status other than `J` or `N`.
- **The hierarchy is one relation in Cristin.** `unit_part.csv` is the parent of `unit.csv` read
  the other way. The reconciliation of the two directions can therefore not find a fault in the
  source, only in the extract and the transfer.
- **Left out:** contact fields, addresses, URLs, institution type, organisational
  level, the other two status flags, validity dates and the successor on the unit
  (`..._ERSTATTES_AV`), which only 4 units have; the change log holds the successors. The unit
  model has no place for the rest yet.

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
other blank characters alone would give a few rows less. The test database changes: the extract
of 7 December 2026 held 33 235 units and 50 051 names.

The change log held 3 652 rows in the test database on 17 December 2026 and 3 715 in production
on 11 December. Every row in the test database has a time of day, none points at its own unit,
no pair is there twice, and no number is missing. Every row is extracted, also the rows from
units that are still listed: a chain from another unit can pass through them, though a listed
unit is answered without a successor.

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
   and more still if a value holds a line break. A root looks like this:
   `185.90.0.0,,UIO,NO,true`. The staging refuses a `unit.csv` made before the extract carried
   the country and the active state.
5. Copy the files to `nva-uac/extract/units/` in the pipeline's bucket, which deletes objects
   after 90 days, and start the rehearsal:

   ```
   aws s3 cp <directory>/ s3://<bucket>/nva-uac/extract/units/ --recursive --exclude "*" --include "*.csv"
   aws codebuild start-build --project-name <stack>-rehearsal
   ```

## Open questions

- **Whether to tidy the values.** In the extract of 7 December 2026, 218 names and 12 acronyms
  have blank characters first or last, some of them no-break spaces; one name ends in a tab, one
  name and one acronym end in a line break, and 115 names hold two spaces in a row. The Cristin
  API returns them like that today, and nva-cristin-service passes them on, so copying them as
  they are changes nothing for NVA. Tidying them is a choice about data quality, still to be
  made.

- **The hierarchy the Cristin API serves.** ADR 0004 expects the extract to stage Cristin's two
  directions from two fields and the rehearsal to count where they disagree. The database has one
  field, so that count is zero by construction and says nothing about the source. The
  disagreement comes from the Cristin API, as seen for the University of Oslo on 8 December
  2026: it leaves units that are not active out of a parent's parts, and gives their active
  children the nearest active unit above as parent. `185.29.1.0` has `185.29.0.0` as parent in
  the database and `185.90.0.0` in the API. How many units this touches is not counted. Whether
  nva-uac serves the relation as it is stored or as the API shows it is decided with `active`,
  in a record that supersedes ADR 0004 where it speaks of the extract.

- **Closed units and successors.** 551 units are marked as not in use, and 64 have expired but
  are still in use. Neither is what active means: a unit is active when it is listed, as above.
  Still open is a unit with more than one target in the change log: like the Cristin API, nva-uac
  gives it no successor, and a rule for splits is left for later.
