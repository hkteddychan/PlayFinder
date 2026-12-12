"""Verification skill driver for hkteddychan/PlayFinder (Play Finder).

採納 PR #48 嘅形狀（同一檔案位置、同一證據行格式），補返 #48 REVIEW FAIL
嗰四項：Pages 200、數據新鮮（Pages 數據對 mirror commit）、PR body 證據行、
cron 講法要 run 證明（見 docs/VERIFICATION.md）。

三項檢查（全部對真 live 端點，唔係 mock）：
  1. Pages 200 — GET https://hkteddychan.github.io/PlayFinder/ 回 200。
  2. Worker /health — GET https://smartplay-live-mirror.teddy-spot.workers.dev/health
     回 200 且 JSON 含 ok=true。
  3. 數據新鮮 — Pages 嘅 data/meta.json 嘅 generated_utc 對 `data` branch 最新
     mirror commit 時間：兩者相差 ≤ 30 分鐘，而且生成時間距今 ≤ 30 分鐘。
     （Pages 係用戶見到嘅數據；`data` branch 係 mirror 寫入嘅地方。）

用法：
    python verification/smartplay_live.py
    GITHUB_TOKEN=<token> python verification/smartplay_live.py  # 避開未認證 API 限額

每項檢查輸出一行證據（PR 內文第三行／DONE_VERIFIED 用同一格式）：
    <url> | <YYYY-MM-DD HH:MM HKT> | PASS — <詳情>
全部通過 exit 0；任何一項 FAIL／SKIP exit 1。
只用 Python 標準庫；唔需要安裝任何嘢。
"""

from __future__ import annotations

import json
import os
import sys
import time
import urllib.error
import urllib.request
from datetime import datetime, timedelta, timezone

PAGES_URL = "https://hkteddychan.github.io/PlayFinder/"
PAGES_META_URL = "https://hkteddychan.github.io/PlayFinder/data/meta.json"
WORKER_HEALTH_URL = "https://smartplay-live-mirror.teddy-spot.workers.dev/health"
DATA_BRANCH_API = "https://api.github.com/repos/hkteddychan/PlayFinder/branches/data"

FRESHNESS_MAX_AGE = timedelta(minutes=30)
FRESHNESS_MAX_DRIFT = timedelta(minutes=30)
TIMEOUT = 30.0

HKT = timezone(timedelta(hours=8))


def now_hkt() -> str:
    return datetime.now(HKT).strftime("%Y-%m-%d %H:%M HKT")


def _get(url: str, headers: dict | None = None) -> tuple[int, bytes]:
    req = urllib.request.Request(url, headers=headers or {
        "User-Agent": "Mozilla/5.0 (compatible; playfinder-verify/1.0)",
        "Accept": "application/json, text/html;q=0.9, */*;q=0.8",
    })
    with urllib.request.urlopen(req, timeout=TIMEOUT) as resp:
        return resp.status, resp.read()


HEALTH_RETRIES = 2
HEALTH_RETRY_DELAY = 1.0


def _get_health_with_retry(url: str) -> tuple[int, bytes]:
    """GET worker /health；連線層瞬斷最多重試 2 次（間隔 1 秒）。

    只重試連線錯誤（URLError／連線重置／逾時）；HTTP 錯誤狀態
    （HTTPError）係伺服器真回應，唔重試、直接拋出。
    """
    last_exc: Exception | None = None
    for attempt in range(HEALTH_RETRIES + 1):
        try:
            return _get(url)
        except urllib.error.HTTPError:
            raise
        except (urllib.error.URLError, ConnectionError, TimeoutError) as exc:
            last_exc = exc
            if attempt < HEALTH_RETRIES:
                time.sleep(HEALTH_RETRY_DELAY)
    assert last_exc is not None
    raise last_exc


def _parse_iso(value: str) -> datetime:
    return datetime.fromisoformat(value.replace("Z", "+00:00"))


def check_pages() -> tuple[bool, str]:
    try:
        status, _ = _get(PAGES_URL)
    except Exception as exc:
        return False, f"{PAGES_URL} | {now_hkt()} | FAIL — {exc}"
    if status != 200:
        return False, f"{PAGES_URL} | {now_hkt()} | FAIL — HTTP {status}"
    return True, f"{PAGES_URL} | {now_hkt()} | PASS — HTTP 200"


def check_worker_health() -> tuple[bool, str]:
    try:
        status, body = _get_health_with_retry(WORKER_HEALTH_URL)
    except Exception as exc:
        return False, f"{WORKER_HEALTH_URL} | {now_hkt()} | FAIL — {exc}"
    if status != 200:
        return False, f"{WORKER_HEALTH_URL} | {now_hkt()} | FAIL — HTTP {status}"
    try:
        ok = json.loads(body).get("ok") is True
    except Exception:
        ok = False
    if not ok:
        return False, f"{WORKER_HEALTH_URL} | {now_hkt()} | FAIL — unexpected body {body[:120]!r}"
    return True, f"{WORKER_HEALTH_URL} | {now_hkt()} | PASS — HTTP 200, ok=true"


def check_freshness() -> tuple[bool, str]:
    """Pages meta.json generated_utc 對 data branch 最新 mirror commit。"""
    try:
        status, body = _get(PAGES_META_URL)
    except Exception as exc:
        return False, f"{PAGES_META_URL} | {now_hkt()} | FAIL — {exc}"
    if status != 200:
        return False, f"{PAGES_META_URL} | {now_hkt()} | FAIL — HTTP {status}"
    try:
        meta = json.loads(body)
        generated = _parse_iso(meta["generated_utc"])
    except Exception as exc:
        return False, f"{PAGES_META_URL} | {now_hkt()} | FAIL — meta.json 解析唔到: {exc}"

    headers = {"Accept": "application/vnd.github+json"}
    token = os.environ.get("GITHUB_TOKEN")
    if token:
        headers["Authorization"] = f"Bearer {token}"
    try:
        status, body = _get(DATA_BRANCH_API, headers)
        branch = json.loads(body)
        commit_sha = branch["commit"]["sha"][:7]
        commit_time = _parse_iso(branch["commit"]["commit"]["committer"]["date"])
    except Exception as exc:
        return False, f"{PAGES_META_URL} | {now_hkt()} | FAIL — 讀唔到 data branch 最新 commit: {exc}"

    now = datetime.now(timezone.utc)
    age = now - generated
    drift = abs(commit_time - generated)
    detail = (
        f"generated {generated.astimezone(HKT).strftime('%Y-%m-%d %H:%M HKT')} "
        f"（{int(age.total_seconds() // 60)} 分鐘前）；"
        f"mirror commit {commit_sha} @{commit_time.astimezone(HKT).strftime('%Y-%m-%d %H:%M HKT')}，"
        f"相差 {int(drift.total_seconds() // 60)} 分鐘"
    )
    if age > FRESHNESS_MAX_AGE:
        return False, f"{PAGES_META_URL} | {now_hkt()} | FAIL — 數據太舊（{int(age.total_seconds() // 60)} 分鐘前，限 30 分鐘）；{detail}"
    if drift > FRESHNESS_MAX_DRIFT:
        return False, f"{PAGES_META_URL} | {now_hkt()} | FAIL — Pages 數據同 mirror commit 相差 {int(drift.total_seconds() // 60)} 分鐘（限 30 分鐘）；{detail}"
    return True, f"{PAGES_META_URL} | {now_hkt()} | PASS — {detail}"


def main() -> int:
    results = []
    for check in (check_pages, check_worker_health, check_freshness):
        ok, line = check()
        print(line)
        results.append(ok)
    if all(results):
        print("PlayFinder live 驗證全部通過（Pages 200／worker /health 200／數據新鮮）")
        return 0
    print(f"{results.count(False)} check(s) failed")
    return 1


if __name__ == "__main__":
    sys.exit(main())
