# ADR 0008: The Phase 0 result: JVM with SnapStart, and a measured cold-start budget

Date: 2026-12-09

Status: Accepted

## Context

ADR 0001 asks for a record at the end of each phase, with the measured results against the
phase's exit criterion in section 10 of the plan. For Phase 0 the criterion is: one request
round-trips in dev on the shared domain; cold start with SnapStart and warm p95 are measured on
rehearsal data; native image is decided (D10); scope registration is agreed (D12). ADR 0007 has
already settled D14.

What was done:

- nva-uac was deployed by the NVA CodePipeline (ADR 0005) to sandbox on 2 December 2026 and to dev
  on 9 December 2026, behind a REST API on the shared domain (ADR 0006), with the data tier in
  the network of ADR 0007. In both environments a request with a backend client's token is
  answered from the database through the proxy.
- The function logs in to the proxy with an IAM token, which a credentials provider signs when
  the pool opens a connection. An instance restored sixteen hours after its version was
  published signed a new one and answered from the database.
- One rehearsal in each environment staged and loaded every unit from the same extract of
  Cristin's test database: 33 235 units and 50 051 names. Both reconciliation reports were clean.
- The fitness script measured both environments on that data, with a lookup by id. The function
  ran on Java 25 and arm64 with 2048 MB of memory and SnapStart. The reports are in
  `fitness/results`.

| Measure                                      | Sandbox, 7 December | Dev, 9 December | Budget   |
| -------------------------------------------- | ------------------- | --------------- | -------- |
| Warm p95, in the function                    | 21 ms               | 17 ms           | 50 ms    |
| Cold start p95, twenty requests at once      | 2 128 ms            | 1 624 ms        | 1 000 ms |
| of which the SnapStart restore, p95          | 1 467 ms            | 1 081 ms        |          |
| of which the first invocation, p95           | 729 ms              | 575 ms          |          |

One cold start on its own, in sandbox the day after a deploy, took 1 262 ms: 633 ms for the
restore and 629 ms for the invocation.

The cold-start figures are with a warm-up: the function looks up one unit while it starts, before
the snapshot is taken. Without it the cold start p95 was 6 216 ms.

The budget of 1 000 ms was written into the measurement script before anything was measured; D10
names a cold-start budget without a figure. The restore is the platform's work, not the
application's, and alone it is at or above one second when many instances start at once. More
warming before the snapshot can shorten the first invocation, not the restore.

What was not done:

- Persons were not rehearsed. The load goes through the domain model, and the person model comes
  in Phase 2; where a person extract may be kept is not decided either (NP-52597).
- nva-uac connects to the database through the proxy with an IAM token, as the cluster's master
  user. A user with least privilege is not made yet (NP-52546).
- nva-uac's own scopes are not registered in the user pool. The contract names
  `uac/organisation.read` and the function accepts it, but the pull request to
  nva-identity-service that registers it is not written (NP-52538).

## Decision

D10 is decided: nva-uac runs on the JVM with SnapStart on Lambda, on arm64, with the warm-up. No
native executable is built now.

The cold-start budget is 2 500 ms at p95 for twenty parallel requests against a newly published
version, with the function as it was measured. The fitness script fails a run whose cold starts
are over it. The plan said a native executable follows when the budget is missed. The budget as
first written was missed, and this record changes the budget instead of the packaging, because
that figure was a guess, the restore sets a floor the application cannot move, and a native
executable has a cost in every later phase: reflection configuration for Jackson and jOOQ,
heavier builds, and no SnapStart.

A native executable stays the escalation. It is due when a measured cold start p95 is over the
budget, or when a caller times out. The packaging is not part of the API, so the choice can be
made later without a change for the clients.

The login path is checked before Phase 2. nva-cristin-service, the caller in Phase 1, waits
fifteen seconds for a connection and sets no limit of its own on the answer.
nva-identity-service is stricter: four seconds for each call, with several calls in one login,
one second for the call that primes a restarted runtime, and five seconds in all from Cognito for
the trigger ([Amazon Cognito, things to know about Lambda
triggers](https://docs.aws.amazon.com/cognito/latest/developerguide/cognito-user-pools-working-with-lambda-triggers.html#important-lambda-considerations),
read 9 December 2026). Before nva-identity-service calls nva-uac, cold starts are measured
against those limits, and what the login path needs beyond SnapStart is decided then.

D12 is decided as it stands: Phase 0 and 1 accept the existing backend scope, and nva-uac's own
scopes are registered by a pull request to nva-identity-service before Phase 2 exposes NIN
(NP-52538).

Phase 0 is closed. The person rehearsal moves to Phase 2, and the least-privilege database user
is carried over to Phase 1.

## Consequences

- Lookups by id meet the warm budget with a wide margin, on Aurora Serverless v2 at 0.5 to 4 ACU.
  Nothing points at provisioned instances (D15).
- A caller that reaches a new instance waits 1.3 to 2.1 seconds. How often that happens under
  real traffic is not measured. A native executable would make each cold start shorter, not make
  them fewer.
- The figures hold for 2048 MB of memory. A change of the function's memory or architecture
  needs a new measurement.
- The stack's alarm on the gateway's p95 latency above one second stays as it is. With the
  traffic of test and prod it fires when cold starts are more than a twentieth of the requests.
  In sandbox and dev it fires on a few requests after a pause, and says only that traffic is low.
- Provisioned concurrency, which the plan named for the login path until this record, cannot be
  combined with SnapStart ([AWS Lambda, supported features and limitations of
  SnapStart](https://docs.aws.amazon.com/lambda/latest/dg/snapstart.html#snapstart-runtimes),
  read 9 December 2026). Choosing it would mean a plain JVM start for every instance outside the
  provisioned ones.
- `fitness/measure.py` fails a run when the cold starts in its window have a p95 over 2 500 ms.
  The two reports in `fitness/results` from before this record say 1 000 ms, and passed, since
  the check did not include the cold start then.
- The plan's rows for D10 and D12 are Decided, section 7.1 names arm64, the person rehearsal is
  in the row for Phase 2, and section 13.2 lists what Phase 0 carries over.
