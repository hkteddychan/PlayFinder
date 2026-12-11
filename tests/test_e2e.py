# tests/test_e2e.py
"""Prompt 3 — headless end-to-end verification of the core data chain.

Runs the real ``run_cycle`` (fetch → parse → diff → allocate → persist →
notify) against ``tests/fixtures/badminton_sample.json`` with no network and
no production notifications: the fetcher serves the fixture, the allocator
runs local-only (``SEQ_URL`` empty), and the notifier only records what it
*would* send. Clock is fixed at 2026-12-01 10:00 HKT so the fixture dates
(2026-12-01..05) sit inside parse's 7-day booking window.

Also a regression test for the repo-rename stale URLs (PR #57 follow-up):
after the smartplay-live → PlayFinder rename, every live-driving reference
must point at PlayFinder. The worker subdomain ``smartplay-live-mirror``
keeps its name on purpose and is not a stale reference.
"""

import json
import sqlite3
from datetime import datetime, timedelta, timezone
from pathlib import Path

from poller import db
from poller.config import SPORTS
from poller.cycle import Deps, run_cycle
from poller.fetch import FetchResult
from poller.notify import DeliveryResult
from poller.parse import parse_records
from poller.seq import SeqAllocator
import verification.smartplay_live as live

HK = timezone(timedelta(hours=8))
NOW = datetime(2026, 12, 1, 10, 0, tzinfo=HK)  # outside the 06:45-08:00 window
FIXTURE = Path(__file__).parent / "fixtures" / "badminton_sample.json"


class FakeGate:
    def __init__(self):
        self.state = "ok"


class FixtureFetcher:
    """Serve fixed records per sport; other sports return empty payloads."""

    def __init__(self, payload):
        self.payload = payload

    def __call__(self, gate, base_url, name, *, prev_count=None):
        records = self.payload.get(name, [])
        return FetchResult(name, True, records, len(json.dumps(records)), None)


class RecordingNotifier:
    """Record what would be sent; never touch the network or production."""

    def __init__(self):
        self.calls = 0
        self.batches = []

    def send_events(self, events, channel_filter):
        self.calls += 1
        self.batches.append(list(events))
        sent = [e.seq for e in events if channel_filter(e)]
        return DeliveryResult(True, "tg", [], sent, [])


def _load_fixture():
    return json.loads(FIXTURE.read_text(encoding="utf-8"))


def _changed_fixture():
    """One new slot (0 → 2 courts), one inc (1 → 3), one gone (2 → 0)."""
    rows = _load_fixture()
    changed = {"new": False, "inc": False, "gone": False}
    for row in rows:
        courts = row["Available_Courts"]
        if courts == "0" and not changed["new"]:
            row["Available_Courts"] = "2"
            changed["new"] = True
        elif courts == "1" and not changed["inc"]:
            row["Available_Courts"] = "3"
            changed["inc"] = True
        elif courts == "2" and not changed["gone"]:
            row["Available_Courts"] = "0"
            changed["gone"] = True
        if all(changed.values()):
            break
    assert all(changed.values()), "fixture lacks a 0/1/2-courts row to mutate"
    return rows


def _run(rows, conn, allocator, notifier, now=NOW):
    deps = Deps(
        conn=conn,
        gate=FakeGate(),
        allocator=allocator,
        notifier=notifier,
        now_hk=now,
        fetch=FixtureFetcher({"badminton": rows}),
        sports=list(SPORTS),
    )
    return run_cycle(deps)


def test_full_cycle_baseline_quiet_change(tmp_path):
    """Cycle 1 baselines, cycle 2 is quiet, cycle 3 emits new/inc/gone."""
    conn = db.connect(":memory:")
    db.init_db(conn)
    allocator = SeqAllocator("", "", str(tmp_path / "seq.json"))
    notifier = RecordingNotifier()
    rows = _load_fixture()
    expected_sessions = len(parse_records("badminton", rows, NOW.date()))
    assert expected_sessions > 100  # fixture is a real 150-row payload

    first = _run(rows, conn, allocator, notifier)
    assert first.baseline is True
    assert first.events == 0 and first.sent == 0 and notifier.calls == 0
    assert len(db.load_sessions(conn)) == expected_sessions

    second = _run(rows, conn, allocator, notifier)
    assert second.baseline is False
    assert second.events == 0 and second.sent == 0 and notifier.calls == 0

    third = _run(_changed_fixture(), conn, allocator, notifier)
    assert third.events == 3 and third.sent == 2 and notifier.calls == 1
    kinds = [e.kind for e in notifier.batches[0]]
    assert sorted(kinds) == ["inc", "new"]  # gone/dec never reach a phone
    stored = conn.execute(
        "SELECT kind, notified_tg FROM events ORDER BY seq"
    ).fetchall()
    assert sorted(row[0] for row in stored) == ["gone", "inc", "new"]
    marked = {row[0]: row[1] for row in stored}
    assert marked["new"] == 1 and marked["inc"] == 1 and marked["gone"] == 0
    assert len(db.load_sessions(conn)) == expected_sessions  # gone key removed
    assert allocator.degraded is True  # local-only mode, no R2
    assert allocator.seq_source == "local"


# --- repo-rename regression -----------------------------------------------


STALE_PATTERNS = (
    "github.io/smartplay-live/",
    "repos/hkteddychan/smartplay-live/",
    "github.com/hkteddychan/smartplay-live/",
    "hkteddychan/play-finder",
)
LIVE_FILES = (
    Path("verification/smartplay_live.py"),
    Path("docs/RUNBOOK.md"),
    Path("EXPORT_FOR_AGENTS.md"),
    *sorted(Path("verification/features").glob("*.md")),
)


def _live_text(path: Path) -> str:
    text = path.read_text(encoding="utf-8")
    if path.name == "VERIFICATION.md":
        # The dated 2026-12-10 evidence block is history, not a live reference.
        text = text.split("## 交貨前 live run", 1)[0]
    return text


def test_no_stale_repo_urls_in_live_docs():
    """Every live-driving reference must point at PlayFinder, not the old names."""
    root = Path(__file__).resolve().parent.parent
    offenders = []
    for rel in list(LIVE_FILES) + [Path("docs/VERIFICATION.md")]:
        text = _live_text(root / rel)
        for pattern in STALE_PATTERNS:
            if pattern in text:
                offenders.append(f"{rel}: {pattern}")
    assert not offenders, "stale repo-name URLs: " + "; ".join(offenders)


def test_live_driver_points_at_playfinder():
    """The verification driver itself must hit the renamed Pages/API URLs."""
    assert live.PAGES_URL == "https://hkteddychan.github.io/PlayFinder/"
    assert live.PAGES_META_URL == (
        "https://hkteddychan.github.io/PlayFinder/data/meta.json"
    )
    assert live.DATA_BRANCH_API == (
        "https://api.github.com/repos/hkteddychan/PlayFinder/branches/data"
    )
    assert live.WORKER_HEALTH_URL == (
        "https://smartplay-live-mirror.teddy-spot.workers.dev/health"
    )
