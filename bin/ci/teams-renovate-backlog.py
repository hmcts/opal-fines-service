#!/usr/bin/env python3
"""Summarise the Opal PR backlog and daily Renovate activity in Teams."""

import base64
import json
import os
import re
import subprocess
import sys
import zlib
from datetime import datetime, time, timedelta
from http.client import HTTPException
from itertools import count
from urllib.parse import urlsplit
from urllib.request import Request, urlopen
from zoneinfo import ZoneInfo

from teams_card import card_payload, make_card, send_card


REPOSITORIES = (
    ("opal-common-lib", "Common Lib", "#DBEAFE"),
    ("opal-external-api", "External API", "#FDE68A"),
    ("opal-file-handler-service", "File Handler", "#FBCFE8"),
    ("opal-fines-service", "Fines Service", "#DDD6FE"),
    ("opal-frontend", "Opal Frontend", "#A7F3D0"),
    ("opal-legacy-db-stub", "Legacy DB Stub", "#CCFBF1"),
    ("opal-logging-service", "Logging Service", "#FED7AA"),
    ("opal-logging-service-integration-lib", "Logging Lib", "#D9F99D"),
    ("opal-maintenance-service", "Maintenance Service", "#C7D2FE"),
    ("opal-refdata-common-lib", "Refdata Lib", "#FECACA"),
    ("opal-rm-frontend", "RM Frontend", "#FDE2E4"),
    ("opal-shared-infrastructure", "Shared Infra", "#BAE6FD"),
    ("opal-user-service", "User Service", "#E9D5FF"),
)
CARD_LIMIT_BYTES = 28 * 1024
LONDON = ZoneInfo("Europe/London")
REPORT_TIME = time(14, 17)
LOOKUP_ERRORS = (OSError, HTTPException, ValueError, KeyError, TypeError)


def pull_request_pages(repo, state, sort, direction):
    """Read pull requests from GitHub's public REST API without credentials."""
    endpoint = (f"https://api.github.com/repos/hmcts/{repo}/pulls"
                f"?state={state}&sort={sort}&direction={direction}&per_page=100")
    for page in count(1):
        request = Request(f"{endpoint}&page={page}", headers={"Accept": "application/vnd.github+json"})
        with urlopen(request, timeout=10) as response:
            results = json.load(response)
            if not isinstance(results, list):
                raise ValueError("Expected a list of pull requests")
            has_next = 'rel="next"' in response.headers.get("Link", "")
        yield results
        if not has_next:
            return


def open_pull_requests(repo):
    """Return the current backlog, oldest PRs first."""
    pull_requests = {}
    for page in pull_request_pages(repo, state="open", sort="created", direction="asc"):
        pull_requests.update((pr["number"], pr) for pr in page)
    return list(pull_requests.values())


def report_window(now):
    """Use a London calendar-day cutoff and show the partial window in early previews."""
    cutoff = datetime.combine(now.date(), REPORT_TIME, LONDON)
    return cutoff - timedelta(days=1), min(cutoff, now)


def is_renovate(pr):
    login = (pr["user"] or {}).get("login", "").lower()
    return login == "renovate[bot]" or pr["head"]["ref"].lower().startswith("renovate/")


def github_time(value):
    return datetime.fromisoformat(value.replace("Z", "+00:00"))


def renovate_activity(repo, start, end):
    """Count openings and merges independently within [start, end)."""
    opened = merged = 0
    seen = set()
    for page in pull_request_pages(repo, state="all", sort="updated", direction="desc"):
        for pr in page:
            # Only recently updated PRs can have been opened or merged in this window.
            if github_time(pr["updated_at"]) < start:
                return opened, merged
            number = pr["number"]
            if number in seen or not is_renovate(pr):
                continue
            seen.add(number)
            if start <= github_time(pr["created_at"]) < end:
                opened += 1
            if pr["merged_at"] and start <= github_time(pr["merged_at"]) < end:
                merged += 1
    return opened, merged


def pr_line(repo, pr):
    # Titles are external content. Escape Markdown and use a locally constructed PR link.
    title = re.sub(r"([\\`*_{}\[\]()#+!<>~|])", r"\\\1", " ".join(pr["title"].split()))
    number = pr["number"]
    return f"[#{number}](https://github.com/hmcts/{repo}/pull/{number}) {title}"


def banner_image(colour):
    """A one-pixel PNG, tiled by Teams to give the repository heading a solid background."""
    def chunk(kind, data):
        return (len(data).to_bytes(4, "big") + kind + data
                + (zlib.crc32(kind + data) & 0xFFFFFFFF).to_bytes(4, "big"))

    pixel = bytes.fromhex(colour[1:])
    png = (b"\x89PNG\r\n\x1a\n"
           + chunk(b"IHDR", b"\x00\x00\x00\x01\x00\x00\x00\x01\x08\x02\x00\x00\x00")
           + chunk(b"IDAT", zlib.compress(b"\x00" + pixel))
           + chunk(b"IEND", b""))
    return "data:image/png;base64," + base64.b64encode(png).decode("ascii")


def backlog_card(sections, unavailable, report_label, list_prs=True):
    details = []
    actions = []
    message = report_label
    if not sections:
        message += " · No open PRs or recent Renovate activity in the repositories checked."
    if unavailable:
        message += " · Unable to check: " + ", ".join(unavailable)
    if not list_prs:
        message += " · Full Renovate lists are in the GitHub Actions run summary."
        if (repo := os.environ.get("GITHUB_REPOSITORY")) and (run := os.environ.get("GITHUB_RUN_ID")):
            actions.append({"type": "Action.OpenUrl", "title": "Full report",
                            "url": f"https://github.com/{repo}/actions/runs/{run}"})
    for repo, heading, colour, renovate in sections:
        details.append({"type": "Container", "spacing": "Medium", "separator": True,
                        "backgroundImage": {"url": banner_image(colour), "fillMode": "repeat"},
                        "items": [{"type": "TextBlock", "text": heading, "weight": "Bolder",
                                   "color": "Dark", "wrap": True}]})
        if renovate and not list_prs:
            renovate = [f"[View open PRs](https://github.com/hmcts/{repo}/pulls)"]
        details.extend({"type": "TextBlock", "text": line, "wrap": True, "spacing": "Small"}
                       for line in renovate)
    return make_card("Opal PR backlog", message, "emphasis", actions, details)


def main():
    now = datetime.now(LONDON)
    start, end = report_window(now)
    period = f"Renovate activity from {start:%d %b %H:%M} to {end:%d %b %H:%M} London time"
    report_label = f"{now:%d %b %Y} · {period}"
    sections, unavailable = [], []
    checked = 0
    summary = [f"# Opal PR backlog · {report_label}", ""]
    for repo, name, colour in REPOSITORIES:
        try:
            pull_requests = open_pull_requests(repo)
            renovate = [pr_line(repo, pr) for pr in pull_requests if is_renovate(pr)]
        except LOOKUP_ERRORS as error:
            unavailable.append(name)
            print(f"Could not read {repo}: {error}", file=sys.stderr)
            continue
        checked += 1
        try:
            opened, merged = renovate_activity(repo, start, end)
            activity = f"{opened} Renovate opened and {merged} merged since yesterday"
        except LOOKUP_ERRORS as error:
            unavailable.append(f"{name} activity")
            print(f"Could not read recent Renovate activity for {repo}: {error}", file=sys.stderr)
            opened = merged = 0
            activity = "Renovate activity unavailable"
        total = len(pull_requests)
        if total or opened or merged:
            label = "open PR" if total == 1 else "open PRs"
            heading = f"{name} · {total} {label} · {len(renovate)} Renovate open · {activity}"
            sections.append((repo, heading, colour, renovate))
            summary.extend([f"## {heading}", "", *(f"- {line}" for line in renovate), ""])

    all_unavailable = checked == 0
    if all_unavailable:
        summary.append("No repository data available for the backlog report.")
    elif not sections:
        summary.append("No open PRs or recent Renovate activity in the repositories checked.")
    if unavailable:
        summary.append("Unable to check: " + ", ".join(unavailable))
    summary_text = "\n".join(summary) + "\n"
    if summary_path := os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(summary_path, "a", encoding="utf-8") as output:
            output.write(summary_text)
    else:
        print(summary_text)
    if all_unavailable:
        sys.exit("No repository data available for the backlog report.")

    card = backlog_card(sections, unavailable, report_label)
    if len(json.dumps(card_payload(card)).encode("utf-8")) > CARD_LIMIT_BYTES:
        print("Backlog exceeds the Teams size limit. The card contains counts and repository links only.")
        card = backlog_card(sections, unavailable, report_label, list_prs=False)
    if os.environ.get("SEND_REPORT") == "true" and (webhook := os.environ.get("RENOVATE_WEBHOOK_URL")):
        try:
            destination = urlsplit(webhook)
            if destination.scheme != "https" or not destination.netloc:
                raise ValueError("Invalid Teams webhook URL")
            send_card(card, webhook)
        except ValueError:
            sys.exit("The Opal PR backlog webhook must be an HTTPS URL.")
        except subprocess.CalledProcessError:
            sys.exit("Teams delivery failed for the Opal PR backlog card.")
    else:
        print("Preview only. Sending requires a scheduled run or the manual send option and a configured webhook.")
    if unavailable:
        sys.exit("Some repository lookups failed. See the run summary for the partial report.")


if __name__ == "__main__":
    main()
