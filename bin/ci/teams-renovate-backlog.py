#!/usr/bin/env python3
"""Summarise the Opal PR backlog and daily Renovate activity in Teams."""

import json
import os
import subprocess
import sys
from datetime import datetime, time, timedelta
from urllib.parse import urlsplit

from opal_report_data import (
    LONDON, LOOKUP_ERRORS, REPOSITORIES, github_time, markdown_text, open_pull_requests,
    pr_link, pull_request_pages,
)
from teams_card import CARD_LIMIT_BYTES, banner_image, card_payload, make_card, send_card


REPORT_TIME = time(14, 17)


def report_window(now):
    """Use a London calendar-day cutoff and show the partial window in early previews."""
    cutoff = datetime.combine(now.date(), REPORT_TIME, LONDON)
    return cutoff - timedelta(days=1), min(cutoff, now)


def is_renovate(pr):
    login = (pr["user"] or {}).get("login", "").lower()
    return login == "renovate[bot]" or pr["head"]["ref"].lower().startswith("renovate/")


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
    return f"{pr_link(repo, pr['number'])} {markdown_text(pr['title'])}"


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
