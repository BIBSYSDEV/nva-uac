import json
import tempfile
import time
import unittest
from pathlib import Path
from unittest import mock

import measure

A_FUNCTION = {
    "FunctionName": "nva-uac-dev-Function-ABC123",
    "FunctionArn": "arn:aws:lambda:eu-west-1:000000000000:function:nva-uac-dev-Function-ABC123",
    "LoggingConfig": {"LogGroup": "nva-uac-dev-FunctionLogGroup-XYZ"},
}
ANOTHER_FUNCTION = {"FunctionName": "nva-uac-dev-Other-DEF456"}
LISTED_FUNCTIONS = {"Functions": [A_FUNCTION, ANOTHER_FUNCTION]}
BASE_URL = "https://example.invalid"
PATH = "/organisations/185.90.0.0"
TOKEN = "token"
STACK = "nva-uac-dev"
RESTORED = {"durationMs": 150.0, "billedDurationMs": 450, "restoreDurationMs": 400.0}
WARM = {"durationMs": 4.0, "billedDurationMs": 4}
INITIALISED = {"durationMs": 100.0, "initDurationMs": 2500.0}
REPORTS = [RESTORED, WARM, INITIALISED]
LOGGED_AT = 5000
NO_COLD_STARTS = {"count": 0}


def logged(metrics, timestamp=LOGGED_AT):
    message = json.dumps({"type": "platform.report", "record": {"requestId": "1", "metrics": metrics}})
    return {"timestamp": timestamp, "message": message}


LOGGED = {"events": [logged(metrics) for metrics in REPORTS]}


class PercentileTest(unittest.TestCase):

    def test_should_return_none_for_no_samples(self):
        samples = []

        result = measure.percentile(samples, 0.95)

        self.assertIsNone(result)

    def test_should_pick_the_nearest_rank(self):
        samples = [5.0, 1.0, 3.0, 2.0, 4.0]

        result = measure.percentile(samples, 0.5)

        self.assertEqual(result, 3.0)


class GateTest(unittest.TestCase):

    def test_should_fail_without_samples(self):
        warm = measure.summarise([])

        result = measure.passes(warm, {}, 0, NO_COLD_STARTS)

        self.assertFalse(result)

    def test_should_fail_when_the_logs_hold_too_few_of_the_requests(self):
        warm = measure.summarise([10.0] * 5)

        result = measure.passes(warm, {200: 200}, 200, NO_COLD_STARTS)

        self.assertFalse(result)

    def test_should_pass_when_a_cold_start_is_missing_from_the_warm_reports(self):
        warm = measure.summarise([10.0] * 199)

        result = measure.passes(warm, {200: 200}, 200, NO_COLD_STARTS)

        self.assertTrue(result)

    def test_should_fail_on_an_unexpected_status(self):
        warm = measure.summarise([10.0, 12.0])

        result = measure.passes(warm, {401: 2}, 2, NO_COLD_STARTS)

        self.assertFalse(result)

    def test_should_fail_on_connection_errors(self):
        warm = measure.summarise([10.0])

        result = measure.passes(warm, {200: 1, measure.CONNECTION_ERROR_STATUS: 1}, 2, NO_COLD_STARTS)

        self.assertFalse(result)

    def test_should_fail_when_the_warm_p95_is_over_budget(self):
        warm = measure.summarise([measure.WARM_P95_BUDGET_MS + 1.0] * 20)

        result = measure.passes(warm, {404: 20}, 20, NO_COLD_STARTS)

        self.assertFalse(result)

    def test_should_fail_when_the_cold_start_p95_is_over_budget(self):
        warm = measure.summarise([10.0] * 20)
        cold_start = measure.summarise([measure.COLD_START_P95_BUDGET_MS + 1.0] * 20)

        result = measure.passes(warm, {200: 20}, 20, cold_start)

        self.assertFalse(result)

    def test_should_pass_when_the_cold_starts_are_within_budget(self):
        warm = measure.summarise([10.0] * 20)
        cold_start = measure.summarise([measure.COLD_START_P95_BUDGET_MS - 1.0] * 20)

        result = measure.passes(warm, {200: 20}, 20, cold_start)

        self.assertTrue(result)

    def test_should_pass_within_budget_with_expected_statuses_only(self):
        warm = measure.summarise([10.0, 20.0, 30.0])

        result = measure.passes(warm, {200: 2, 404: 1}, 3, NO_COLD_STARTS)

        self.assertTrue(result)


class WarmLatenciesTest(unittest.TestCase):

    def test_should_count_connection_failures_as_errors_without_a_latency(self):
        connection = mock.Mock()
        connection.request.side_effect = [OSError("unreachable"), TimeoutError()]

        with mock.patch.object(measure.http.client, "HTTPSConnection", return_value=connection):
            latencies, statuses = measure.warm_latencies(BASE_URL, PATH, TOKEN, 2)

        self.assertEqual(latencies, [])
        self.assertEqual(statuses, {measure.CONNECTION_ERROR_STATUS: 2})

    def test_should_count_responses_by_status_over_one_connection(self):
        connection = mock.Mock()
        connection.getresponse.return_value = mock.Mock(status=401)

        with mock.patch.object(measure.http.client, "HTTPSConnection", return_value=connection) as opened:
            latencies, statuses = measure.warm_latencies(BASE_URL, PATH, TOKEN, 3)

        self.assertEqual(len(latencies), 3)
        self.assertEqual(statuses, {401: 3})
        self.assertEqual(opened.call_count, 1)


class FunctionResolutionTest(unittest.TestCase):

    def test_should_resolve_a_unique_prefix(self):
        with mock.patch.object(measure, "aws", return_value=LISTED_FUNCTIONS):
            function = measure.resolve_function("nva-uac-dev-Function")

        self.assertEqual(function, A_FUNCTION)

    def test_should_refuse_an_ambiguous_prefix(self):
        with mock.patch.object(measure, "aws", return_value=LISTED_FUNCTIONS):
            with self.assertRaises(SystemExit):
                measure.resolve_function("nva-uac-dev")

    def test_should_take_the_log_group_from_the_logging_configuration(self):
        log_group = measure.log_group_of(A_FUNCTION)

        self.assertEqual(log_group, "nva-uac-dev-FunctionLogGroup-XYZ")

    def test_should_fall_back_to_the_default_log_group(self):
        log_group = measure.log_group_of(ANOTHER_FUNCTION)

        self.assertEqual(log_group, "/aws/lambda/nva-uac-dev-Other-DEF456")


class ApiNameTest(unittest.TestCase):

    def test_should_take_the_api_name_from_the_stack_tag(self):
        tags = {"Tags": {measure.STACK_NAME_TAG: STACK}}

        with mock.patch.object(measure, "aws", return_value=tags):
            name = measure.api_name_of(A_FUNCTION)

        self.assertEqual(name, STACK)

    def test_should_refuse_a_function_without_the_stack_tag(self):
        with mock.patch.object(measure, "aws", return_value={"Tags": {}}):
            with self.assertRaises(SystemExit):
                measure.api_name_of(A_FUNCTION)

    def test_should_point_to_the_argument_when_the_tags_cannot_be_read(self):
        denied = measure.subprocess.CalledProcessError(254, "aws", stderr="AccessDenied")

        with mock.patch.object(measure, "aws", side_effect=denied):
            with self.assertRaises(SystemExit) as refusal:
                measure.api_name_of(A_FUNCTION)

        self.assertIn("--api-name", str(refusal.exception))


class LogReportsTest(unittest.TestCase):

    def test_should_read_the_metrics_of_every_reported_invocation(self):
        with mock.patch.object(measure, "aws", return_value=LOGGED) as aws:
            reports = measure.reports_from_logs("group", 1)

        self.assertEqual(reports, [{**metrics, measure.LOGGED_AT: LOGGED_AT} for metrics in REPORTS])
        self.assertIn(measure.REPORT_FILTER, aws.call_args.args)

    def test_should_take_the_warm_invocations_of_the_run_only(self):
        during, before = 150, 50
        reports = [
            {**WARM, measure.LOGGED_AT: during},
            {**RESTORED, measure.LOGGED_AT: during},
            {**INITIALISED, measure.LOGGED_AT: during},
            {"durationMs": 9.0, measure.LOGGED_AT: before},
        ]

        durations = measure.warm_invocations(reports, 100, 200)

        self.assertEqual(durations, [WARM["durationMs"]])

    def test_should_count_a_cold_start_as_the_restore_plus_the_invocation_it_was_for(self):
        cold = measure.cold_starts(REPORTS)

        self.assertEqual(cold["cold start"]["p95"], 550.0)
        self.assertEqual(cold["restore"]["p95"], 400.0)
        self.assertEqual(cold["first invocation"]["p95"], 150.0)


class GatewayLatencyTest(unittest.TestCase):

    def test_should_ask_for_the_metric_it_is_given(self):
        measured = {"Datapoints": [{"ExtendedStatistics": {"p95": 40.0}}]}

        with mock.patch.object(measure, "aws", return_value=measured) as aws:
            result = measure.gateway_latency("Latency", STACK, "Prod", 1)

        self.assertEqual(result, {"p95": 40.0})
        self.assertIn("Latency", aws.call_args.args)

    def test_should_return_nothing_without_datapoints(self):
        with mock.patch.object(measure, "aws", return_value={"Datapoints": []}):
            result = measure.gateway_latency("IntegrationLatency", STACK, "Prod", 1)

        self.assertEqual(result, {})


class ReportTest(unittest.TestCase):

    def test_should_say_no_data_in_every_row_where_nothing_was_measured(self):
        nothing = measure.summarise([])
        gateway = {"Latency": {}, "IntegrationLatency": {}}

        rows = self.rows_of_a_report(measure.cold_starts([]), nothing, gateway)

        self.assertEqual(rows[1], f"| Warm p50 / p99 / max, in the function | {measure.NO_DATA} |")
        self.assertEqual(rows[2], f"| Warm p50 / p95 / p99, client-side over one connection | {measure.NO_DATA} |")
        self.assertEqual(rows[3], f"| Gateway latency p50 / p95 / p99 | {measure.NO_DATA} |")
        self.assertEqual(rows[6], f"| SnapStart restore p95 | {measure.NO_DATA} |")
        self.assertEqual(rows[7], f"| First invocation after a restore, p95 | {measure.NO_DATA} |")

    def test_should_put_each_measure_in_its_own_row(self):
        warm = measure.summarise([10.0, 20.0, 30.0])
        gateway = {
            "Latency": {"p50": 11.0, "p95": 12.0, "p99": 13.0},
            "IntegrationLatency": {"p50": 1.0, "p95": 2.0, "p99": 3.0},
        }

        rows = self.rows_of_a_report(measure.cold_starts(REPORTS), warm, gateway)

        self.assertIn("30 ms, budget 50 ms, within (3 of 3 requests in the logs)", rows[0])
        self.assertEqual(rows[2], "| Warm p50 / p95 / p99, client-side over one connection | 20 / 30 / 30 ms |")
        self.assertEqual(rows[3], "| Gateway latency p50 / p95 / p99 | 11 / 12 / 13 ms |")
        self.assertEqual(rows[4], "| Gateway integration latency p50 / p95 / p99 | 1 / 2 / 3 ms |")
        self.assertIn("550 ms, budget 2500 ms, within (1 restores)", rows[5])
        self.assertEqual(rows[6], "| SnapStart restore p95 | 400 ms |")
        self.assertEqual(rows[7], "| First invocation after a restore, p95 | 150 ms |")
        self.assertEqual(rows[8], "| Cold init p95, without SnapStart | 2500 ms (1 inits) |")

    @staticmethod
    def rows_of_a_report(cold, warm, gateway):
        """The table rows of a written report, without the two header rows."""
        arguments = mock.Mock(base_url=BASE_URL, path=PATH, requests=3, hours=1)
        with tempfile.TemporaryDirectory() as directory:
            report = Path(directory) / "report.md"
            measure.write_report(report, arguments, "function", cold, warm, warm, {200: 3}, gateway)
            lines = report.read_text(encoding="utf-8").splitlines()
        return [line for line in lines if line.startswith("|")][2:]


class MainTest(unittest.TestCase):

    def test_should_not_read_the_tags_when_the_api_name_is_given(self):
        asked = []

        def answer(*arguments):
            asked.append(arguments[:2])
            if arguments[:2] == ("logs", "filter-log-events"):
                return {"events": [logged(WARM, time.time() * measure.MILLISECONDS_PER_SECOND)]}
            return LISTED_FUNCTIONS if arguments[:2] == ("lambda", "list-functions") else {}

        with tempfile.TemporaryDirectory() as directory:
            command = [
                "measure.py", "--base-url", BASE_URL, "--function", A_FUNCTION["FunctionName"],
                "--api-name", STACK, "--token", TOKEN, "--settle", "0", "--requests", "1",
                "--report", str(Path(directory) / "report.md"),
            ]
            with mock.patch.object(measure.sys, "argv", command), \
                    mock.patch.object(measure, "aws", side_effect=answer), \
                    mock.patch.object(measure, "warm_latencies", return_value=([10.0], {200: 1})), \
                    mock.patch("builtins.print"):
                exit_code = measure.main()

        self.assertEqual(exit_code, measure.EXIT_PASSED)
        self.assertNotIn(("lambda", "list-tags"), asked)


class TokenTest(unittest.TestCase):

    def test_should_fail_without_a_token(self):
        arguments = mock.Mock(token=None)

        with mock.patch.dict(measure.os.environ, {}, clear=True):
            with self.assertRaises(SystemExit):
                measure.token_from(arguments)

    def test_should_prefer_the_environment(self):
        arguments = mock.Mock(token="from-argument")

        with mock.patch.dict(measure.os.environ, {measure.TOKEN_VARIABLE: "from-environment"}):
            token = measure.token_from(arguments)

        self.assertEqual(token, "from-environment")


if __name__ == "__main__":
    unittest.main()
