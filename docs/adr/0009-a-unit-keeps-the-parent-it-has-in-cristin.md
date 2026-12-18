# ADR 0009: A unit keeps the parent it has in Cristin, active or not

Date: 2026-12-11

Status: Accepted

## Context

ADR 0004 made the hierarchy one relation, `partOf`, stored once on the child. It expected Cristin
to hold the two directions in two fields, the extract to stage both, and the first extract to
show how many units Cristin disagrees with itself about.

Cristin's database holds the parent in one field. The extract therefore takes both directions
from the same columns, and the comparison of the two can find a fault in the extract or the
transfer, not in the source.

The disagreement ADR 0004 describes is made by the Cristin API. It leaves units that are not
active out of a parent's parts, and gives their active children the nearest active unit above
as parent. `185.29.1.0` has `185.29.0.0`, which is not active, as parent in the database and
`185.90.0.0` in the API.

Counted in Cristin's production database on 11 December 2026: of 33 380 units, 706 are not
active, and 44 active units have a parent that is not active. The test database, which the
rehearsals use, has 40.

Two ways to treat those units were weighed:

- Give them the nearest active unit above as parent in the extract, as the Cristin API does. The
  answers would be the same as today, but nva-uac would hold a relation that is not the
  organisation's, and a unit that is not active would lose parts it has.
- Keep the parent the database has.

## Decision

A unit keeps the parent Cristin's database has, whether that parent is active or not. nva-uac
stores and serves that parent, and `hasPart` stays its inverse, so a unit that is not active
lists the parts it has.

An active unit under a parent that is not active is an error in the data. The reconciliation
lists such units at every rehearsal, once the extract carries the active state. Whether they are
corrected in Cristin before the migration or in nva-uac after it is not decided.

This record supersedes ADR 0004 where it says that the extract stages two directions from two
fields, and that the first extract shows how many units Cristin disagrees with itself about. The
decision of ADR 0004 stands: one relation, stored on the child, read the same from both ends.

## Consequences

- For those units and what lies under them, the chain to the top has one level more than the
  Cristin API gives today. nva-data-report-api reads the faculty and the department as the first
  and second level under the institution, so its columns shift for those units until the data
  is corrected.
- The staging table for the other direction and its comparison stay, as a check of the extract
  and the transfer.
- Units that are not active are in `hasPart`, with their active state. Whether
  nva-cristin-service leaves them out of its answer, as the Cristin API does, is decided when it
  is switched over (NP-52627). If it does, those units cannot be reached from above until the
  data is corrected.
- The reconciliation gains a list of active units under a parent that is not active. It needs the
  active state in the staging tables, which comes with `active` and `replacedBy` (NP-52610).
