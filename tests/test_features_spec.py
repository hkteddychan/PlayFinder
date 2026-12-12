"""六大功能規格測試：對照 verification/features/*.md 驗證 data/ 樣本。

每份規格檔對應一組測試：
  - facility-feed.md    設施餘額（data/<sport>.json 欄位＋篩選表面）
  - activity-search.md  活動搜尋（data/activity-prog.json 欄位）
  - grab-records.md     放場記錄（data/sessions.json 欄位）
  - latest-changes.md   最新改變（data/changes.json 結構，空改變合法）
  - apps-tab.md         Apps 下載／分享表面（web/index.html）
  - data-freshness.md   數據新鮮（meta.json 欄位＋30 分鐘門檻常數）

全部本地、唔上網；唔斷言 wall-clock 年齡（PR branch 嘅 data 樣本
可以舊過 30 分鐘），新鮮度只驗門檻常數同檔案之間嘅時間一致性，
live 新鮮度由 verification/smartplay_live.py 負責。
"""

from __future__ import annotations

import importlib.util
import json
import sys
import urllib.error
from datetime import datetime, timedelta, timezone
from pathlib import Path

import pytest

ROOT = Path(__file__).resolve().parent.parent
DATA = ROOT / "data"
FEATURES = ROOT / "verification" / "features"
SPORTS = ["badminton", "basketball", "volleyball", "tennis", "turf-soccer-pitch"]
SPEC_FILES = [
    "activity-search.md",
    "apps-tab.md",
    "data-freshness.md",
    "facility-feed.md",
    "grab-records.md",
    "latest-changes.md",
]
HKT = timezone(timedelta(hours=8))


def _load_json(name: str):
    return json.loads((DATA / name).read_text(encoding="utf-8"))


def _load_smartplay_live():
    spec = importlib.util.spec_from_file_location(
        "smartplay_live", ROOT / "verification" / "smartplay_live.py"
    )
    module = importlib.util.module_from_spec(spec)
    sys.modules.setdefault("smartplay_live", module)
    spec.loader.exec_module(module)
    return module


@pytest.fixture(scope="module")
def meta():
    return _load_json("meta.json")


@pytest.fixture(scope="module")
def index_html():
    return (ROOT / "web" / "index.html").read_text(encoding="utf-8")


# --- 規格檔本身 -----------------------------------------------------------

@pytest.mark.parametrize("name", SPEC_FILES)
def test_spec_file_has_four_h2_sections(name):
    text = (FEATURES / name).read_text(encoding="utf-8")
    h2 = [line for line in text.splitlines() if line.startswith("## ")]
    assert len(h2) == 4
    assert h2[0] == "## Sub-features"
    assert h2[1] == "## How to get to it (user POV)"
    assert h2[2].startswith("## Driving it with")
    assert h2[3] == "## Gotchas"


# --- facility-feed.md -----------------------------------------------------

FACILITY_FIELDS = {
    "District_Name_TC",
    "Venue_Name_TC",
    "Venue_Address_TC",
    "Facility_Type_Name_TC",
    "Facility_Location_Name_TC",
    "Available_Date",
    "Session_Start_Time",
    "Session_End_Time",
    "Available_Courts",
}


@pytest.mark.parametrize("sport", SPORTS)
def test_facility_feed_sport_file_fields(sport):
    records = _load_json(f"{sport}.json")
    assert isinstance(records, list) and records
    for record in records[:50]:
        assert FACILITY_FIELDS <= record.keys()
        assert record["Venue_Name_TC"]
        assert record["District_Name_TC"]
        datetime.strptime(record["Available_Date"], "%Y-%m-%d")
        assert record["Session_Start_Time"] < record["Session_End_Time"]
        assert int(record["Available_Courts"]) >= 0


def test_facility_feed_ui_surface(index_html):
    assert 'aria-controls="panel-facility"' in index_html
    assert 'id="f-search"' in index_html


# --- activity-search.md ---------------------------------------------------

ACTIVITY_FIELDS = {
    "ACTIVITY_NO",
    "TC_PGM_NAME",
    "TC_ACT_TYPE_NAME",
    "TC_DISTRICT",
    "PGM_START_DATE",
    "PGM_END_DATE",
    "PGM_START_TIME",
    "PGM_END_TIME",
    "TC_VENUE",
}


def test_activity_search_fields():
    records = _load_json("activity-prog.json")
    assert isinstance(records, list) and records
    for record in records[:50]:
        assert ACTIVITY_FIELDS <= record.keys()
        assert record["TC_PGM_NAME"]
        start = datetime.strptime(record["PGM_START_DATE"], "%Y-%m-%d")
        end = datetime.strptime(record["PGM_END_DATE"], "%Y-%m-%d")
        assert start <= end


def test_activity_search_ui_surface(index_html):
    assert 'aria-controls="panel-activity"' in index_html


# --- grab-records.md ------------------------------------------------------

def test_grab_records_fields():
    payload = _load_json("sessions.json")
    assert set(payload) >= {"g", "s"}
    datetime.strptime(payload["g"], "%Y-%m-%d %H:%M")
    assert isinstance(payload["s"], list)
    for record in payload["s"][:50]:
        assert {"sport", "v", "loc", "d", "st", "en", "status"} <= record.keys()
        assert record["sport"] in SPORTS
        assert record["status"] in {"taken", "released"}
        datetime.strptime(record["d"], "%Y-%m-%d")
        assert record["st"] < record["en"]


def test_grab_records_ui_surface(index_html):
    assert 'aria-controls="panel-session"' in index_html


# --- latest-changes.md ----------------------------------------------------

def test_latest_changes_structure():
    payload = _load_json("changes.json")
    assert set(payload) >= {"g", "prev", "sports"}
    datetime.strptime(payload["g"], "%Y-%m-%d %H:%M")
    assert set(payload["sports"]) == set(SPORTS)
    for rows in payload["sports"].values():
        assert isinstance(rows, list)  # 無改變嗰輪空 list 合法，唔係壞咗
        for row in rows:
            assert len(row) == 8
            date, venue, _loc, start, end, kind, before, after = row
            datetime.strptime(date, "%Y-%m-%d")
            assert venue
            assert start < end
            assert kind in {"gone", "chg", "new"}
            assert before >= 0 and after >= 0


def test_latest_changes_ui_surface(index_html):
    assert 'aria-controls="panel-changes"' in index_html


# --- apps-tab.md ----------------------------------------------------------

def test_apps_tab_download_and_share_surface(index_html):
    assert 'aria-controls="panel-apps"' in index_html
    assert "app-debug.apk" in index_html
    assert "下載 APK" in index_html
    assert 'id="share-app"' in index_html


# --- data-freshness.md ----------------------------------------------------

def test_meta_fields_and_hk_consistency(meta):
    assert {"generated_utc", "generated_hk", "datasets", "total_records"} <= meta.keys()
    generated = datetime.fromisoformat(meta["generated_utc"].replace("Z", "+00:00"))
    assert generated.tzinfo is not None
    assert meta["generated_hk"] == generated.astimezone(HKT).strftime("%Y-%m-%d %H:%M")
    # mirror 重新產生 meta.json 時 datasets 未必包 activity-prog：
    # 必須齊五個 SPORTS，額外 dataset 只准係已知嘅 activity-prog。
    assert set(SPORTS) <= set(meta["datasets"]) <= set(SPORTS) | {"activity-prog"}
    assert len(meta["datasets"]) == len(set(meta["datasets"]))
    assert isinstance(meta["total_records"], int) and meta["total_records"] > 0


def test_meta_datasets_exist_on_disk(meta):
    for sport in meta["datasets"]:
        assert (DATA / f"{sport}.json").is_file()


def test_freshness_thresholds_are_30_minutes():
    live = _load_smartplay_live()
    assert live.FRESHNESS_MAX_AGE == timedelta(minutes=30)
    assert live.FRESHNESS_MAX_DRIFT == timedelta(minutes=30)


def test_changes_and_sessions_align_with_meta(meta):
    generated_hk = datetime.strptime(meta["generated_hk"], "%Y-%m-%d %H:%M")
    for name in ("changes.json", "sessions.json"):
        stamp = datetime.strptime(_load_json(name)["g"], "%Y-%m-%d %H:%M")
        assert abs(stamp - generated_hk) <= timedelta(minutes=30)


# --- smartplay_live /health 瞬斷重試 --------------------------------------

def test_health_retry_recovers_from_connection_error(monkeypatch):
    live = _load_smartplay_live()
    calls = {"n": 0}

    def flaky(url, headers=None):
        calls["n"] += 1
        if calls["n"] < 3:
            raise urllib.error.URLError("connection reset")
        return 200, b'{"ok": true}'

    monkeypatch.setattr(live, "_get", flaky)
    monkeypatch.setattr(live.time, "sleep", lambda _s: None)
    ok, line = live.check_worker_health()
    assert ok and "PASS" in line
    assert calls["n"] == 3  # 首次 + 最多 2 次重試


def test_health_retry_gives_up_after_two_retries(monkeypatch):
    live = _load_smartplay_live()
    calls = {"n": 0}

    def down(url, headers=None):
        calls["n"] += 1
        raise urllib.error.URLError("connection refused")

    monkeypatch.setattr(live, "_get", down)
    monkeypatch.setattr(live.time, "sleep", lambda _s: None)
    ok, line = live.check_worker_health()
    assert not ok and "FAIL" in line
    assert calls["n"] == 3


def test_health_http_error_status_not_retried(monkeypatch):
    live = _load_smartplay_live()
    calls = {"n": 0}

    def http_500(url, headers=None):
        calls["n"] += 1
        raise urllib.error.HTTPError(url, 500, "Server Error", None, None)

    monkeypatch.setattr(live, "_get", http_500)
    monkeypatch.setattr(live.time, "sleep", lambda _s: None)
    ok, line = live.check_worker_health()
    assert not ok and "FAIL" in line
    assert calls["n"] == 1  # HTTP 錯誤狀態係真回應，唔重試
