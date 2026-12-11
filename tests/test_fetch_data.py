"""Unit tests for fetch_data.py (the standalone data mirror script).

No live network: fetch() is monkeypatched or urlopen is faked, and all
writes go to a temp directory via the module-level OUT override.
"""
import gzip
import json
import os
from datetime import datetime, timedelta, timezone

import pytest

import fetch_data


# --- atomic_write -----------------------------------------------------------

def test_atomic_write_creates_file(tmp_path):
    target = tmp_path / "badminton.json"
    fetch_data.atomic_write(str(target), b"[1, 2]")
    assert target.read_bytes() == b"[1, 2]"
    assert not (tmp_path / "badminton.json.tmp").exists()


def test_atomic_write_overwrites_previous(tmp_path):
    target = tmp_path / "badminton.json"
    target.write_bytes(b"old")
    fetch_data.atomic_write(str(target), b"new-complete")
    assert target.read_bytes() == b"new-complete"
    assert not (tmp_path / "badminton.json.tmp").exists()


def test_atomic_write_failure_preserves_previous_and_cleans_tmp(tmp_path):
    target = tmp_path / "badminton.json"
    target.write_bytes(b"previous-complete")
    # A non-bytes payload fails mid-write, after the temp file is opened.
    with pytest.raises(TypeError):
        fetch_data.atomic_write(str(target), object())
    assert target.read_bytes() == b"previous-complete"
    assert not (tmp_path / "badminton.json.tmp").exists()


# --- fetch() decoding --------------------------------------------------------

class _FakeResponse:
    def __init__(self, body, headers=None):
        self._body = body
        self.headers = headers or {}

    def read(self):
        return self._body

    def __enter__(self):
        return self

    def __exit__(self, *exc):
        return False


def _fake_urlopen(monkeypatch, body, headers=None):
    def fake(req, timeout=None):
        assert timeout == fetch_data.HTTP_TIMEOUT
        return _FakeResponse(body, headers)
    monkeypatch.setattr(fetch_data.urllib.request, "urlopen", fake)


def test_fetch_plain_json(monkeypatch):
    _fake_urlopen(monkeypatch, json.dumps([{"a": 1}]).encode())
    assert fetch_data.fetch("badminton") == [{"a": 1}]


def test_fetch_gzip_json(monkeypatch):
    body = gzip.compress(json.dumps([{"a": 2}]).encode())
    _fake_urlopen(monkeypatch, body, {"Content-Encoding": "gzip"})
    assert fetch_data.fetch("badminton") == [{"a": 2}]


def test_fetch_rejects_non_list_payload(monkeypatch):
    _fake_urlopen(monkeypatch, json.dumps({"error": "nope"}).encode())
    with pytest.raises(ValueError, match="expected a JSON list"):
        fetch_data.fetch("badminton")


# --- main() meta + failure isolation ----------------------------------------

def _run_main(monkeypatch, tmp_path, behaviour):
    monkeypatch.setattr(fetch_data, "OUT", str(tmp_path))
    monkeypatch.setattr(fetch_data.time, "sleep", lambda s: None)

    def fake_fetch(name):
        result = behaviour[name]
        if isinstance(result, Exception):
            raise result
        return result

    monkeypatch.setattr(fetch_data, "fetch", fake_fetch)
    fetch_data.main()
    return json.loads((tmp_path / "meta.json").read_text(encoding="utf-8"))


def test_main_meta_timestamps_and_success_stats(monkeypatch, tmp_path):
    behaviour = {ds: [{"x": 1}] * (i + 1)
                 for i, ds in enumerate(fetch_data.DATASETS)}
    meta = _run_main(monkeypatch, tmp_path, behaviour)

    assert meta["succeeded_datasets"] == fetch_data.DATASETS
    assert meta["failed_datasets"] == []
    assert meta["success_count"] == len(fetch_data.DATASETS)
    assert meta["failure_count"] == 0
    assert meta["dataset_records"] == {
        ds: i + 1 for i, ds in enumerate(fetch_data.DATASETS)}
    assert meta["total_records"] == sum(meta["dataset_records"].values())
    assert meta["datasets"] == fetch_data.DATASETS
    assert meta["source"] == fetch_data.BASE

    generated_utc = datetime.fromisoformat(meta["generated_utc"])
    assert generated_utc.tzinfo is not None
    expected_hk = generated_utc.astimezone(
        timezone(timedelta(hours=8))).strftime("%Y-%m-%d %H:%M")
    assert meta["generated_hk"] == expected_hk

    for ds in fetch_data.DATASETS:
        written = json.loads((tmp_path / f"{ds}.json").read_text())
        assert len(written) == meta["dataset_records"][ds]
    assert not list(tmp_path.glob("*.tmp"))


def test_main_failure_isolation_keeps_previous_file(monkeypatch, tmp_path):
    previous = tmp_path / "tennis.json"
    previous.write_text('[{"keep": true}]', encoding="utf-8")
    behaviour = {ds: [{"x": 1}] for ds in fetch_data.DATASETS}
    behaviour["tennis"] = ConnectionResetError("reset by peer")
    behaviour["volleyball"] = ValueError("expected a JSON list, got dict")

    meta = _run_main(monkeypatch, tmp_path, behaviour)

    assert meta["failed_datasets"] == ["volleyball", "tennis"] or \
        sorted(meta["failed_datasets"]) == ["tennis", "volleyball"]
    assert meta["failure_count"] == 2
    assert meta["success_count"] == len(fetch_data.DATASETS) - 2
    assert "tennis" not in meta["dataset_records"]
    assert meta["total_records"] == meta["success_count"]
    # The failed dataset's previous complete file is untouched, and the
    # other datasets still landed.
    assert json.loads(previous.read_text()) == [{"keep": True}]
    assert json.loads((tmp_path / "badminton.json").read_text()) == [{"x": 1}]
    assert not list(tmp_path.glob("*.tmp"))


def test_main_retries_then_succeeds(monkeypatch, tmp_path):
    monkeypatch.setattr(fetch_data, "OUT", str(tmp_path))
    monkeypatch.setattr(fetch_data.time, "sleep", lambda s: None)
    calls = {"badminton": 0}

    def flaky(name):
        if name == "badminton":
            calls["badminton"] += 1
            if calls["badminton"] < fetch_data.ATTEMPTS:
                raise ConnectionResetError("reset by peer")
        return [{"x": 1}]

    monkeypatch.setattr(fetch_data, "fetch", flaky)
    fetch_data.main()
    meta = json.loads((tmp_path / "meta.json").read_text(encoding="utf-8"))
    assert calls["badminton"] == fetch_data.ATTEMPTS
    assert meta["failed_datasets"] == []
    assert os.path.exists(tmp_path / "badminton.json")
