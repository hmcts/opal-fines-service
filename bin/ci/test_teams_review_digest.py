"""Focused checks for owner-review classification and partial reports."""

import unittest
from datetime import datetime, timezone
from unittest.mock import Mock, patch

import teams_review_digest as digest


REPO = "opal-fines-service"
BRANCH = "PO-1234-example"
CUTOFF = datetime(2026, 11, 10, tzinfo=timezone.utc)
TIP = datetime(2026, 10, 15, tzinfo=timezone.utc)


def pull_request(number, state, updated, merged=None, repo=REPO):
    return {"number": number, "state": state, "updated_at": updated, "merged_at": merged,
            "head": {"ref": BRANCH, "repo": {"full_name": f"hmcts/{repo}"}},
            "user": {"login": "opal-contributor"}}


class BranchReviewTest(unittest.TestCase):
    def test_matching_open_pr_takes_priority_over_newer_closed_pr(self):
        closed = pull_request(2, "closed", "2026-11-08T09:00:00Z")
        opened = pull_request(1, "open", "2026-10-02T09:00:00Z")
        other_repo = pull_request(3, "open", "2026-11-09T09:00:00Z", repo="opal-other")
        with patch.object(digest, "pull_request_pages", return_value=[[closed], [other_repo, opened]]):
            self.assertEqual(opened, digest.branch_pull_request(REPO, BRANCH))
        self.assertIsNone(digest.branch_review_reason(opened, TIP, False, CUTOFF))

    def test_stale_closed_pr_and_post_merge_work_show_their_own_reasons(self):
        closed = pull_request(1, "closed", "2026-11-08T09:00:00Z")
        merged = pull_request(2, "closed", "2026-11-08T09:00:00Z", "2026-10-01T08:00:00Z")
        self.assertEqual("PR closed without merging", digest.branch_review_reason(closed, TIP, False, CUTOFF))
        self.assertEqual("Branch has a commit newer than its merged PR",
                         digest.branch_review_reason(merged, TIP, True, CUTOFF))
        self.assertIsNone(digest.branch_review_reason(merged, TIP.replace(day=1, month=9), True, CUTOFF))

    def test_unmatched_branch_requires_unique_work_and_recent_pr_activity_excludes_candidate(self):
        recent = pull_request(1, "closed", "2026-11-10T12:00:00Z")
        self.assertIsNone(digest.branch_review_reason(recent, TIP, False, CUTOFF))
        self.assertIsNone(digest.branch_review_reason(None, TIP, True, CUTOFF))
        self.assertEqual("No linked PR", digest.branch_review_reason(None, TIP, False, CUTOFF))

    def test_failed_lookup_reports_repo_unavailable(self):
        repositories = [(REPO, "Fines Service", "#DDD6FE")]
        collect = Mock(side_effect=OSError("API unavailable"))
        sections, unavailable = digest.read_report(repositories, collect, datetime.now(timezone.utc))
        self.assertEqual([], sections)
        self.assertEqual(["Fines Service"], unavailable)


if __name__ == "__main__":
    unittest.main()
