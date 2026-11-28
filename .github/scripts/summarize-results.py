#!/usr/bin/env python3
import argparse
import json
import os
import xml.etree.ElementTree as ET
from pathlib import Path


def parse_test_results(directory):
    suites = []
    for xml_file in sorted(Path(directory).glob("TEST-*.xml")):
        root = ET.parse(xml_file).getroot()
        suites.append(
            {
                "name": root.attrib.get("name", xml_file.stem),
                "tests": int(root.attrib.get("tests", 0)),
                "failures": int(root.attrib.get("failures", 0)),
                "errors": int(root.attrib.get("errors", 0)),
                "skipped": int(root.attrib.get("skipped", 0)),
                "time": float(root.attrib.get("time", 0)),
                "problems": [
                    f"{case.attrib.get('classname', '')}.{case.attrib.get('name', '')}"
                    for case in root.iter("testcase")
                    if case.find("failure") is not None or case.find("error") is not None
                ],
            }
        )
    return suites


def load_performance_report(path):
    if not Path(path).is_file():
        return None
    with open(path, encoding="utf-8") as report_file:
        return json.load(report_file)


def number(value, precision=2):
    return f"{float(value):,.{precision}f}"


def build_summary(suites, performance):
    lines = ["## CashPilot automated test and performance report", ""]

    totals = {
        key: sum(suite[key] for suite in suites)
        for key in ("tests", "failures", "errors", "skipped")
    }
    total_time = sum(suite["time"] for suite in suites)

    lines.append("### Test results")
    if not suites:
        lines.append("No JUnit results were produced.")
    else:
        lines.append("| Suite | Tests | Failures | Errors | Skipped | Time (s) |")
        lines.append("| --- | ---: | ---: | ---: | ---: | ---: |")
        for suite in suites:
            lines.append(
                f"| {suite['name']} | {suite['tests']} | {suite['failures']} | "
                f"{suite['errors']} | {suite['skipped']} | {number(suite['time'])} |"
            )
        lines.append(
            f"| **Total** | **{totals['tests']}** | **{totals['failures']}** | "
            f"**{totals['errors']}** | **{totals['skipped']}** | **{number(total_time)}** |"
        )

    problems = [problem for suite in suites for problem in suite["problems"]]
    if problems:
        lines.extend(["", "Failed tests:", ""])
        lines.extend(f"- `{problem}`" for problem in problems)

    lines.extend(["", "### Performance measurements"])
    if not performance or not performance.get("metrics"):
        lines.append("No performance report was produced.")
    else:
        environment = performance.get("environment", {})
        lines.append(
            f"Measured on {environment.get('os', 'unknown OS')} with Java "
            f"{environment.get('java', 'unknown')} "
            f"(max heap {environment.get('maxMemoryMb', '?')} MB)."
        )
        lines.append("")
        lines.append("| Benchmark | Iterations | Avg (ms) | p95 (ms) | Ops/sec |")
        lines.append("| --- | ---: | ---: | ---: | ---: |")
        for metric in performance["metrics"]:
            lines.append(
                f"| {metric['name']} | {metric['iterations']} | "
                f"{number(metric['avgMs'])} | {number(metric['p95Ms'])} | "
                f"{number(metric['opsPerSecond'], 0)} |"
            )
        lines.extend(["", "Full details are in the `test-and-performance-reports` artifact."])

    passed = totals["failures"] == 0 and totals["errors"] == 0 and bool(suites)
    lines.extend(["", f"**Status:** {'PASSED' if passed else 'FAILED'}"])
    return "\n".join(lines) + "\n"


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--test-results", default="app/build/test-results/testDebugUnitTest")
    parser.add_argument(
        "--performance-report",
        default="app/build/reports/performance/performance.json",
    )
    args = parser.parse_args()

    suites = parse_test_results(args.test_results)
    performance = load_performance_report(args.performance_report)
    summary = build_summary(suites, performance)

    print(summary, end="")
    summary_path = os.environ.get("GITHUB_STEP_SUMMARY")
    if summary_path:
        with open(summary_path, "a", encoding="utf-8") as summary_file:
            summary_file.write(summary)


if __name__ == "__main__":
    main()
