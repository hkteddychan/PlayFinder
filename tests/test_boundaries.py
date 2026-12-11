# tests/test_boundaries.py
"""Prompt 2 — poller state-machine boundary / fail-safe tests.

Four extremes, all at the ``run_cycle`` level with a real in-memory DB:

(a) a fetch that succeeds but parses to zero sessions must not wipe the
    stored snapshot (empty-snapshot guard);
(b) the same slot across two consecutive cycles notifies exactly once, while
    a genuine change (or a gone-then-back slot) still notifies;
(c) the 23:59 -> 00:00 midnight rollover compares and cleans up correctly.
"""

from datetime import date, datetime, timedelta, timezone

from poller import db
from poller.parse import Session
from tests.test_cycle import (
    FakeAllocator,
    FakeClock,
    FakeFetcher,
    FakeGate,
    FakeNotifier,
    NOW,
    TODAY,
    event_rows,
    make_deps,
    mem,
    rec,
    run_cycle,
    seed,
    sweep,
)

HK = timezone(timedelta(hours=8))


def _status(conn, name="badminton"):
    return conn.execute(
        "SELECT * FROM dataset_status WHERE name = ?", (name,)
    ).fetchone()


def _session_count(conn, sport="badminton"):
    return conn.execute(
        "SELECT COUNT(*) FROM sessions WHERE sport = ?", (sport,)
    ).fetchone()[0]


# --- (a) empty / malformed fetch must not wipe state ------------------------


def test_all_zero_courts_payload_keeps_stored_sessions():
    """Every row courts=0 parses to zero sessions: glitch, not mass-gone."""
    conn = mem()
    seed(
        conn,
        Session("badminton", "A館", "1號場", TODAY, "19:00", "20:00", 2),
        Session("badminton", "A館", "2號場", TODAY, "20:00", "21:00", 1),
    )
    fetcher = FakeFetcher(payload={"badminton": [
        rec(TODAY, facility="1號場", courts=0),
        rec(TODAY, start="20:00", end="21:00", facility="2號場", courts=0),
    ]})
    allocator = FakeAllocator()
    notifier = FakeNotifier()

    result = run_cycle(make_deps(
        conn=conn, fetcher=fetcher, allocator=allocator, notifier=notifier))

    assert event_rows(conn) == []
    assert _session_count(conn) == 2
    assert result.events == 0 and result.sent == 0
    assert result.ds_ok == 4 and result.ok is False
    assert allocator.calls == [] and notifier.calls == 0
    status = _status(conn)
    assert status["err_streak"] == 1 and status["last_err"] == "empty_snapshot"


def test_all_dates_out_of_window_keeps_stored_sessions():
    """Every row outside the 7-day window parses to zero sessions."""
    conn = mem()
    seed(conn, Session("badminton", "A館", "1號場", TODAY, "19:00", "20:00", 1))
    far = TODAY + timedelta(days=30)
    fetcher = FakeFetcher(payload={"badminton": [rec(far)]})

    result = run_cycle(make_deps(conn=conn, fetcher=fetcher))

    assert event_rows(conn) == []
    assert _session_count(conn) == 1
    assert result.events == 0 and result.ds_ok == 4
    assert _status(conn)["last_err"] == "empty_snapshot"


def test_empty_records_list_with_stored_sessions_is_not_a_mass_gone():
    """ok=True with zero records (a fake / future fetch change) must not
    delete the sport's snapshot as ``gone``."""
    conn = mem()
    seed(conn, Session("badminton", "A館", "1號場", TODAY, "19:00", "20:00", 1))

    result = run_cycle(make_deps(conn=conn, fetcher=FakeFetcher()))

    assert event_rows(conn) == []
    assert _session_count(conn) == 1
    assert result.events == 0 and result.ds_ok == 4
    assert _status(conn)["last_err"] == "empty_snapshot"


def test_empty_snapshot_recovers_on_next_good_cycle():
    """The guard must not wedge the sport: a good next round diffs normally
    and clears the error streak."""
    conn = mem()
    seed(conn, Session("badminton", "A館", "1號場", TODAY, "19:00", "20:00", 1))
    zero = FakeFetcher(payload={"badminton": [
        rec(TODAY, facility="1號場", courts=0)]})
    good = FakeFetcher(payload={"badminton": [
        rec(TODAY, facility="1號場", courts=1)]})

    r1 = run_cycle(make_deps(conn=conn, fetcher=zero))
    assert r1.events == 0 and _status(conn)["err_streak"] == 1

    r2 = run_cycle(make_deps(conn=conn, fetcher=good))
    assert r2.events == 0 and r2.ds_ok == 5 and r2.ok is True
    assert _session_count(conn) == 1
    status = _status(conn)
    assert status["err_streak"] == 0 and status["last_err"] is None


# --- (b) no duplicate notification across cycles ----------------------------


def test_same_slot_across_two_cycles_notifies_once():
    conn = mem()
    day = TODAY + timedelta(days=1)
    payload = {"badminton": [rec(day)]}
    allocator = FakeAllocator()
    notifier = FakeNotifier()

    r1 = run_cycle(make_deps(
        conn=conn, fetcher=FakeFetcher(payload=payload),
        allocator=allocator, notifier=notifier, baseline=False))
    assert (r1.events, r1.sent) == (1, 1)

    r2 = run_cycle(make_deps(
        conn=conn, fetcher=FakeFetcher(payload=payload),
        allocator=allocator, notifier=notifier, baseline=False))
    assert (r2.events, r2.sent) == (0, 0)
    assert notifier.calls == 1
    assert allocator.calls == [1]
    assert len(event_rows(conn)) == 1
    assert event_rows(conn)[0]["notified_tg"] == 1


def test_same_slot_with_more_courts_is_a_new_notification_not_a_duplicate():
    """Identity + value decides: 1 -> 2 courts is an ``inc``, not a dup."""
    conn = mem()
    day = TODAY + timedelta(days=1)
    allocator = FakeAllocator()
    notifier = FakeNotifier()

    run_cycle(make_deps(
        conn=conn, fetcher=FakeFetcher(payload={"badminton": [
            rec(day, courts=1)]}),
        allocator=allocator, notifier=notifier, baseline=False))
    r2 = run_cycle(make_deps(
        conn=conn, fetcher=FakeFetcher(payload={"badminton": [
            rec(day, courts=2)]}),
        allocator=allocator, notifier=notifier, baseline=False))

    assert [r["kind"] for r in event_rows(conn)] == ["new", "inc"]
    assert (r2.events, r2.sent) == (1, 1)
    assert notifier.calls == 2 and allocator.calls == [1, 1]


def test_slot_gone_then_back_notifies_again():
    """Gone-then-back is a genuine re-release, not a duplicate: the second
    appearance notifies again, the ``gone`` itself never does."""
    conn = mem()
    day = TODAY + timedelta(days=1)
    both = {"badminton": [
        rec(day, facility="1號場"), rec(day, facility="2號場")]}
    only_second = {"badminton": [rec(day, facility="2號場")]}
    allocator = FakeAllocator()
    notifier = FakeNotifier()

    r1 = run_cycle(make_deps(
        conn=conn, fetcher=FakeFetcher(payload=both),
        allocator=allocator, notifier=notifier, baseline=False))
    assert (r1.events, r1.sent) == (2, 2)

    r2 = run_cycle(make_deps(
        conn=conn, fetcher=FakeFetcher(payload=only_second),
        allocator=allocator, notifier=notifier, baseline=False))
    assert [(r["kind"], r["facility"]) for r in event_rows(conn)] == [
        ("new", "1號場"), ("new", "2號場"), ("gone", "1號場")]
    assert (r2.events, r2.sent) == (1, 0) and notifier.calls == 1
    assert _session_count(conn) == 1

    r3 = run_cycle(make_deps(
        conn=conn, fetcher=FakeFetcher(payload=both),
        allocator=allocator, notifier=notifier, baseline=False))
    assert [r["kind"] for r in event_rows(conn)] == [
        "new", "new", "gone", "new"]
    assert (r3.events, r3.sent) == (1, 1) and notifier.calls == 2
    assert allocator.calls == [2, 1, 1]
    marks = [(r["seq"], r["notified_tg"]) for r in event_rows(conn)]
    assert marks == [(1, 1), (2, 1), (3, 0), (4, 1)]


# --- (c) midnight 23:59 -> 00:00 rollover ------------------------------------


def test_midnight_rollover_marks_yesterday_gone_and_keeps_tomorrow():
    conn = mem()
    d1 = date(2026, 11, 26)   # TODAY
    d2 = date(2026, 11, 27)
    d8 = date(2026, 12, 3)    # TODAY + 7, furthest bookable day
    seed(
        conn,
        Session("badminton", "A館", "1號場", d1, "19:00", "20:00", 1),
        Session("badminton", "A館", "2號場", d2, "19:00", "20:00", 1),
        Session("badminton", "A館", "3號場", d8, "19:00", "20:00", 1),
    )
    notifier = FakeNotifier()
    all_three = {"badminton": [
        rec(d1, facility="1號場"),
        rec(d2, facility="2號場"),
        rec(d8, facility="3號場"),
    ]}
    without_d1 = {"badminton": [
        rec(d2, facility="2號場"),
        rec(d8, facility="3號場"),
    ]}

    r1 = run_cycle(make_deps(
        conn=conn, now=datetime(2026, 11, 26, 23, 59, tzinfo=HK),
        fetcher=FakeFetcher(payload=all_three), notifier=notifier,
        baseline=False))
    assert (r1.events, r1.sent) == (0, 0)

    r2 = run_cycle(make_deps(
        conn=conn, now=datetime(2026, 11, 27, 0, 0, tzinfo=HK),
        fetcher=FakeFetcher(payload=without_d1), notifier=notifier,
        baseline=False))
    rows = event_rows(conn)
    assert [(r["date"], r["kind"]) for r in rows] == [("2026-11-26", "gone")]
    assert (r2.events, r2.sent) == (1, 0)       # gone is never notified
    assert notifier.calls == 0
    assert _session_count(conn) == 2
    kept = [r["date"] for r in conn.execute(
        "SELECT date FROM sessions ORDER BY date").fetchall()]
    assert kept == ["2026-11-27", "2026-12-03"]  # furthest day survives
    # The 23:59 sweep survives the 00:00 cleanup (7-day retention).
    assert conn.execute("SELECT COUNT(*) FROM sweeps").fetchone()[0] == 2
    assert sweep(conn)["note"] is None


def test_midnight_payload_with_only_yesterday_rows_is_rejected_not_wiped():
    """Stale-cache variant: at 00:00 the payload still lists only yesterday.
    Parse drops every row (all outside the window), so the sport's snapshot
    would be wiped as mass-``gone`` — the empty-snapshot guard rejects the
    round instead and keeps the stored sessions."""
    conn = mem()
    d1 = date(2026, 11, 26)
    d2 = date(2026, 11, 27)
    seed(
        conn,
        Session("badminton", "A館", "1號場", d1, "19:00", "20:00", 1),
        Session("badminton", "A館", "2號場", d2, "19:00", "20:00", 1),
    )

    result = run_cycle(make_deps(
        conn=conn, now=datetime(2026, 11, 27, 0, 0, tzinfo=HK),
        fetcher=FakeFetcher(payload={"badminton": [
            rec(d1, facility="1號場")]}),
        baseline=False))

    assert event_rows(conn) == []
    assert _session_count(conn) == 2
    assert result.events == 0 and result.ds_ok == 4
    assert _status(conn)["last_err"] == "empty_snapshot"
