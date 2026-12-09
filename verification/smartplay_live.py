"""Verification skill for hkteddychan/smartplay-live (Cloudflare Worker).

驗證 Worker 部署健康：GET smartplay-live-mirror.teddy-spot.workers.dev/health，
期望回傳 HTTP 200。

用法：
    python verification/smartplay_live.py
"""

from __future__ import annotations

import sys
import urllib.request
from typing import Iterable, Optional

# 生成環境端點（2026-12 已確認回 200）
ENDPOINTS: tuple[str, ...] = (
    "https://smartplay-live-mirror.teddy-spot.workers.dev/health",
)


def check(endpoint: str, timeout: float = 15.0) -> Optional[str]:
    """回 None 代表健康；回字串代表錯誤原因。"""
    try:
        req = urllib.request.Request(
            endpoint,
            headers={"User-Agent": "Mozilla/5.0 (compatible; HermesWorker/1.0)"},
        )
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            status = resp.status
            body = resp.read(120)
            if status != 200:
                return f"{endpoint}: HTTP {status}"
            if b"200" not in body and b"ok" not in body.lower():
                return f"{endpoint}: unexpected body {body!r}"
    except Exception as exc:  # network / DNS / TLS failure
        return f"{endpoint}: {exc}"
    return None


def main(endpoints: Iterable[str] = ENDPOINTS) -> int:
    failures = 0
    for ep in endpoints:
        err = check(ep)
        if err:
            print(f"FAIL {err}")
            failures += 1
        else:
            print(f"OK {ep} -> 200")
    if failures:
        print(f"{failures} check(s) failed")
        return 1
    print("smartplay-live Worker healthy")
    return 0


if __name__ == "__main__":
    sys.exit(main())
