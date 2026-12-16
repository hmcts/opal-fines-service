"""Public GitHub data shared by the scheduled Opal reports."""

import json
import re
from datetime import datetime
from http.client import HTTPException
from itertools import count
from urllib.parse import urlencode
from urllib.request import Request, urlopen
from zoneinfo import ZoneInfo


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
LONDON = ZoneInfo("Europe/London")
LOOKUP_ERRORS = (OSError, HTTPException, ValueError, KeyError, TypeError)


def github_request(repo, resource, **params):
    """Read a public GitHub REST resource and its pagination header."""
    query = f"?{urlencode(params)}" if params else ""
    request = Request(f"https://api.github.com/repos/hmcts/{repo}/{resource}{query}",
                      headers={"Accept": "application/vnd.github+json"})
    with urlopen(request, timeout=10) as response:
        return json.load(response), response.headers.get("Link", "")


def pull_request_pages(repo, state, sort, direction, **filters):
    """Yield every matching page. A failed request leaves the lookup incomplete."""
    for page in count(1):
        results, links = github_request(repo, "pulls", state=state, sort=sort,
                                        direction=direction, per_page=100, page=page, **filters)
        if not isinstance(results, list):
            raise ValueError("Expected a list of pull requests")
        yield results
        if 'rel="next"' not in links:
            return


def open_pull_requests(repo):
    """Return the current backlog, oldest PRs first."""
    pull_requests = {}
    for page in pull_request_pages(repo, state="open", sort="created", direction="asc"):
        pull_requests.update((pr["number"], pr) for pr in page)
    return list(pull_requests.values())


def github_time(value):
    return datetime.fromisoformat(value.replace("Z", "+00:00"))


def markdown_text(value):
    """Treat GitHub titles and branch labels as plain text in cards and summaries."""
    return re.sub(r"([\\\x60*_{}\[\]()#+!<>~|])", r"\\\1", " ".join(value.split()))


def pr_link(repo, number):
    return f"[#{number}](https://github.com/hmcts/{repo}/pull/{number})"
