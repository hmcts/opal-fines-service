"""Report long-running PRs and stale branches to the Opal review channel."""

import argparse
import json
import os
import re
import subprocess
import sys
from datetime import datetime, timedelta, timezone
from pathlib import Path
from tempfile import TemporaryDirectory
from urllib.error import HTTPError
from urllib.parse import quote, urlsplit

from opal_report_data import (
    LONDON, LOOKUP_ERRORS, REPOSITORIES, github_request, github_time, markdown_text,
    open_pull_requests, pr_link, pull_request_pages,
)
from teams_card import CARD_LIMIT_BYTES, banner_image, card_payload, make_card, send_card


STALE_DAYS = 30
ENVIRONMENT_BRANCHES = {"main", "master", "demo", "ithc", "perftest"}
BRANCH_REPOSITORIES = tuple(entry for entry in REPOSITORIES
                            if entry[0] not in {"opal-frontend", "opal-rm-frontend"})
PR_REPOSITORIES = tuple(sorted(BRANCH_REPOSITORIES + (
    ("opal-frontend", "Opal Frontend", "#A7F3D0"),
    ("opal-rm-prototype", "RM Prototype", "#FDE2E4"),
)))
REPO_ERRORS = LOOKUP_ERRORS + (subprocess.CalledProcessError, subprocess.TimeoutExpired)


def git(*args, cwd=None):
    return subprocess.run(["git", *args], cwd=cwd, capture_output=True, text=True,
                          timeout=60, check=True).stdout


def clone_history(repo, directory):
    """Fetch commit ancestry and branch tips without checking out repository files."""
    git("clone", "--quiet", "--bare", "--no-tags", "--filter=tree:0", "--",
        f"https://github.com/hmcts/{repo}.git", directory)


def branch_tips(directory):
    refs = git("for-each-ref", "--format=%(refname:lstrip=2)%00%(objectname)%00"
               "%(committerdate:iso-strict)%00%(authorname)", "refs/heads", cwd=directory)
    return [line.split("\0") for line in refs.split("\n") if line]


def days_open(value, now):
    return (now.date() - github_time(value).astimezone(LONDON).date()).days


def human_pull_request(pr):
    user = pr.get("user") or {}
    login = (user.get("login") or "").lower()
    return user.get("type") != "Bot" and not (
        "renovate" in login or "dependabot" in login or login.endswith("[bot]")
    )


def head_commit_date(repo, sha, dates):
    if sha in dates:
        return dates[sha]
    if not re.fullmatch(r"[0-9a-f]{40}", sha):
        raise ValueError("Invalid PR head commit")
    try:
        commit, _ = github_request(repo, f"git/commits/{sha}")
    except HTTPError as error:
        if error.code == 404:
            return None
        raise
    return commit["committer"]["date"]


def long_running_prs(repo, directory, now):
    pull_requests = [pr for pr in open_pull_requests(repo)
                     if days_open(pr["created_at"], now) >= STALE_DAYS and human_pull_request(pr)]
    if not pull_requests:
        return []

    clone_history(repo, directory)
    dates = {sha: committed for _, sha, committed, _ in branch_tips(directory)}
    rows = []
    for pr in sorted(pull_requests, key=lambda pr: (pr["created_at"], pr["number"])):
        author = markdown_text((pr.get("user") or {}).get("login") or "Unknown")
        last_commit = head_commit_date(repo, pr["head"]["sha"], dates)
        idle = f"{days_open(last_commit, now)} days since last commit" if last_commit else "Last commit unavailable"
        draft = " · Draft" if pr.get("draft") else ""
        message = f"{author} · {days_open(pr['created_at'], now)} days open · {idle}{draft}"
        rows.append((f"{pr_link(repo, pr['number'])} {markdown_text(pr['title'])}", message))
    return rows


def is_excluded_author(author):
    name = author.strip().lower()
    return "renovate" in name or name in {"rustyhmcts", "russell dodd"} or "russell.dodd" in name


def branch_pull_request(repo, branch):
    """Prefer open PRs, then merged PRs, then closed PRs, as in Task 2."""
    pull_requests = []
    for page in pull_request_pages(repo, "all", "updated", "desc", head=f"hmcts:{branch}"):
        for pr in page:
            head = pr["head"]
            if head["ref"] == branch and (head.get("repo") or {}).get("full_name") == f"hmcts/{repo}":
                pull_requests.append(pr)
    return max(pull_requests, key=lambda pr: (pr["state"] == "open", bool(pr["merged_at"]),
                                              github_time(pr["updated_at"])), default=None)


def branch_review_reason(pr, committed, merged_tip, cutoff):
    if pr is None:
        return None if merged_tip else "No linked PR"
    if pr["state"] == "open" or github_time(pr["updated_at"]) > cutoff:
        return None
    if is_excluded_author((pr.get("user") or {}).get("login") or ""):
        return None
    if merged_at := pr["merged_at"]:
        return "Branch has a commit newer than its merged PR" if committed > github_time(merged_at) else None
    return "PR closed without merging"


def stale_branches(repo, directory, now):
    clone_history(repo, directory)
    default = git("symbolic-ref", "--short", "HEAD", cwd=directory).strip()
    merged = set(git("for-each-ref", "--merged=HEAD", "--format=%(refname:lstrip=2)",
                     "refs/heads", cwd=directory).splitlines())
    cutoff = now.astimezone(timezone.utc) - timedelta(days=STALE_DAYS)
    rows = []
    for branch, _, date, author in sorted(branch_tips(directory), key=lambda ref: (github_time(ref[2]), ref[0])):
        committed = github_time(date)
        author = re.sub(r"\s*<+[^<>]+>+\s*$", "", author).strip()
        if (branch == default or branch in ENVIRONMENT_BRANCHES
                or branch.lower().startswith(("renovate/", "gh-readonly-queue/"))
                or committed > cutoff or is_excluded_author(author)):
            continue
        pr = branch_pull_request(repo, branch)
        reason = branch_review_reason(pr, committed, branch in merged, cutoff)
        if not reason:
            continue
        link = f"[{markdown_text(branch)}](https://github.com/hmcts/{repo}/tree/{quote(branch, safe='')})"
        if pr:
            link += f" · {pr_link(repo, pr['number'])}"
            author = ((pr.get("user") or {}).get("login") or "Unknown") + " (PR author)"
        elif author:
            author += " (tip commit)"
        age = (now - committed).days
        rows.append((link, f"{markdown_text(author or 'Unknown')} · {age} days since last commit · {reason}"))
    return rows


def read_report(repositories, collect, now):
    sections, unavailable = [], []
    with TemporaryDirectory(prefix="opal-review-") as scratch:
        for repo, label, colour in repositories:
            try:
                rows = collect(repo, str(Path(scratch) / repo), now)
            except REPO_ERRORS as error:
                unavailable.append(label)
                print(f"Could not check {repo}: {error}", file=sys.stderr)
                continue
            if rows:
                sections.append((label, colour, rows))
    return sections, unavailable


def review_card(heading, message, sections, show_entries=True):
    details = []
    actions = []
    if not show_entries:
        message += " · Full lists are in the Actions run summary."
        if (repo := os.environ.get("GITHUB_REPOSITORY")) and (run := os.environ.get("GITHUB_RUN_ID")):
            actions.append({"type": "Action.OpenUrl", "title": "Full report",
                            "url": f"https://github.com/{repo}/actions/runs/{run}"})
    for label, colour, rows in sections:
        details.append({"type": "Container", "spacing": "Medium", "separator": True,
                        "backgroundImage": {"url": banner_image(colour), "fillMode": "repeat"},
                        "items": [{"type": "TextBlock", "text": f"{label} ({len(rows)})",
                                   "weight": "Bolder", "color": "Dark", "wrap": True}]})
        if show_entries:
            details.extend({"type": "TextBlock", "text": f"{link}\n{description}", "wrap": True}
                           for link, description in rows)
    return make_card(heading, message, "emphasis", actions, details)


def write_summary(heading, message, sections):
    summary = [f"# {heading}", "", message, ""]
    for label, _, rows in sections:
        summary.extend([f"## {label} ({len(rows)})", ""])
        summary.extend(f"- {link} · {description}" for link, description in rows)
        summary.append("")
    text = "\n".join(summary) + "\n"
    if path := os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(path, "a", encoding="utf-8") as output:
            output.write(text)
    else:
        print(text, end="")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("report", choices=("prs", "branches"))
    args = parser.parse_args()
    if args.report == "prs":
        heading, unit = "Long-running Opal PRs", "open PRs"
        repositories, collect = PR_REPOSITORIES, long_running_prs
    else:
        heading, unit = "Stale branches for owner review", "branches"
        repositories, collect = BRANCH_REPOSITORIES, stale_branches

    now = datetime.now(LONDON)
    sections, unavailable = read_report(repositories, collect, now)
    total = sum(len(rows) for _, _, rows in sections)
    checked = len(repositories) - len(unavailable)
    message = f"{now:%d %b %Y} · {total} {unit} aged {STALE_DAYS}+ days · {checked} repositories checked"
    if unavailable:
        message += " · Unable to check: " + ", ".join(unavailable)
    write_summary(heading, message, sections)
    if not checked:
        sys.exit("No repository data available for the review report.")

    card = review_card(heading, message, sections)
    if len(json.dumps(card_payload(card)).encode("utf-8")) > CARD_LIMIT_BYTES:
        card = review_card(heading, message, sections, show_entries=False)
    if os.environ.get("SEND_REPORT") == "true" and (webhook := os.environ.get("REVIEW_WEBHOOK_URL")):
        destination = urlsplit(webhook)
        if destination.scheme != "https" or not destination.netloc:
            sys.exit("The Opal review webhook must be an HTTPS URL.")
        try:
            send_card(card, webhook)
        except subprocess.CalledProcessError:
            sys.exit("Teams delivery failed for the Opal review card.")
    else:
        print("Preview only. See the run summary for the report.")
    if unavailable:
        sys.exit("Some repository lookups failed. See the run summary for the partial report.")


if __name__ == "__main__":
    main()
