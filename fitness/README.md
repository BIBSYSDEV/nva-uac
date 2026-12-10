# fitness

The fitness tests of PLAN.md section 8, run against a deployed stack: warm latency as the function
reports it for the requests of the run and as the client sees it over one connection, the
gateway's latency and integration latency, and cold starts read from the reports in the
function's logs. The script needs only Python 3 and the AWS CLI with credentials for the account.

```
export UAC_TOKEN="$(...)"
python3 -I fitness/measure.py \
  --base-url https://api.dev.nva.aws.unit.no/uac \
  --function nva-uac-dev-ApiFunction
```

- **Token.** Read from `UAC_TOKEN`, so it stays out of the process list and shell history;
  `--token` remains as a fallback. The token is one the function accepts: issued by the NVA
  Cognito user pool for the backend client, with the read scope. Fetching it inside
  the script waits on the backend client's credentials being available to the runner, so for
  Phase 0 it is obtained by hand.
- **Function.** The full name, or a prefix that matches exactly one function in the account;
  the script lists the functions and refuses an ambiguous prefix.
- **Log group.** Not an argument: the script reads it from the function's logging
  configuration, which the stack sets explicitly, and falls back to the Lambda default.
- **API name.** Not needed either: the REST API is named after its stack, and the script reads
  the stack's name from the function's `aws:cloudformation:stack-name` tag. `--api-name`
  overrides it.

It writes `results/<date>.md`, resolved relative to the script, with each measure against its
budget, and exits non-zero when the gate fails: the warm p95 over budget, the cold starts of the
window over theirs, fewer than 95 % of the run's requests in the function's logs, any response
status outside 200 and 404, or any connection error or timeout. The warm budget is held against
the durations the function reported for the run's own requests, read from its logs `--settle`
seconds after the last one, so the network between the script and the API does not count. The
requests are picked by the time they were logged, so those of other callers during the run are
counted too. Results are committed, so the numbers that settle D10 in the Phase 0 record are in
the repository.

The gateway's integration latency runs from the gateway passing a request on until the response
is back, a restore included; its latency adds the gateway's own time. Each is measured over one
CloudWatch period spanning the whole window, so both cover the same hours the header states, and
all traffic in them, not only the warm requests of this run. CloudWatch gets these metrics minutes
late, so a run does not see its own requests there; run it again later for those rows. A measure
with nothing to show says "no data".

Until the first rehearsal migration has loaded data, the default path answers 404; that still
exercises token validation, routing and the database round trip, so the figures are meaningful,
if slightly optimistic. Re-run against real identifiers once data is there.

A cold start with SnapStart is the restore plus the invocation it was for, which carries what
the function sets up on its first request. The function logs in JSON, so both are in that
invocation's `platform.report` event, as `restoreDurationMs` and `durationMs`; the report gives
their sum against the cold start budget, and each on its own. The budget is 2 500 ms at p95 for
twenty parallel requests against a newly published version (ADR 0008). To measure it, deploy so a
new version is published, since the API invokes the alias `live`, send twenty requests at once,
then run the script with `--hours 1`, so that the window holds those cold starts and no older
ones. An `initDurationMs` is a cold start without SnapStart, which the alias never has.

The unit tests of the gate, the error counting, the function resolution, the log parsing and
the report run with the standard library:

```
python3 -I -m unittest discover -s fitness
```
