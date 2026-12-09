#!/usr/bin/env python3
"""Measures nva-uac against the fitness budgets in PLAN.md section 8 and writes a report.

Needs the AWS CLI with credentials for the account, and a bearer token for the API in the
UAC_TOKEN environment variable. Run with python3 -I so nothing is imported from the working
directory.
"""
from __future__ import annotations

import argparse
import datetime
import http.client
import json
import math
import os
import statistics
import subprocess
import sys
import time
import urllib.parse
from pathlib import Path
from typing import Union

WARM_P95_BUDGET_MS = 50
COLD_START_P95_BUDGET_MS = 2500
EXPECTED_STATUSES = frozenset({200, 404})
CONNECTION_ERROR_STATUS = "error"
TOKEN_VARIABLE = "UAC_TOKEN"
REQUEST_TIMEOUT_SECONDS = 30
SECONDS_PER_HOUR = 3600
MILLISECONDS_PER_SECOND = 1000
REPORT_FILTER = '{ $.type = "platform.report" }'
DURATION = "durationMs"
RESTORE_DURATION = "restoreDurationMs"
INIT_DURATION = "initDurationMs"
LOGGED_AT = "loggedAt"
RUN_MARGIN_MS = 2000
REQUIRED_SHARE_IN_LOGS = 0.95
STACK_NAME_TAG = "aws:cloudformation:stack-name"
NO_DATA = "no data"
DEFAULT_RESULTS_DIRECTORY = Path(__file__).resolve().parent / "results"
EXIT_PASSED = 0
EXIT_FAILED = 1

Summary = dict[str, Union[float, None]]
Statuses = dict[Union[int, str], int]


def aws(*arguments: str) -> dict:
    command = ["aws", *arguments, "--output", "json"]
    completed = subprocess.run(command, check=True, capture_output=True, text=True)
    return json.loads(completed.stdout) if completed.stdout.strip() else {}


def percentile(samples: list[float], fraction: float) -> float | None:
    if not samples:
        return None
    ordered = sorted(samples)
    index = min(len(ordered) - 1, round(fraction * (len(ordered) - 1)))
    return ordered[index]


def summarise(samples: list[float]) -> Summary:
    if not samples:
        return {"count": 0}
    return {
        "count": len(samples),
        "p50": percentile(samples, 0.50),
        "p95": percentile(samples, 0.95),
        "p99": percentile(samples, 0.99),
        "max": max(samples),
        "mean": statistics.fmean(samples),
    }


def resolve_function(name_or_prefix: str) -> dict:
    """Returns the configuration of the one function whose name is, or starts with, the argument."""
    functions = aws("lambda", "list-functions").get("Functions", [])
    matches = [function for function in functions if function["FunctionName"].startswith(name_or_prefix)]
    exact = [function for function in matches if function["FunctionName"] == name_or_prefix]
    if exact:
        return exact[0]
    if len(matches) != 1:
        names = ", ".join(sorted(function["FunctionName"] for function in matches)) or "none"
        raise SystemExit(f"{name_or_prefix} must name exactly one function, matches: {names}")
    return matches[0]


def log_group_of(function: dict) -> str:
    """The log group the function writes to: its logging configuration, or the Lambda default."""
    configured = function.get("LoggingConfig", {}).get("LogGroup")
    return configured or f"/aws/lambda/{function['FunctionName']}"


def api_name_of(function: dict) -> str:
    """The REST API's name, which is the name of the stack that owns the function."""
    try:
        tags = aws("lambda", "list-tags", "--resource", function["FunctionArn"]).get("Tags", {})
    except subprocess.CalledProcessError as error:
        raise SystemExit(f"Could not read the tags of {function['FunctionName']}; pass --api-name. {error.stderr}")
    name = tags.get(STACK_NAME_TAG)
    if not name:
        raise SystemExit(f"{function['FunctionName']} has no {STACK_NAME_TAG} tag; pass --api-name")
    return name


def reports_from_logs(log_group: str, hours: int) -> list[dict]:
    """The metrics of every invocation the function reported in the window."""
    # The function logs in JSON, so Lambda writes each report as a platform.report event
    start = int((time.time() - hours * SECONDS_PER_HOUR) * MILLISECONDS_PER_SECOND)
    events = aws(
        "logs", "filter-log-events", "--log-group-name", log_group,
        "--start-time", str(start), "--filter-pattern", REPORT_FILTER,
    ).get("events", [])
    return [
        {**json.loads(event["message"]).get("record", {}).get("metrics", {}), LOGGED_AT: event["timestamp"]}
        for event in events
    ]


def cold_starts(reports: list[dict]) -> dict[str, Summary]:
    """Summaries of the restores and of the invocations they were restored for."""
    # A cold start with SnapStart is the restore plus the invocation that follows it; both are in
    # the report of that invocation. An init is a cold start without SnapStart.
    restored = [report for report in reports if RESTORE_DURATION in report]
    return {
        "cold start": summarise([report[RESTORE_DURATION] + report[DURATION] for report in restored]),
        "restore": summarise([report[RESTORE_DURATION] for report in restored]),
        "first invocation": summarise([report[DURATION] for report in restored]),
        "init": summarise([report[INIT_DURATION] for report in reports if INIT_DURATION in report]),
    }


def warm_invocations(reports: list[dict], started: float, ended: float) -> list[float]:
    """The durations the function reported between two times, for invocations that needed no start."""
    # A report is logged when its invocation ends, so the requests of a run are logged during it
    return [
        report[DURATION] for report in reports
        if started <= report[LOGGED_AT] <= ended and RESTORE_DURATION not in report and INIT_DURATION not in report
    ]


def warm_latencies(base_url: str, path: str, token: str, requests: int) -> tuple[list[float], Statuses]:
    """Client-side latencies of the responses that arrived over one connection, and a count per status."""
    # One connection for the whole run, so only the first request pays for the TLS handshake.
    # Connection failures and timeouts count under "error" and contribute no latency.
    target = urllib.parse.urlsplit(base_url + path)
    secure = target.scheme == "https"
    connection = (http.client.HTTPSConnection if secure else http.client.HTTPConnection)(
        target.netloc, timeout=REQUEST_TIMEOUT_SECONDS)
    latencies: list[float] = []
    statuses: Statuses = {}
    for _ in range(requests):
        started = time.perf_counter()
        try:
            connection.request("GET", target.path, headers={"Authorization": f"Bearer {token}"})
            response = connection.getresponse()
            response.read()
            status: int | str = response.status
            latencies.append((time.perf_counter() - started) * MILLISECONDS_PER_SECOND)
        except (http.client.HTTPException, OSError):
            status = CONNECTION_ERROR_STATUS
            connection.close()
        statuses[status] = statuses.get(status, 0) + 1
    connection.close()
    return latencies, statuses


def gateway_latency(metric: str, api_name: str, stage: str, hours: int) -> dict[str, float]:
    """The percentiles of one of the gateway's latency metrics, over one period covering the window."""
    # IntegrationLatency runs from the gateway passing the request on until the response is back,
    # a restore included; Latency adds the gateway's own time. Both ends are whole minutes, so the
    # window is exactly one period.
    end = datetime.datetime.now(datetime.timezone.utc).replace(second=0, microsecond=0)
    start = end - datetime.timedelta(hours=hours)
    result = aws(
        "cloudwatch", "get-metric-statistics", "--namespace", "AWS/ApiGateway",
        "--metric-name", metric,
        "--dimensions", f"Name=ApiName,Value={api_name}", f"Name=Stage,Value={stage}",
        "--start-time", start.isoformat(), "--end-time", end.isoformat(),
        "--period", str(hours * SECONDS_PER_HOUR), "--extended-statistics", "p50", "p95", "p99",
    )
    points = result.get("Datapoints", [])
    if not points:
        return {}
    return points[0].get("ExtendedStatistics", {})


def milliseconds(*values: float | None) -> str:
    """The values as whole milliseconds, or that there is no data if any of them is missing."""
    if any(value is None for value in values):
        return NO_DATA
    return " / ".join(f"{value:.0f}" for value in values) + " ms"


def percentiles(values: dict) -> str:
    return milliseconds(values.get("p50"), values.get("p95"), values.get("p99"))


def verdict(value: float | None, budget: int) -> str:
    if value is None:
        return NO_DATA
    return f"{value:.0f} ms, budget {budget} ms, {'within' if value <= budget else 'OVER'}"


def unexpected_statuses(statuses: Statuses) -> Statuses:
    return {status: count for status, count in statuses.items() if status not in EXPECTED_STATUSES}


def passes(warm: Summary, statuses: Statuses, requests: int, cold_start: Summary) -> bool:
    """The gate: the run is in the logs, every status was expected, and warm and cold start p95 are within budget."""
    # Logs arrive late and the two clocks can differ, so a few reports must not stand in for the run.
    # A window without cold starts says nothing about them, so it does not fail on them.
    required = max(1, math.ceil(REQUIRED_SHARE_IN_LOGS * requests))
    if warm.get("count", 0) < required or unexpected_statuses(statuses):
        return False
    if cold_start.get("count", 0) and cold_start["p95"] > COLD_START_P95_BUDGET_MS:
        return False
    return warm["p95"] <= WARM_P95_BUDGET_MS


def write_report(
    path: Path,
    arguments: argparse.Namespace,
    function_name: str,
    cold: dict[str, Summary],
    warm: Summary,
    client: Summary,
    statuses: Statuses,
    gateway: dict[str, dict[str, float]],
) -> None:
    now = datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%d %H:%M UTC")
    lines = [
        f"# Fitness measurement, {now}",
        "",
        f"Function `{function_name}`, API `{arguments.base_url}{arguments.path}`, "
        f"{arguments.requests} warm requests, logs and gateway metrics over the last {arguments.hours} h.",
        "",
        "| Measure | Result |",
        "|---|---|",
        f"| Warm p95, in the function | {verdict(warm.get('p95'), WARM_P95_BUDGET_MS)}"
        f" ({warm.get('count', 0)} of {arguments.requests} requests in the logs) |",
        f"| Warm p50 / p99 / max, in the function | {milliseconds(warm.get('p50'), warm.get('p99'), warm.get('max'))} |",
        f"| Warm p50 / p95 / p99, client-side over one connection | {percentiles(client)} |",
        f"| Gateway latency p50 / p95 / p99 | {percentiles(gateway['Latency'])} |",
        f"| Gateway integration latency p50 / p95 / p99 | {percentiles(gateway['IntegrationLatency'])} |",
        f"| Cold start p95, restore plus first invocation | "
        f"{verdict(cold['cold start'].get('p95'), COLD_START_P95_BUDGET_MS)} ({cold['restore'].get('count', 0)} restores) |",
        f"| SnapStart restore p95 | {milliseconds(cold['restore'].get('p95'))} |",
        f"| First invocation after a restore, p95 | {milliseconds(cold['first invocation'].get('p95'))} |",
        f"| Cold init p95, without SnapStart | {milliseconds(cold['init'].get('p95'))} ({cold['init'].get('count', 0)} inits) |",
        f"| Response statuses | {json.dumps(statuses)} |",
        f"| Gate | {'passed' if passes(warm, statuses, arguments.requests, cold['cold start']) else 'FAILED'} |",
        "",
        "Budgets: PLAN.md section 8 (warm p95 under 50 ms for lookups by id) and ADR 0008 for cold"
        " start. The warm budget is held against what the function reported for"
        " the requests of this run, so the network between the script and the API does not count;"
        " the client-side row shows it. The gate fails on any status outside"
        f" {sorted(EXPECTED_STATUSES)}, on connection errors, and when the logs hold fewer than"
        f" {REQUIRED_SHARE_IN_LOGS:.0%} of the run's requests; a longer --settle gives them time to"
        " arrive. It also fails when the cold starts in the window have a p95 over their budget,"
        " which is set for twenty parallel requests against a newly published version. Requests"
        " from other callers during the run are counted too. The gateway rows"
        " cover all traffic in the window, cold starts included, and CloudWatch gets them minutes"
        " late, so they can miss the requests of this run.",
    ]
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text("\n".join(lines) + "\n", encoding="utf-8")


def token_from(arguments: argparse.Namespace) -> str:
    token = os.environ.get(TOKEN_VARIABLE) or arguments.token
    if not token:
        raise SystemExit(f"A bearer token is required: set {TOKEN_VARIABLE} or pass --token")
    return token


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base-url", required=True, help="e.g. https://api.dev.nva.aws.unit.no/uac")
    parser.add_argument("--path", default="/organisations/185.0.0.0")
    parser.add_argument("--token", default=None, help=f"a bearer token with uac/organisation.read; prefer {TOKEN_VARIABLE}")
    parser.add_argument("--function", required=True, help="the Lambda function name, or a prefix matching exactly one")
    parser.add_argument("--api-name", default=None, help="the REST API name; defaults to the stack that owns the function")
    parser.add_argument("--stage", default="Prod", help="the REST API stage")
    parser.add_argument("--requests", type=int, default=200)
    parser.add_argument("--hours", type=int, default=24)
    parser.add_argument("--settle", type=int, default=15, help="seconds to let the logs arrive before reading them")
    parser.add_argument("--report", type=Path, default=None, help=f"defaults to {DEFAULT_RESULTS_DIRECTORY}/<date>.md")
    arguments = parser.parse_args()
    token = token_from(arguments)

    function = resolve_function(arguments.function)
    api_name = arguments.api_name or api_name_of(function)
    started = time.time() * MILLISECONDS_PER_SECOND
    latencies, statuses = warm_latencies(arguments.base_url, arguments.path, token, arguments.requests)
    ended = time.time() * MILLISECONDS_PER_SECOND + RUN_MARGIN_MS
    time.sleep(arguments.settle)
    reports = reports_from_logs(log_group_of(function), arguments.hours)
    cold = cold_starts(reports)
    warm = summarise(warm_invocations(reports, started, ended))
    gateway = {
        metric: gateway_latency(metric, api_name, arguments.stage, arguments.hours)
        for metric in ("Latency", "IntegrationLatency")
    }

    report = arguments.report or DEFAULT_RESULTS_DIRECTORY / f"{datetime.date.today().isoformat()}.md"
    write_report(report, arguments, function["FunctionName"], cold, warm, summarise(latencies), statuses, gateway)
    print(f"Report written to {report}")
    print(f"Warm p95, in the function: {verdict(warm.get('p95'), WARM_P95_BUDGET_MS)}")
    print(f"Cold start p95: {verdict(cold['cold start'].get('p95'), COLD_START_P95_BUDGET_MS)}")
    print(f"Statuses: {json.dumps(statuses)}")
    return EXIT_PASSED if passes(warm, statuses, arguments.requests, cold["cold start"]) else EXIT_FAILED


if __name__ == "__main__":
    sys.exit(main())
