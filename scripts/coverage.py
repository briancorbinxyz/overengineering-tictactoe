#!/usr/bin/env python3
"""Prints each module's JaCoCo coverage as a Markdown table.

Run after `./gradlew test` (or `build`), which writes every module's report to
<module>/build/reports/jacoco/test/jacocoTestReport.xml. Each module is measured by its own
tests only. CI appends the table to the job summary:

    python3 scripts/coverage.py >> "$GITHUB_STEP_SUMMARY"
"""

import pathlib
import sys
import xml.etree.ElementTree as ET

root = pathlib.Path(__file__).resolve().parent.parent
reports = sorted(root.glob("*/build/reports/jacoco/test/jacocoTestReport.xml"))
if not reports:
    sys.exit("coverage: no JaCoCo reports found; run ./gradlew test first")


def counters(report):
    # The report's own counters (direct children of <report>) total the whole module.
    totals = {}
    for counter in ET.parse(report).getroot().findall("counter"):
        missed, covered = int(counter.get("missed")), int(counter.get("covered"))
        totals[counter.get("type")] = (covered, missed + covered)
    return totals


def cell(totals, kind):
    covered, total = totals.get(kind, (0, 0))
    percent = 100.0 * covered / total if total else 0.0
    return f"{covered}/{total} ({percent:.1f}%)"


print("| Module | Lines | Branches | Instructions |")
print("|---|---|---|---|")
for report in reports:
    module = report.relative_to(root).parts[0]
    totals = counters(report)
    print(f"| {module} | {cell(totals, 'LINE')} | {cell(totals, 'BRANCH')} "
          f"| {cell(totals, 'INSTRUCTION')} |")
